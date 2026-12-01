package com.example.myapplication.saude

import com.example.myapplication.aulas.AulasRepository
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions

/** Estado salvo do Questionário 1 (RF05.6 a RF05.15) e medidas iniciais em `users/{uid}`. */
data class DadosQuestionario1(
    val respostas: List<String>,
    val termosAceitos: Boolean,
    val concluido: Boolean,
    val idade: Int?,
    val peso: Double?,
    val altura: Int?
)

/**
 * Persiste o Questionário 1 (10 perguntas de saúde + termo de responsabilidade) e as medidas
 * iniciais do onboarding (`idade`, `peso`, `altura`) no documento `users/{uid}` com merge,
 * preservando nome, matrícula, papel, objetivos e questionario2.
 */
object Questionario1Repository {
    const val TOTAL_PERGUNTAS = 10
    private val RESPOSTAS_VALIDAS = setOf("Sim", "Não")

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val uidAtual: String? get() = FirebaseAuth.getInstance().currentUser?.uid

    fun usuarioLogado(): Boolean = uidAtual != null

    fun chavePergunta(indice: Int): String = "p${indice + 1}"

    fun respostaValida(resposta: String): Boolean = resposta in RESPOSTAS_VALIDAS

    fun todasRespondidas(respostas: List<String>): Boolean =
        respostas.size == TOTAL_PERGUNTAS && respostas.all(::respostaValida)

    fun montarMapaRespostas(respostas: List<String>): Map<String, String> =
        respostas.mapIndexedNotNull { indice, valor ->
            if (indice in 0 until TOTAL_PERGUNTAS && respostaValida(valor)) {
                chavePergunta(indice) to valor
            } else {
                null
            }
        }.toMap()

    fun lerRespostasDoMapa(dados: Map<*, *>?): List<String> =
        List(TOTAL_PERGUNTAS) { indice ->
            val valor = dados?.get(chavePergunta(indice)) as? String
            if (valor != null && respostaValida(valor)) valor else ""
        }

    fun carregar(
        onSucesso: (DadosQuestionario1?) -> Unit,
        onErro: (String) -> Unit = {}
    ) {
        val uid = uidAtual ?: return onSucesso(null)
        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                val q1 = doc.get("questionario1") as? Map<*, *>
                val respostas = lerRespostasDoMapa(q1?.get("respostas") as? Map<*, *>)
                val termosAceitos = q1?.get("termosAceitos") as? Boolean ?: false
                val concluido = q1?.get("concluido") as? Boolean ?: false
                val idade = (doc.get("idade") as? Number)?.toInt()
                val peso = (doc.get("peso") as? Number)?.toDouble()
                val altura = (doc.get("altura") as? Number)?.toInt()
                onSucesso(DadosQuestionario1(respostas, termosAceitos, concluido, idade, peso, altura))
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /**
     * Salva idade, peso e altura no perfil `users/{uid}` e garante o registro inicial
     * de peso em `users/{uid}/medidas/{hoje}` caso o aluno ainda não tenha histórico.
     */
    fun salvarMedidasIniciais(
        idade: Int,
        peso: Double,
        alturaCm: Int,
        onSucesso: () -> Unit = {},
        onErro: (String) -> Unit = {}
    ) {
        val uid = uidAtual ?: return onSucesso()
        val userRef = db.collection("users").document(uid)
        userRef.set(
            mapOf(
                "idade" to idade,
                "peso" to peso,
                "pesoInicial" to peso,
                "altura" to alturaCm,
                "medidasAtualizadasEm" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).addOnSuccessListener {
            val medidasRef = userRef.collection("medidas")
            medidasRef.limit(1).get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) {
                        val hoje = AulasRepository.dia(0)
                        medidasRef.document("inicial").set(
                            mapOf(
                                "data" to hoje,
                                "peso" to peso,
                                "inicial" to true,
                                "criadoEmMs" to 0L,
                                "atualizadoEm" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).addOnCompleteListener { onSucesso() }
                    } else {
                        onSucesso()
                    }
                }
                .addOnFailureListener { onSucesso() }
        }.addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Salva uma pergunta individual (índice 0..9 -> p1..p10) no Firestore com merge. */
    fun salvarResposta(
        indice: Int,
        resposta: String,
        onSucesso: () -> Unit = {},
        onErro: (String) -> Unit = {}
    ) {
        if (indice !in 0 until TOTAL_PERGUNTAS || !respostaValida(resposta)) {
            onErro("Resposta inválida.")
            return
        }
        val uid = uidAtual ?: return onSucesso()
        db.collection("users").document(uid).set(
            mapOf(
                "questionario1" to mapOf(
                    "versao" to 1,
                    "respostas" to mapOf(chavePergunta(indice) to resposta),
                    "concluido" to false,
                    "concluidoEm" to FieldValue.delete(),
                    "atualizadoEm" to FieldValue.serverTimestamp()
                )
            ),
            SetOptions.merge()
        )
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Valida as 10 perguntas + termos e grava a conclusão do Questionário 1 em `users/{uid}`. */
    fun concluir(
        respostas: List<String>,
        termosAceitos: Boolean,
        idade: Int? = null,
        peso: Double? = null,
        alturaCm: Int? = null,
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        if (!todasRespondidas(respostas)) {
            onErro("Responda todas as 10 perguntas de saúde antes de concluir.")
            return
        }
        if (!termosAceitos) {
            onErro("Aceite o termo de responsabilidade para continuar.")
            return
        }
        val uid = uidAtual ?: return onSucesso()
        val payload = mutableMapOf<String, Any>(
            "questionario1" to mapOf(
                "versao" to 1,
                "respostas" to montarMapaRespostas(respostas),
                "termosAceitos" to true,
                "concluido" to true,
                "concluidoEm" to FieldValue.serverTimestamp(),
                "atualizadoEm" to FieldValue.serverTimestamp()
            )
        )
        if (idade != null && idade > 0) payload["idade"] = idade
        if (peso != null && peso > 0.0) {
            payload["peso"] = peso
            payload["pesoInicial"] = peso
        }
        if (alturaCm != null && alturaCm > 0) payload["altura"] = alturaCm

        db.collection("users").document(uid).set(payload, SetOptions.merge())
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    private fun mensagem(erro: Exception): String = when {
        erro is FirebaseNetworkException -> "Sem conexão com a internet. Tente novamente."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Sem permissão para salvar o questionário."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Sem conexão com a internet. Tente novamente."
        else -> "Não foi possível salvar no servidor. Tente novamente."
    }
}
