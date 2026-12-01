package com.example.myapplication.chat

import com.example.myapplication.Mensagem
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

/** Resumo dos dados reais do aluno no Firestore para personalizar as respostas da MoemIA Fit. */
data class ContextoAluno(
    val nome: String = "",
    val idade: Int? = null,
    val peso: Double? = null,
    val alturaCm: Int? = null,
    val massaMuscular: Double? = null,
    val percentualGordura: Double? = null,
    val objetivos: List<String> = emptyList(),
    val alertaSaudeQ1: Boolean = false,
    val treinos: Map<String, List<Exercicio>> = emptyMap(),
    val aulasDisponiveis: List<Aula> = emptyList()
)

/**
 * Persiste o histórico do chat MoemIA Fit em `users/{uid}/chat/{id}` e carrega o contexto
 * real do aluno (perfil, medidas, objetivos, questionário de saúde, treinos e aulas).
 */
object ChatRepository {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val uidAtual: String? get() = FirebaseAuth.getInstance().currentUser?.uid

    fun usuarioLogado(): Boolean = uidAtual != null

    fun carregarHistorico(
        onSucesso: (List<Mensagem>) -> Unit,
        onErro: () -> Unit = {}
    ) {
        val uid = uidAtual ?: return onSucesso(emptyList())
        db.collection("users").document(uid).collection("chat").get()
            .addOnSuccessListener { snap ->
                val itens = snap.documents.mapNotNull { doc ->
                    val texto = doc.getString("texto") ?: return@mapNotNull null
                    val enviada = doc.getBoolean("enviada") ?: false
                    val criadoEmMs = (doc.get("criadoEmMs") as? Number)?.toLong() ?: 0L
                    Triple(criadoEmMs, doc.id, Mensagem(texto = texto, enviada = enviada))
                }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
                onSucesso(itens)
            }
            .addOnFailureListener { onErro() }
    }

    fun salvarMensagem(
        texto: String,
        enviada: Boolean,
        criadoEmMs: Long = System.currentTimeMillis()
    ) {
        val uid = uidAtual ?: return
        val docId = "${criadoEmMs}_${if (enviada) "u" else "a"}"
        db.collection("users").document(uid).collection("chat").document(docId).set(
            mapOf(
                "texto" to texto,
                "enviada" to enviada,
                "criadoEmMs" to criadoEmMs,
                "criadoEm" to FieldValue.serverTimestamp()
            )
        )
    }

    fun limparHistorico(
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        val uid = uidAtual ?: return onSucesso()
        val ref = db.collection("users").document(uid).collection("chat")
        ref.get()
            .addOnSuccessListener { snap ->
                if (snap.isEmpty) {
                    onSucesso()
                    return@addOnSuccessListener
                }
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                batch.commit()
                    .addOnSuccessListener { onSucesso() }
                    .addOnFailureListener { onErro("Não foi possível limpar o histórico.") }
            }
            .addOnFailureListener { onErro("Não foi possível limpar o histórico.") }
    }

    fun carregarContextoAluno(onPronto: (ContextoAluno) -> Unit) {
        val uid = uidAtual ?: return onPronto(ContextoAluno())
        var pendentes = 3
        var contexto = ContextoAluno()

        fun concluirUm() {
            pendentes--
            if (pendentes == 0) onPronto(contexto)
        }

        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                val q1Respostas = (doc.get("questionario1.respostas") as? Map<*, *>)?.values
                    ?.filterIsInstance<String>().orEmpty()
                val alerta = q1Respostas.any { it.equals("Sim", ignoreCase = true) }
                val objetivos = (doc.get("objetivos") as? List<*>).orEmpty().filterIsInstance<String>()
                contexto = contexto.copy(
                    nome = doc.getString("nome").orEmpty(),
                    idade = (doc.get("idade") as? Number)?.toInt(),
                    peso = (doc.get("peso") as? Number)?.toDouble(),
                    alturaCm = (doc.get("altura") as? Number)?.toInt(),
                    massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                    percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble(),
                    objetivos = objetivos,
                    alertaSaudeQ1 = alerta
                )
                concluirUm()
            }
            .addOnFailureListener { concluirUm() }

        TreinosRepository.carregarTodosMeus(
            onSucesso = { mapa ->
                contexto = contexto.copy(treinos = mapa)
                concluirUm()
            },
            onErro = { concluirUm() }
        )

        val datas = listOf(AulasRepository.dia(0), AulasRepository.dia(1))
        db.collection("aulas").whereIn("data", datas).get()
            .addOnSuccessListener { snap ->
                val aulas = snap.documents.mapNotNull(Aula::de)
                    .filter { it.status != Aula.STATUS_CANCELADA }
                    .sortedWith(compareBy({ it.data }, { it.minutosInicio ?: Int.MAX_VALUE }))
                contexto = contexto.copy(aulasDisponiveis = aulas)
                concluirUm()
            }
            .addOnFailureListener { concluirUm() }
    }
}
