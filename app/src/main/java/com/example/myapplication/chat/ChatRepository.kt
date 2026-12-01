package com.example.myapplication.chat

import com.example.myapplication.Mensagem
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository
import com.example.myapplication.progresso.MedidaCorporal
import com.example.myapplication.progresso.ProgressoRepository
import com.example.myapplication.questionario2.EtapaQuestionario2
import com.example.myapplication.questionario2.RespostaQuestionario2
import com.example.myapplication.saude.Questionario1Repository
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

data class ContextoAluno(
    val uid: String = "",
    val nome: String = "",
    val matricula: String = "",
    val email: String = "",
    val idade: Int? = null,
    val peso: Double? = null,
    val pesoInicial: Double? = null,
    val alturaCm: Int? = null,
    val massaMuscular: Double? = null,
    val percentualGordura: Double? = null,
    val objetivos: List<String> = emptyList(),
    val q1Respostas: List<String> = emptyList(),
    val condicoesSaudeSim: List<String> = emptyList(),
    val alertaSaudeQ1: Boolean = false,
    val frequenciaSemanal: Int? = null,
    val tempoSemExercicios: String = "",
    val jaPraticouAcademia: Boolean? = null,
    val possuiLesao: Boolean? = null,
    val detalhesLesao: String = "",
    val possuiDor: Boolean? = null,
    val detalhesDor: String = "",
    val fuma: Boolean? = null,
    val ingereAlcool: Boolean? = null,
    val fezCirurgia: Boolean? = null,
    val detalhesCirurgia: String = "",
    val historicoMedidas: List<MedidaCorporal> = emptyList(),
    val treinos: Map<String, List<Exercicio>> = emptyMap(),
    val execucoesRecentes: List<TreinosRepository.Execucao> = emptyList(),
    val aulasDisponiveis: List<Aula> = emptyList()
)

object ChatRepository {
    val DESCRICOES_Q1 = listOf(
        "Condição cardíaca ou recomendação de atividade física sob supervisão médica",
        "Dor no peito ao realizar atividades físicas",
        "Dor no peito mesmo sem realizar esforço físico",
        "Episódios frequentes de tontura ou perda de equilíbrio",
        "Problema ósseo ou articular que pode ser agravado por exercícios",
        "Pressão arterial elevada ou problema circulatório",
        "Diabetes (atual ou histórico)",
        "Indicação de profissional de saúde para evitar exercícios",
        "Gestante ou pós-parto nos últimos seis meses",
        "Uso de medicação que pode afetar a resposta ao exercício"
    )

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val uidAtual: String? get() = FirebaseAuth.getInstance().currentUser?.uid

    fun extrairCondicoesSaudeSim(respostasQ1: List<String>): List<String> =
        respostasQ1.mapIndexedNotNull { index, valor ->
            if (valor.equals("Sim", ignoreCase = true) && index in DESCRICOES_Q1.indices) {
                DESCRICOES_Q1[index]
            } else {
                null
            }
        }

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
        var pendentes = 5
        var contexto = ContextoAluno(uid = uid)

        fun concluirUm() {
            pendentes--
            if (pendentes == 0) onPronto(contexto)
        }

        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                val q1Mapa = doc.get("questionario1.respostas") as? Map<*, *>
                val q1Respostas = Questionario1Repository.lerRespostasDoMapa(q1Mapa)
                val condicoesSim = extrairCondicoesSaudeSim(q1Respostas)

                val q2Mapa = doc.get("questionario2.respostas") as? Map<*, *>
                fun lerQ2(etapa: EtapaQuestionario2) = RespostaQuestionario2.doMapa(etapa, q2Mapa?.get(etapa.chave))

                val freq = lerQ2(EtapaQuestionario2.FREQUENCIA)
                val inat = lerQ2(EtapaQuestionario2.INATIVIDADE)
                val exp = lerQ2(EtapaQuestionario2.EXPERIENCIA)
                val lesao = lerQ2(EtapaQuestionario2.LESAO)
                val dor = lerQ2(EtapaQuestionario2.DOR)
                val habitos = lerQ2(EtapaQuestionario2.HABITOS)
                val cirurgia = lerQ2(EtapaQuestionario2.CIRURGIA)

                val objetivos = (doc.get("objetivos") as? List<*>).orEmpty().filterIsInstance<String>()
                contexto = contexto.copy(
                    nome = doc.getString("nome").orEmpty(),
                    matricula = doc.getString("matricula").orEmpty(),
                    email = doc.getString("email") ?: FirebaseAuth.getInstance().currentUser?.email.orEmpty(),
                    idade = (doc.get("idade") as? Number)?.toInt(),
                    peso = (doc.get("peso") as? Number)?.toDouble(),
                    pesoInicial = (doc.get("pesoInicial") as? Number)?.toDouble(),
                    alturaCm = (doc.get("altura") as? Number)?.toInt(),
                    massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                    percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble(),
                    objetivos = objetivos,
                    q1Respostas = q1Respostas,
                    condicoesSaudeSim = condicoesSim,
                    alertaSaudeQ1 = condicoesSim.isNotEmpty(),
                    frequenciaSemanal = freq?.dias,
                    tempoSemExercicios = inat?.texto.orEmpty(),
                    jaPraticouAcademia = exp?.sim,
                    possuiLesao = lesao?.sim,
                    detalhesLesao = lesao?.texto.orEmpty(),
                    possuiDor = dor?.sim,
                    detalhesDor = dor?.texto.orEmpty(),
                    fuma = habitos?.fuma,
                    ingereAlcool = habitos?.alcool,
                    fezCirurgia = cirurgia?.sim,
                    detalhesCirurgia = cirurgia?.texto.orEmpty()
                )
                concluirUm()
            }
            .addOnFailureListener { concluirUm() }

        ProgressoRepository.carregarHistoricoMedidas(
            onSucesso = { lista ->
                contexto = contexto.copy(historicoMedidas = lista)
                concluirUm()
            },
            onErro = { concluirUm() }
        )

        TreinosRepository.carregarTodosMeus(
            onSucesso = { mapa ->
                contexto = contexto.copy(treinos = mapa)
                concluirUm()
            },
            onErro = { concluirUm() }
        )

        TreinosRepository.carregarExecucoesDesde(
            desde = AulasRepository.dia(-30),
            onSucesso = { lista ->
                contexto = contexto.copy(execucoesRecentes = lista)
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
