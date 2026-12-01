package com.example.myapplication.chat

import com.example.myapplication.Mensagem
import com.example.myapplication.progresso.MedidaCorporal
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoemIaServiceTest {

    @Test
    fun montaPayloadInteractionsComModeloAtualESteps() {
        val historico = listOf(
            Mensagem("Oi!", enviada = true),
            Mensagem("Olá! Como posso ajudar?", enviada = false),
            Mensagem("Me ajude com uma dieta para hipertrofia", enviada = true)
        )
        val json = MoemIaService.montarCorpoInteractions("Instrução de teste", historico)

        assertTrue(json.contains("\"model\":\"gemini-4-hydrogen\""))
        assertTrue(json.contains("\"store\":false"))
        assertTrue(json.contains("\"type\":\"user_input\""))
        assertTrue(json.contains("\"type\":\"model_output\""))
        assertTrue(json.contains("dieta para hipertrofia"))
    }

    @Test
    fun extraiTextoDeStepsModelOutputIgnorandoThought() {
        val respostaJson = """
            {
              "id": "int_123",
              "status": "completed",
              "steps": [
                {
                  "type": "thought",
                  "content": [{"type": "text", "text": "pensamento interno"}]
                },
                {
                  "type": "model_output",
                  "content": [
                    {"type": "text", "text": "Claro! Posso montar uma sugestão de dieta.\nQuantas refeições você faz?"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val texto = MoemIaService.extrairTextoResposta(respostaJson)
        assertEquals("Claro! Posso montar uma sugestão de dieta.\nQuantas refeições você faz?", texto)
    }

    @Test
    fun extraiTextoRetornaNullParaJsonInvalido() {
        assertNull(MoemIaService.extrairTextoResposta("nao e json"))
        assertNull(MoemIaService.extrairTextoResposta("""{"steps":[]}"""))
    }

    @Test
    fun fallbackLocalRespondeDietaComPesoRealDoAluno() {
        val ctx = ContextoAluno(
            nome = "Laura Soares",
            peso = 60.0,
            alturaCm = 167,
            objetivos = listOf("Hipertrofia Muscular")
        )
        val resp = MoemIaService.responderLocal("Me ajude a montar uma dieta para um treino de hipertrofia", ctx)
        assertTrue(resp.contains("hipertrofia"))
        assertTrue(resp.contains("60 kg"))
        assertTrue(resp.contains("proteína"))
    }

    @Test
    fun fallbackLocalListaFichaRealECalculaImc() {
        val ctx = ContextoAluno(
            nome = "Lucas Vasconcelo",
            peso = 75.0,
            alturaCm = 175,
            treinos = mapOf(
                "A" to listOf(Exercicio("Supino máquina", "supino_maquina", 4, 12, 60, "Peito"))
            )
        )
        val respTreino = MoemIaService.responderLocal("Qual é o meu treino A?", ctx)
        assertTrue(respTreino.contains("Supino máquina"))
        assertTrue(respTreino.contains("4x12"))

        val respImc = MoemIaService.responderLocal("Qual o meu IMC atual?", ctx)
        assertTrue(respImc.contains("24,5"))
        assertNotNull(MoemIaService.montarSystemInstruction(ctx))
    }

    @Test
    fun extraiCondicoesQ1EIncluiDadosCompletosNaInstrucao() {
        val respostasQ1 = List(10) { idx -> if (idx == 5 || idx == 6) "Sim" else "Não" }
        val condicoes = ChatRepository.extrairCondicoesSaudeSim(respostasQ1)
        assertEquals(2, condicoes.size)
        assertTrue(condicoes[0].contains("Pressão arterial"))
        assertTrue(condicoes[1].contains("Diabetes"))

        val ctx = ContextoAluno(
            nome = "Ana Paula",
            peso = 64.5,
            q1Respostas = respostasQ1,
            condicoesSaudeSim = condicoes,
            alertaSaudeQ1 = true,
            frequenciaSemanal = 4,
            possuiLesao = true,
            detalhesLesao = "tendinite no ombro direito",
            possuiDor = true,
            detalhesDor = "lombar ao agachar",
            fezCirurgia = true,
            detalhesCirurgia = "menisco em 2024",
            fuma = false,
            ingereAlcool = false,
            historicoMedidas = listOf(MedidaCorporal("2026-11-01", 66.0, 24.0, 26.5)),
            execucoesRecentes = listOf(TreinosRepository.Execucao("2026-11-30", "A", listOf("Supino")))
        )

        val prompt = MoemIaService.montarSystemInstruction(ctx)
        assertTrue(prompt.contains("Pressão arterial"))
        assertTrue(prompt.contains("Diabetes"))
        assertTrue(prompt.contains("tendinite no ombro direito"))
        assertTrue(prompt.contains("lombar ao agachar"))
        assertTrue(prompt.contains("menisco em 2024"))
        assertTrue(prompt.contains("01/11/2026"))
        assertTrue(prompt.contains("30/11/2026"))

        val respSaude = MoemIaService.responderLocal("Quais doenças eu coloquei no questionário?", ctx)
        assertTrue(respSaude.contains("Diabetes"))
        assertTrue(respSaude.contains("tendinite no ombro direito"))
    }
}
