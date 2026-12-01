package com.example.myapplication.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions

/** Dados do usuário guardados em `users/{uid}` no Firestore. */
data class PerfilUsuario(
    val uid: String,
    val nome: String,
    val email: String,
    val matricula: String,
    /** "aluno" (padrão) ou "admin". Para tornar alguém admin, altere este campo no console do Firebase. */
    val papel: String
) {
    val isAdmin: Boolean get() = papel == PAPEL_ADMIN

    companion object {
        const val PAPEL_ALUNO = "aluno"
        const val PAPEL_ADMIN = "admin"
    }
}

/**
 * Login e cadastro com Firebase Authentication (e-mail e senha).
 *
 * Estrutura no Firestore:
 *  - `users/{uid}`: nome, email, matricula, papel, criadoEm
 *  - `matriculas/{matricula}`: uid, email — permite entrar pela matrícula e impede matrícula repetida.
 */
object AuthRepository {
    private const val USERS = "users"
    private const val MATRICULAS = "matriculas"
    const val SENHA_MINIMA = 6

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    fun emailValido(email: String) = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    fun matriculaValida(matricula: String) = matricula.isNotBlank() && matricula.all { it.isDigit() }

    fun cadastrar(
        nome: String,
        email: String,
        matricula: String,
        senha: String,
        onSucesso: (PerfilUsuario) -> Unit,
        onErro: (String) -> Unit
    ) {
        val emailLimpo = email.trim()
        val matriculaRef = db.collection(MATRICULAS).document(matricula)
        matriculaRef.get()
            .addOnSuccessListener { existente ->
                if (existente.exists()) {
                    onErro("Usuário já cadastrado")
                    return@addOnSuccessListener
                }
                auth.createUserWithEmailAndPassword(emailLimpo, senha)
                    .addOnSuccessListener { resultado ->
                        val usuario = resultado.user
                        if (usuario == null) {
                            onErro(MENSAGEM_PADRAO)
                            return@addOnSuccessListener
                        }
                        val perfil = PerfilUsuario(usuario.uid, nome, emailLimpo, matricula, PerfilUsuario.PAPEL_ALUNO)
                        db.batch()
                            .set(
                                db.collection(USERS).document(usuario.uid),
                                mapOf(
                                    "nome" to perfil.nome,
                                    "email" to perfil.email,
                                    "matricula" to perfil.matricula,
                                    "papel" to perfil.papel,
                                    "criadoEm" to FieldValue.serverTimestamp()
                                ),
                                SetOptions.merge()
                            )
                            .set(matriculaRef, mapOf("uid" to usuario.uid, "email" to emailLimpo))
                            .commit()
                            .addOnSuccessListener { onSucesso(perfil) }
                            .addOnFailureListener { erro ->
                                // Sem o perfil no Firestore a conta fica incompleta: desfaz para permitir tentar de novo.
                                usuario.delete()
                                onErro(mensagem(erro))
                            }
                    }
                    .addOnFailureListener { onErro(mensagem(it)) }
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** [identificador] pode ser o e-mail ou a matrícula. */
    fun entrar(
        identificador: String,
        senha: String,
        onSucesso: (PerfilUsuario) -> Unit,
        onErro: (String) -> Unit
    ) {
        val id = identificador.trim()
        if ('@' in id) {
            entrarComEmail(id, senha, onSucesso, onErro)
            return
        }
        db.collection(MATRICULAS).document(id).get()
            .addOnSuccessListener { doc ->
                val email = doc.getString("email")
                if (email == null) onErro(MENSAGEM_CREDENCIAIS_INVALIDAS)
                else entrarComEmail(email, senha, onSucesso, onErro)
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun sair() = auth.signOut()

    fun emailAtual(): String? = auth.currentUser?.email

    fun mascararEmail(email: String): String {
        val limpo = email.trim()
        val arroba = limpo.indexOf('@')
        if (arroba <= 0) return limpo
        val usuario = limpo.substring(0, arroba)
        val dominio = limpo.substring(arroba)
        val visiveis = when {
            usuario.length <= 1 -> 0
            usuario.length <= 3 -> 1
            usuario.length <= 5 -> 2
            else -> 4
        }
        val ocultos = (usuario.length - visiveis).coerceAtLeast(1)
        return usuario.take(visiveis) + "*".repeat(ocultos) + dominio
    }

    fun recuperarSenhaPorMatricula(
        matricula: String,
        onSucesso: (emailMascarado: String) -> Unit,
        onNaoEncontrada: () -> Unit,
        onErro: (String) -> Unit
    ) {
        val mat = matricula.trim()
        if (!matriculaValida(mat)) {
            onNaoEncontrada()
            return
        }
        db.collection(MATRICULAS).document(mat).get()
            .addOnSuccessListener { doc ->
                val email = doc.getString("email")?.trim().orEmpty()
                if (email.isBlank()) {
                    onNaoEncontrada()
                    return@addOnSuccessListener
                }
                auth.sendPasswordResetEmail(email)
                    .addOnSuccessListener { onSucesso(mascararEmail(email)) }
                    .addOnFailureListener { onErro(mensagem(it)) }
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun carregarDadosConta(
        onSucesso: (PerfilUsuario?) -> Unit,
        onErro: (String) -> Unit = {}
    ) {
        val user = auth.currentUser ?: return onSucesso(null)

        fun lerPerfil() {
            db.collection(USERS).document(user.uid).get()
                .addOnSuccessListener { doc ->
                    val emailAuth = user.email.orEmpty()
                    val emailDoc = doc.getString("email").orEmpty()
                    val emailEfetivo = emailAuth.ifBlank { emailDoc }
                    val matricula = doc.getString("matricula").orEmpty()
                    if (emailAuth.isNotBlank() && !emailAuth.equals(emailDoc, ignoreCase = true)) {
                        sincronizarEmailNoFirestore(user.uid, matricula, emailAuth)
                    }
                    onSucesso(
                        PerfilUsuario(
                            uid = user.uid,
                            nome = doc.getString("nome").orEmpty(),
                            email = emailEfetivo,
                            matricula = matricula,
                            papel = doc.getString("papel") ?: PerfilUsuario.PAPEL_ALUNO
                        )
                    )
                }
                .addOnFailureListener { onErro(mensagem(it)) }
        }

        user.reload().addOnCompleteListener { lerPerfil() }
    }

    fun alterarSenha(
        senhaAtual: String,
        senhaNova: String,
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || email.isNullOrBlank()) {
            onErro("Faça login novamente para alterar sua senha.")
            return
        }
        val credencial = EmailAuthProvider.getCredential(email, senhaAtual)
        user.reauthenticate(credencial)
            .addOnSuccessListener {
                user.updatePassword(senhaNova)
                    .addOnSuccessListener { onSucesso() }
                    .addOnFailureListener { onErro(mensagem(it)) }
            }
            .addOnFailureListener { erro ->
                if (erro is FirebaseAuthInvalidCredentialsException) {
                    onErro("A senha atual está incorreta.")
                } else {
                    onErro(mensagem(erro))
                }
            }
    }

    fun atualizarEmail(
        novoEmail: String,
        senhaAtual: String? = null,
        onSucesso: (String) -> Unit,
        onRequerSenha: () -> Unit,
        onErro: (String) -> Unit
    ) {
        val emailLimpo = novoEmail.trim()
        val user = auth.currentUser
        val emailAtual = user?.email
        if (user == null || emailAtual.isNullOrBlank()) {
            onErro("Faça login novamente para alterar seu e-mail.")
            return
        }
        if (emailLimpo.equals(emailAtual, ignoreCase = true)) {
            onErro("O novo e-mail deve ser diferente do atual.")
            return
        }

        fun enviarVerificacao() {
            user.verifyBeforeUpdateEmail(emailLimpo)
                .addOnSuccessListener {
                    onSucesso("Enviamos um link de confirmação para $emailLimpo. Confirme no seu e-mail para concluir a alteração.")
                }
                .addOnFailureListener { erro ->
                    if (erro is FirebaseAuthRecentLoginRequiredException) {
                        onRequerSenha()
                    } else {
                        onErro(mensagem(erro))
                    }
                }
        }

        if (senhaAtual != null) {
            val credencial = EmailAuthProvider.getCredential(emailAtual, senhaAtual)
            user.reauthenticate(credencial)
                .addOnSuccessListener { enviarVerificacao() }
                .addOnFailureListener { erro ->
                    if (erro is FirebaseAuthInvalidCredentialsException) {
                        onErro("Senha incorreta.")
                    } else {
                        onErro(mensagem(erro))
                    }
                }
        } else {
            enviarVerificacao()
        }
    }

    private fun sincronizarEmailNoFirestore(
        uid: String,
        matricula: String,
        novoEmail: String
    ) {
        val batch = db.batch()
            .set(db.collection(USERS).document(uid), mapOf("email" to novoEmail), SetOptions.merge())
        if (matricula.isNotBlank()) {
            batch.set(
                db.collection(MATRICULAS).document(matricula),
                mapOf("uid" to uid, "email" to novoEmail),
                SetOptions.merge()
            )
        }
        batch.commit()
    }

    private fun entrarComEmail(
        email: String,
        senha: String,
        onSucesso: (PerfilUsuario) -> Unit,
        onErro: (String) -> Unit
    ) {
        auth.signInWithEmailAndPassword(email, senha)
            .addOnSuccessListener { resultado ->
                val user = resultado.user
                val uid = user?.uid
                if (uid == null) {
                    onErro(MENSAGEM_PADRAO)
                    return@addOnSuccessListener
                }
                db.collection(USERS).document(uid).get()
                    .addOnSuccessListener { doc ->
                        val emailAuth = user.email.orEmpty().ifBlank { email }
                        val emailDoc = doc.getString("email").orEmpty()
                        val matricula = doc.getString("matricula").orEmpty()
                        if (!emailAuth.equals(emailDoc, ignoreCase = true)) {
                            sincronizarEmailNoFirestore(uid, matricula, emailAuth)
                        }
                        onSucesso(
                            PerfilUsuario(
                                uid = uid,
                                nome = doc.getString("nome").orEmpty(),
                                email = emailAuth,
                                matricula = matricula,
                                papel = doc.getString("papel") ?: PerfilUsuario.PAPEL_ALUNO
                            )
                        )
                    }
                    .addOnFailureListener { erro ->
                        auth.signOut()
                        onErro(mensagem(erro))
                    }
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    private const val MENSAGEM_PADRAO = "Não foi possível concluir. Tente novamente."
    const val MENSAGEM_CREDENCIAIS_INVALIDAS = "Usuário não encontrado ou senha incorreta"

    private fun mensagem(erro: Exception): String = when (erro) {
        is FirebaseNetworkException -> "Sem conexão com a internet. Tente novamente."
        is FirebaseTooManyRequestsException -> "Muitas tentativas. Aguarde um pouco e tente novamente."
        is FirebaseAuthWeakPasswordException -> "A senha precisa ter pelo menos $SENHA_MINIMA caracteres."
        is FirebaseAuthUserCollisionException -> "Este e-mail já está cadastrado."
        is FirebaseAuthInvalidUserException -> MENSAGEM_CREDENCIAIS_INVALIDAS
        is FirebaseAuthInvalidCredentialsException ->
            if (erro.errorCode == "ERROR_INVALID_EMAIL") "E-mail inválido."
            else MENSAGEM_CREDENCIAIS_INVALIDAS
        is FirebaseFirestoreException ->
            if (erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                "Sem permissão para acessar o banco de dados."
            else if (erro.code == FirebaseFirestoreException.Code.UNAVAILABLE)
                "Sem conexão com a internet. Tente novamente."
            else MENSAGEM_PADRAO
        else -> MENSAGEM_PADRAO
    }
}
