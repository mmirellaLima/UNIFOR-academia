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

    // ---- Exercícios concluídos (RF10.7 a 10.9) ----
    // users/{uid}/execucoes/{yyyy-MM-dd}_{letra}: { letra, data, concluidos: [nomes], atualizadoEm }

    private fun hoje(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun execucaoDeHoje(letra: String) = FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
        db.collection("users").document(uid).collection("execucoes").document("${hoje()}_$letra")
    }

    /** Nomes dos exercícios que o aluno logado já concluiu hoje neste treino. */
    fun carregarConcluidos(letra: String, onSucesso: (Set<String>) -> Unit, onErro: (String) -> Unit) {
        val ref = execucaoDeHoje(letra) ?: return onSucesso(emptySet())
        ref.get()
            .addOnSuccessListener { doc ->
                onSucesso((doc.get("concluidos") as? List<*>).orEmpty().filterIsInstance<String>().toSet())
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun marcarConcluido(
        letra: String,
        nomeExercicio: String,
        concluido: Boolean,
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        val ref = execucaoDeHoje(letra) ?: return onErro("Faça login para registrar seus treinos.")
        ref.set(
            mapOf(
                "letra" to letra,
                "data" to hoje(),
                "concluidos" to if (concluido) FieldValue.arrayUnion(nomeExercicio)
                else FieldValue.arrayRemove(nomeExercicio),
                "atualizadoEm" to FieldValue.serverTimestamp()
            ),
            com.google.firebase.firestore.SetOptions.merge()
        )
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Um dia de treino: os exercícios concluídos no Treino [letra] em [data] (yyyy-MM-dd). */
    data class Execucao(val data: String, val letra: String, val concluidos: List<String>)

    /** Execuções do aluno logado a partir de [desde] (yyyy-MM-dd), mais recentes primeiro. */
    fun carregarExecucoesDesde(desde: String, onSucesso: (List<Execucao>) -> Unit, onErro: (String) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return onSucesso(emptyList())
        db.collection("users").document(uid).collection("execucoes")
            .whereGreaterThanOrEqualTo("data", desde).get()
            .addOnSuccessListener { snap ->
                onSucesso(snap.documents.mapNotNull { doc ->
                    val data = doc.getString("data") ?: return@mapNotNull null
                    Execucao(
                        data = data,
                        letra = doc.getString("letra").orEmpty(),
                        concluidos = (doc.get("concluidos") as? List<*>).orEmpty().filterIsInstance<String>()
                    )
                }.filter { it.concluidos.isNotEmpty() }.sortedByDescending { it.data })
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Todos os treinos (A a D) do aluno logado; letras sem exercícios ficam de fora. */
    fun carregarTodosMeus(onSucesso: (Map<String, List<Exercicio>>) -> Unit, onErro: (String) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return onSucesso(emptyMap())
        db.collection("users").document(uid).collection("treinos").get()
            .addOnSuccessListener { snap ->
                onSucesso(snap.documents.associate { doc ->
                    doc.id to (doc.get("exercicios") as? List<*>).orEmpty()
                        .mapNotNull { (it as? Map<*, *>)?.let(Exercicio::fromMap) }
                }.filterValues { it.isNotEmpty() }.toSortedMap())
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Tempo estimado de um exercício: cada série ~45s de execução + o descanso. */
    fun minutosEstimados(ex: Exercicio): Int = ((ex.series * (45 + ex.descansoSegundos)) / 60.0).toInt().coerceAtLeast(1)

    private fun mensagem(erro: Exception): String = when {
        erro is FirebaseNetworkException -> "Sem conexão com a internet. Tente novamente."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Sem permissão. Entre com uma conta de administrador."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Sem conexão com a internet. Tente novamente."
        else -> "Não foi possível concluir. Tente novamente."
    }
}
