package com.example.myapplication.progresso

import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressoCalculoTest {

    @Test
    fun validaMedidasCorretamente() {
        assertNull(ProgressoRepository.validarMedida(78.5, 36.5, 14.2))
        assertNull(ProgressoRepository.validarMedida(65.0, null, null))
        assertNotNull(ProgressoRepository.validarMedida(null, null, null))
        assertNotNull(ProgressoRepository.validarMedida(10.0, null, null))
        assertNotNull(ProgressoRepository.validarMedida(70.0, 2.0, null))
        assertNotNull(ProgressoRepository.validarMedida(70.0, null, 85.0))
    }

    @Test
    fun calculaResumoComVariacaoDePesoMassaGorduraETreinos() {
        val hoje = "2026-12-01"
        val medidas = listOf(
            MedidaCorporal("2026-11-10", peso = 80.0, massaMuscular = 35.0, percentualGordura = 16.0),
            MedidaCorporal("2026-11-20", peso = 79.0, massaMuscular = 35.8, percentualGordura = 15.2),
            MedidaCorporal("2026-12-01", peso = 78.5, massaMuscular = 36.5, percentualGordura = 14.5)
        )
        val treinos = mapOf(
            "A" to listOf(
                Exercicio("Supino máquina", "supino_maquina", series = 4, repeticoes = 12, descansoSegundos = 60, focoMuscular = "Peito")
            )
        )
        val execucoes = listOf(
            // Período anterior (outubro/início de novembro)
            TreinosRepository.Execucao("2026-10-20", "A", listOf("Supino máquina")),
            // Período atual (últimos 30 dias: 2026-11-02..2026-12-01)
            TreinosRepository.Execucao("2026-11-25", "A", listOf("Supino máquina")),
            TreinosRepository.Execucao("2026-11-28", "A", listOf("Supino máquina")),
            TreinosRepository.Execucao("2026-12-01", "A", listOf("Supino máquina"))
        )

        val resumo = ProgressoRepository.calcularResumo(
            periodo = PeriodoProgresso.UM_MES,
            hoje = hoje,
            medidas = medidas,
            execucoes = execucoes,
            treinos = treinos
        )

        assertEquals("3", resumo.treinos)
        assertEquals("+ 2 em relação ao período anterior", resumo.varTreinos)
        assertEquals(SentidoVariacao.SUBIU, resumo.sentidoTreinos)
        assertEquals("78,5 kg", resumo.peso)
        assertEquals("- 1,5 kg em relação ao início", resumo.varPeso)
        assertEquals(SentidoVariacao.DESCEU, resumo.sentidoPeso)
        assertEquals("36,5 kg", resumo.massa)
        assertEquals("+ 1,5 kg", resumo.varMassa)
        assertEquals(SentidoVariacao.SUBIU, resumo.sentidoMassa)
        assertEquals("14,5%", resumo.gordura)
        assertEquals("- 1,5%", resumo.varGordura)
        assertEquals(SentidoVariacao.DESCEU, resumo.sentidoGordura)
        assertEquals(3, resumo.pontosGrafico.size)
        assertEquals(listOf(80f, 79f, 78.5f), resumo.pesosGrafico)
        assertEquals(listOf("10/11", "20/11", "01/12"), resumo.datasGrafico)
    }

    @Test
    fun validaDatasENaoAceitaDataFutura() {
        assertNull(ProgressoRepository.validarData("2026-12-01", "2026-12-01"))
        assertNull(ProgressoRepository.validarData("2026-11-15", "2026-12-01"))
        assertNotNull(ProgressoRepository.validarData("2026-12-02", "2026-12-01"))
        assertNotNull(ProgressoRepository.validarData("data-invalida", "2026-12-01"))
        assertEquals("01/12/2026", ProgressoRepository.formatarDataBr("2026-12-01"))
    }

    @Test
    fun geraTextoResumoParaSecaoMeusResultadosNoPerfil() {
        val completo = PerfilMedidas("Laura", "87654321", 20, 78.5, 167, 36.5, 14.5)
        assertEquals(
            "Peso: 78,5 kg · Massa: 36,5 kg · Gordura: 14,5%",
            ProgressoRepository.textoResumoPerfil(completo)
        )
        val vazio = PerfilMedidas("Laura", "87654321", 20, null, 167, null, null)
        assertNull(ProgressoRepository.textoResumoPerfil(vazio))
    }

    @Test
    fun preservaPontoInicialENovaMedidaNoMesmoDiaNoGrafico() {
        val medidas = listOf(
            MedidaCorporal("2026-12-01", peso = 60.0, massaMuscular = 50.0, percentualGordura = 10.0, id = "2026-12-01_1000", inicial = false, criadoEmMs = 1000L),
            MedidaCorporal("2026-12-01", peso = 55.0, id = "inicial", inicial = true, criadoEmMs = 0L)
        )
        val resumo = ProgressoRepository.calcularResumo(
            periodo = PeriodoProgresso.UM_MES,
            hoje = "2026-12-01",
            medidas = medidas,
            execucoes = emptyList(),
            treinos = emptyMap()
        )

        assertEquals(2, resumo.pontosGrafico.size)
        assertEquals(listOf(55f, 60f), resumo.pesosGrafico)
        assertEquals(listOf("Início", "01/12"), resumo.datasGrafico)
        assertEquals("60 kg", resumo.peso)
        assertEquals("+ 5 kg em relação ao início", resumo.varPeso)
        assertEquals(SentidoVariacao.SUBIU, resumo.sentidoPeso)
    }

    @Test
    fun usaPesoDoPerfilQuandoAindaNaoHaHistoricoDeMedidas() {
        val resumo = ProgressoRepository.calcularResumo(
            periodo = PeriodoProgresso.SETE_DIAS,
            hoje = "2026-12-01",
            medidas = emptyList(),
            execucoes = emptyList(),
            treinos = emptyMap(),
            pesoPerfil = 72.0
        )

        assertEquals("0", resumo.treinos)
        assertEquals("72 kg", resumo.peso)
        assertEquals("--", resumo.massa)
        assertEquals("--", resumo.gordura)
        assertEquals(listOf(72f), resumo.pesosGrafico)
        assertEquals(listOf("01/12"), resumo.datasGrafico)
    }

    @Test
    fun listaExerciciosAnterioresSemDuplicatasEOrdenadosPorData() {
        val supino = Exercicio("Supino máquina", "supino_maquina", 4, 12, 60, "Peito")
        val rosca = Exercicio("Rosca bíceps", "rosca_biceps", 3, 12, 45, "Bíceps")
        val treinos = mapOf("A" to listOf(supino, rosca))
        val execucoes = listOf(
            TreinosRepository.Execucao("2026-11-28", "A", listOf("Rosca bíceps", "Supino máquina")),
            TreinosRepository.Execucao("2026-12-01", "A", listOf("Supino máquina"))
        )

        val recentes = ProgressoRepository.exerciciosAnteriores(execucoes, treinos, limite = 5)
        assertEquals(listOf("Supino máquina", "Rosca bíceps"), recentes.map { it.nome })
    }
}
