package com.example.myapplication.saude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Questionario1Test {

    @Test
    fun chavesDasDezPerguntasVaoDeP1AP10() {
        assertEquals("p1", Questionario1Repository.chavePergunta(0))
        assertEquals("p10", Questionario1Repository.chavePergunta(9))
    }

    @Test
    fun validaApenasSimENao() {
        assertTrue(Questionario1Repository.respostaValida("Sim"))
        assertTrue(Questionario1Repository.respostaValida("Não"))
        assertFalse(Questionario1Repository.respostaValida(""))
        assertFalse(Questionario1Repository.respostaValida("Talvez"))
    }

    @Test
    fun todasRespondidasExigeDezRespostasValidas() {
        val completas = List(10) { if (it % 2 == 0) "Não" else "Sim" }
        assertTrue(Questionario1Repository.todasRespondidas(completas))

        val incompletas = completas.toMutableList().apply { this[4] = "" }
        assertFalse(Questionario1Repository.todasRespondidas(incompletas))

        assertFalse(Questionario1Repository.todasRespondidas(completas.take(9)))
    }

    @Test
    fun montaELeMapaDeRespostasSemPerderPosicao() {
        val lista = List(10) { if (it == 2 || it == 9) "Sim" else "Não" }
        val mapa = Questionario1Repository.montarMapaRespostas(lista)

        assertEquals(10, mapa.size)
        assertEquals("Não", mapa["p1"])
        assertEquals("Sim", mapa["p3"])
        assertEquals("Sim", mapa["p10"])

        val restaurada = Questionario1Repository.lerRespostasDoMapa(mapa)
        assertEquals(lista, restaurada)
    }

    @Test
    fun lerMapaIncompletoOuComValorInvalidoRetornaVazioNaPosicao() {
        val mapa = mapOf("p1" to "Sim", "p2" to "invalido", "p10" to "Não")
        val lista = Questionario1Repository.lerRespostasDoMapa(mapa)

        assertEquals(10, lista.size)
        assertEquals("Sim", lista[0])
        assertEquals("", lista[1])
        assertEquals("", lista[5])
        assertEquals("Não", lista[9])
    }
}
