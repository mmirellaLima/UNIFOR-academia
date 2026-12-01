package com.example.myapplication.questionario2

import org.junit.Assert.*
import org.junit.Test

class RespostaQuestionario2Test {
    @Test fun todasAsEtapasPodemSerSalvasECarregadasSemPerderValores() {
        val respostas = mapOf(
            EtapaQuestionario2.ORIGEM to RespostaQuestionario2(opcoes = listOf("instagram", "outro"), texto = "Evento"),
            EtapaQuestionario2.MOTIVO to RespostaQuestionario2(opcoes = listOf("preco", "aluno_funcionario")),
            EtapaQuestionario2.FREQUENCIA to RespostaQuestionario2(dias = 3),
            EtapaQuestionario2.INATIVIDADE to RespostaQuestionario2(texto = "Dois meses"),
            EtapaQuestionario2.EXPERIENCIA to RespostaQuestionario2(sim = false),
            EtapaQuestionario2.LESAO to RespostaQuestionario2(sim = true, texto = "Lesão de teste"),
            EtapaQuestionario2.DOR to RespostaQuestionario2(sim = false),
            EtapaQuestionario2.HABITOS to RespostaQuestionario2(fuma = false, alcool = true),
            EtapaQuestionario2.CIRURGIA to RespostaQuestionario2(sim = false)
        )
        respostas.forEach { (etapa, resposta) ->
            assertTrue(etapa.chave, resposta.valida(etapa))
            assertEquals(etapa.chave, resposta, RespostaQuestionario2.doMapa(etapa, resposta.paraMapa(etapa)))
        }
        assertEquals(EtapaQuestionario2.entries.size, respostas.size)
    }
    @Test fun naoEnviaDetalhesAntigosQuandoMudaParaNao() {
        val resposta = RespostaQuestionario2(sim = false, texto = "Informação anterior")
        assertEquals("", resposta.paraMapa(EtapaQuestionario2.LESAO)["detalhes"])
        assertEquals("", RespostaQuestionario2.doMapa(EtapaQuestionario2.LESAO, mapOf("resposta" to false, "detalhes" to "Antigo"))?.texto)
    }
    @Test fun outroExigeDescricaoENaoAceitaCodigosDesconhecidos() {
        assertFalse(RespostaQuestionario2(opcoes = listOf("outro"), texto = " ").valida(EtapaQuestionario2.ORIGEM))
        assertFalse(RespostaQuestionario2(opcoes = listOf("inventado")).valida(EtapaQuestionario2.ORIGEM))
        assertNull(RespostaQuestionario2.doMapa(EtapaQuestionario2.MOTIVO, mapOf("opcoes" to listOf(123))))
    }
    @Test fun frequenciaPrecisaSerUmInteiroDeUmASete() {
        assertNull(RespostaQuestionario2.doMapa(EtapaQuestionario2.FREQUENCIA, mapOf("diasPorSemana" to 2.5)))
        assertNull(RespostaQuestionario2.doMapa(EtapaQuestionario2.FREQUENCIA, mapOf("diasPorSemana" to 8L)))
        assertEquals(3, RespostaQuestionario2.doMapa(EtapaQuestionario2.FREQUENCIA, mapOf("diasPorSemana" to 3L))?.dias)
    }
    @Test fun falsoNaoPodeSerConfundidoComPerguntaNaoRespondida() {
        assertTrue(RespostaQuestionario2(fuma = false, alcool = false).valida(EtapaQuestionario2.HABITOS))
        assertFalse(RespostaQuestionario2(fuma = false).valida(EtapaQuestionario2.HABITOS))
        assertNull(RespostaQuestionario2.doMapa(EtapaQuestionario2.EXPERIENCIA, mapOf("jaPraticou" to "false")))
    }
    @Test fun naoMantemTextoDeOutroQuandoOpcaoFoiDesmarcada() {
        val resposta = RespostaQuestionario2(opcoes = listOf("instagram"), texto = "Texto antigo")
        assertEquals("", resposta.paraMapa(EtapaQuestionario2.ORIGEM)["outro"])
    }
}
