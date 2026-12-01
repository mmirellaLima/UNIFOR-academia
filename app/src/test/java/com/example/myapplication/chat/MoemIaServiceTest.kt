package com.example.myapplication.chat

import com.example.myapplication.Mensagem
import com.example.myapplication.treinos.Exercicio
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
}
