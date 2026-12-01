package com.example.myapplication.aulas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AulaTest {

    private fun aula(horario: String, vagas: Int = 10, inscritos: List<String> = emptyList()) = Aula(
        id = "1",
        nome = "Boxe",
        professor = "Prof",
        sala = "Sala 1",
        data = "2026-12-01",
        horario = horario,
        vagas = vagas,
        inscritos = inscritos,
        status = Aula.STATUS_AGENDADA
    )

    @Test
    fun parseiaHorarioComHorasInteiras() {
        val a = aula("13h - 14h")
        assertEquals(780, a.minutosInicio)
        assertEquals(13, a.horaInicio)
        assertEquals(60, a.minutos)
        assertEquals("1 hora", a.duracaoTexto)
    }

    @Test
    fun parseiaHorarioComDoisPontosEMinutos() {
        val a = aula("13:30 - 14:30")
        assertEquals(810, a.minutosInicio)
        assertEquals(13, a.horaInicio)
        assertEquals(60, a.minutos)
        assertEquals("1 hora", a.duracaoTexto)
    }

    @Test
    fun parseiaHorarioComHMinutosEDuracaoFracionada() {
        val a = aula("09h30 - 11h00")
        assertEquals(570, a.minutosInicio)
        assertEquals(9, a.horaInicio)
        assertEquals(90, a.minutos)
        assertEquals("1h 30min", a.duracaoTexto)
    }

    @Test
    fun parseiaDuracaoMenorQueUmaHoraEMultipla() {
        assertEquals(45, aula("08:00 - 08:45").minutos)
        assertEquals("45 min", aula("08:00 - 08:45").duracaoTexto)
        assertEquals(120, aula("18h - 20h").minutos)
        assertEquals("2 horas", aula("18h - 20h").duracaoTexto)
    }

    @Test
    fun fallbackQuandoHorarioInvalidoOuIncompleto() {
        val semHorario = aula("")
        assertNull(semHorario.minutosInicio)
        assertEquals(0, semHorario.horaInicio)
        assertEquals(60, semHorario.minutos)

        val invertido = aula("15:00 - 14:00")
        assertEquals(60, invertido.minutos)
    }

    @Test
    fun calculaVagasRestantesELotada() {
        val comVaga = aula("10h - 11h", vagas = 2, inscritos = listOf("u1"))
        assertEquals(1, comVaga.vagasRestantes)
        assertFalse(comVaga.lotada)
        assertTrue(comVaga.inscrito("u1"))
        assertFalse(comVaga.inscrito("u2"))

        val cheia = aula("10h - 11h", vagas = 2, inscritos = listOf("u1", "u2"))
        assertEquals(0, cheia.vagasRestantes)
        assertTrue(cheia.lotada)
    }
}
