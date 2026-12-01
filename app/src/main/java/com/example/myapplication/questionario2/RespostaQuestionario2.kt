package com.example.myapplication.questionario2

/** Chaves estáveis: os dados do banco não dependem dos IDs do layout nem do idioma. */
enum class EtapaQuestionario2(val chave: String) {
    ORIGEM("origem"), MOTIVO("motivo"), FREQUENCIA("frequencia"),
    INATIVIDADE("inatividade"), EXPERIENCIA("experiencia"), LESAO("lesao"),
    DOR("dor"), HABITOS("habitos"), CIRURGIA("cirurgia")
}

data class RespostaQuestionario2(
    val opcoes: List<String> = emptyList(),
    val texto: String = "",
    val sim: Boolean? = null,
    val dias: Int? = null,
    val fuma: Boolean? = null,
    val alcool: Boolean? = null
) {
    fun valida(etapa: EtapaQuestionario2): Boolean = when (etapa) {
        EtapaQuestionario2.ORIGEM, EtapaQuestionario2.MOTIVO -> {
            val permitidas = if (etapa == EtapaQuestionario2.ORIGEM) ORIGENS else MOTIVOS
            opcoes.isNotEmpty() && opcoes.distinct().size == opcoes.size &&
                opcoes.all { it in permitidas } && ("outro" !in opcoes || texto.isNotBlank()) && texto.length <= 120
        }
        EtapaQuestionario2.FREQUENCIA -> dias in 1..7
        EtapaQuestionario2.INATIVIDADE -> texto.isNotBlank() && texto.length <= 500
        EtapaQuestionario2.EXPERIENCIA -> sim != null
        EtapaQuestionario2.LESAO, EtapaQuestionario2.DOR, EtapaQuestionario2.CIRURGIA ->
            sim != null && (sim == false || texto.isNotBlank()) && texto.length <= 500
        EtapaQuestionario2.HABITOS -> fuma != null && alcool != null
    }

    fun paraMapa(etapa: EtapaQuestionario2): Map<String, Any> = when (etapa) {
        EtapaQuestionario2.ORIGEM, EtapaQuestionario2.MOTIVO -> mapOf(
            "opcoes" to opcoes, "outro" to if ("outro" in opcoes) texto.trim() else "")
        EtapaQuestionario2.FREQUENCIA -> mapOf("diasPorSemana" to requireNotNull(dias))
        EtapaQuestionario2.INATIVIDADE -> mapOf("tempoSemExercicios" to texto.trim())
        EtapaQuestionario2.EXPERIENCIA -> mapOf("jaPraticou" to requireNotNull(sim))
        EtapaQuestionario2.LESAO, EtapaQuestionario2.DOR, EtapaQuestionario2.CIRURGIA -> mapOf(
            "resposta" to requireNotNull(sim), "detalhes" to if (sim) texto.trim() else "")
        EtapaQuestionario2.HABITOS -> mapOf("fuma" to requireNotNull(fuma), "ingereAlcool" to requireNotNull(alcool))
    }

    companion object {
        val ORIGENS = setOf("instagram", "facebook", "youtube", "indicacao", "google", "outro")
        val MOTIVOS = setOf("preco", "indicacao", "indicacao_profissional", "servico", "mobilidade", "aluno_funcionario", "outro")

        fun doMapa(etapa: EtapaQuestionario2, dados: Any?): RespostaQuestionario2? {
            val mapa = dados as? Map<*, *> ?: return null
            val resposta = when (etapa) {
                EtapaQuestionario2.ORIGEM, EtapaQuestionario2.MOTIVO -> {
                    val lista = mapa["opcoes"] as? List<*> ?: return null
                    if (lista.any { it !is String }) return null
                    RespostaQuestionario2(opcoes = lista.filterIsInstance<String>(), texto = mapa["outro"] as? String ?: "")
                }
                EtapaQuestionario2.FREQUENCIA -> {
                    val numero = mapa["diasPorSemana"] as? Number ?: return null
                    val dias = numero.toInt()
                    if (numero.toDouble() != dias.toDouble()) return null
                    RespostaQuestionario2(dias = dias)
                }
                EtapaQuestionario2.INATIVIDADE -> RespostaQuestionario2(texto = mapa["tempoSemExercicios"] as? String ?: "")
                EtapaQuestionario2.EXPERIENCIA -> RespostaQuestionario2(sim = mapa["jaPraticou"] as? Boolean)
                EtapaQuestionario2.LESAO, EtapaQuestionario2.DOR, EtapaQuestionario2.CIRURGIA -> {
                    val sim = mapa["resposta"] as? Boolean
                    RespostaQuestionario2(sim = sim, texto = if (sim == true) mapa["detalhes"] as? String ?: "" else "")
                }
                EtapaQuestionario2.HABITOS -> RespostaQuestionario2(fuma = mapa["fuma"] as? Boolean, alcool = mapa["ingereAlcool"] as? Boolean)
            }
            return resposta.takeIf { it.valida(etapa) }
        }
    }
}
