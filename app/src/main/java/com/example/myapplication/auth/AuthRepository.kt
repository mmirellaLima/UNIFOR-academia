package com.example.myapplication.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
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

    private fun entrarComEmail(
        email: String,
        senha: String,
        onSucesso: (PerfilUsuario) -> Unit,
        onErro: (String) -> Unit
    ) {
        auth.signInWithEmailAndPassword(email, senha)
            .addOnSuccessListener { resultado ->
                val uid = resultado.user?.uid
                if (uid == null) {
                    onErro(MENSAGEM_PADRAO)
                    return@addOnSuccessListener
                }
                db.collection(USERS).document(uid).get()
                    .addOnSuccessListener { doc ->
                        onSucesso(
                            PerfilUsuario(
                                uid = uid,
                                nome = doc.getString("nome").orEmpty(),
                                email = doc.getString("email") ?: email,
                                matricula = doc.getString("matricula").orEmpty(),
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
