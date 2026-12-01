package com.example.myapplication.treinos

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException

/** Aluno encontrado pela matrícula, para o admin montar o treino dele. */
data class AlunoResumo(val uid: String, val nome: String, val matricula: String)

/**
 * Treinos de cada aluno no Firestore: `users/{uid}/treinos/{letra}` com
 * `nome` ("Treino A"), `exercicios` (lista) e `atualizadoEm`.
 */
object TreinosRepository {
    val LETRAS = listOf("A", "B", "C", "D")

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private fun treinoRef(uid: String, letra: String) =
        db.collection("users").document(uid).collection("treinos").document(letra)

    fun buscarAluno(matricula: String, onSucesso: (AlunoResumo) -> Unit, onErro: (String) -> Unit) {
        db.collection("matriculas").document(matricula).get()
            .addOnSuccessListener { doc ->
                val uid = doc.getString("uid")
                if (uid == null) {
                    onErro("Nenhum aluno com essa matrícula.")
                    return@addOnSuccessListener
                }
                db.collection("users").document(uid).get()
                    .addOnSuccessListener { perfil ->
                        onSucesso(AlunoResumo(uid, perfil.getString("nome").orEmpty(), matricula))
                    }
                    .addOnFailureListener { onErro(mensagem(it)) }
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun carregar(uid: String, letra: String, onSucesso: (List<Exercicio>) -> Unit, onErro: (String) -> Unit) {
        treinoRef(uid, letra).get()
            .addOnSuccessListener { doc ->
                val lista = (doc.get("exercicios") as? List<*>).orEmpty()
                    .mapNotNull { (it as? Map<*, *>)?.let(Exercicio::fromMap) }
                onSucesso(lista)
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Treino do aluno logado. */
    fun carregarMeu(letra: String, onSucesso: (List<Exercicio>) -> Unit, onErro: (String) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            onErro("Faça login para ver seus treinos.")
            return
        }
        carregar(uid, letra, onSucesso, onErro)
    }

    fun salvar(
        uid: String,
        letra: String,
        exercicios: List<Exercicio>,
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        treinoRef(uid, letra).set(
            mapOf(
                "nome" to "Treino $letra",
                "exercicios" to exercicios.map { it.toMap() },
                "atualizadoEm" to FieldValue.serverTimestamp(),
                "atualizadoPor" to FirebaseAuth.getInstance().currentUser?.uid
            )
        )
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    private fun mensagem(erro: Exception): String = when {
        erro is FirebaseNetworkException -> "Sem conexão com a internet. Tente novamente."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Sem permissão. Entre com uma conta de administrador."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Sem conexão com a internet. Tente novamente."
        else -> "Não foi possível concluir. Tente novamente."
    }
}
