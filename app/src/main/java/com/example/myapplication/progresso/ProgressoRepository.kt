package com.example.myapplication.progresso

import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Registro de medidas corporais em uma data (RF11): `users/{uid}/medidas/{yyyy-MM-dd}`. */
data class MedidaCorporal(
    val data: String,
    val peso: Double,
    val massaMuscular: Double? = null,
    val percentualGordura: Double? = null
)

/** Dados de medidas e identificação salvos no documento `users/{uid}` (compartilhados com Perfil e Progresso). */
data class PerfilMedidas(
    val nome: String,
    val matricula: String,
    val idade: Int?,
    val peso: Double?,
    val alturaCm: Int?,
    val massaMuscular: Double?,
    val percentualGordura: Double?
)

enum class PeriodoProgresso(val rotulo: String, val dias: Int) {
    SETE_DIAS("7 dias", 7),
    UM_MES("1 mês", 30),
    TRES_MESES("3 meses", 90),
    SEIS_MESES("6 meses", 180)
}

/** Dados prontos para exibição na tela de Progresso (RF11). */
data class ResumoProgresso(
    val treinos: String,
    val varTreinos: String,
    val peso: String,
    val varPeso: String,
    val kcal: String,
    val varKcal: String,
    val massa: String,
    val varMassa: String,
    val gordura: String,
    val varGordura: String,
    val pesosGrafico: List<Float>,
    val datasGrafico: List<String>,
    val ultimaMedida: MedidaCorporal?
)

/**
 * Repositório e cálculos do módulo Progresso (RF11):
 * - Histórico em `users/{uid}/medidas/{yyyy-MM-dd}` (peso, massaMuscular, percentualGordura).
 * - Sincroniza os valores atuais no documento `users/{uid}` para manter o Perfil atualizado.
 */
object ProgressoRepository {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val uidAtual: String? get() = FirebaseAuth.getInstance().currentUser?.uid
    private val formatoIso: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun usuarioLogado(): Boolean = uidAtual != null

    fun hoje(): String = LocalDate.now().format(formatoIso)

    fun deslocarData(dataIso: String, dias: Int): String =
        LocalDate.parse(dataIso, formatoIso).plusDays(dias.toLong()).format(formatoIso)

    fun carregarPerfilMedidas(
        onSucesso: (PerfilMedidas?) -> Unit,
        onErro: (String) -> Unit = {}
    ) {
        val uid = uidAtual ?: return onSucesso(null)
        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                onSucesso(
                    PerfilMedidas(
                        nome = doc.getString("nome").orEmpty(),
                        matricula = doc.getString("matricula").orEmpty(),
                        idade = (doc.get("idade") as? Number)?.toInt(),
                        peso = (doc.get("peso") as? Number)?.toDouble(),
                        alturaCm = (doc.get("altura") as? Number)?.toInt(),
                        massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                        percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble()
                    )
                )
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun carregarHistoricoMedidas(
        onSucesso: (List<MedidaCorporal>) -> Unit,
        onErro: (String) -> Unit
    ) {
        val uid = uidAtual ?: return onSucesso(emptyList())
        db.collection("users").document(uid).collection("medidas").get()
            .addOnSuccessListener { snap ->
                val lista = snap.documents.mapNotNull { doc ->
                    val data = doc.getString("data") ?: doc.id
                    val peso = (doc.get("peso") as? Number)?.toDouble() ?: return@mapNotNull null
                    MedidaCorporal(
                        data = data,
                        peso = peso,
                        massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                        percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble()
                    )
                }.sortedBy { it.data }
                onSucesso(lista)
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun validarMedida(peso: Double?, massaMuscular: Double?, percentualGordura: Double?): String? = when {
        peso == null || peso < 20.0 || peso > 300.0 -> "Informe um peso válido (entre 20 e 300 kg)."
        massaMuscular != null && (massaMuscular < 5.0 || massaMuscular > 150.0) ->
            "Massa muscular inválida (entre 5 e 150 kg)."
        percentualGordura != null && (percentualGordura < 1.0 || percentualGordura > 70.0) ->
            "Percentual de gordura inválido (entre 1% e 70%)."
        else -> null
    }

    /**
     * Grava o registro diário em `users/{uid}/medidas/{data}` e atualiza `peso`, `massaMuscular`
     * e `percentualGordura` no documento do perfil (`users/{uid}`) atomicamente.
     */
    fun registrarMedida(
        peso: Double,
        massaMuscular: Double?,
        percentualGordura: Double?,
        data: String = hoje(),
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        validarMedida(peso, massaMuscular, percentualGordura)?.let {
            onErro(it)
            return
        }
        val uid = uidAtual ?: return onErro("Faça login para registrar suas medidas.")
        val userRef = db.collection("users").document(uid)
        val medidaRef = userRef.collection("medidas").document(data)

        val dadosMedida = mutableMapOf<String, Any>(
            "data" to data,
            "peso" to peso,
            "atualizadoEm" to FieldValue.serverTimestamp()
        )
        val dadosPerfil = mutableMapOf<String, Any>(
            "peso" to peso,
            "medidasAtualizadasEm" to FieldValue.serverTimestamp()
        )
        if (massaMuscular != null) {
            dadosMedida["massaMuscular"] = massaMuscular
            dadosPerfil["massaMuscular"] = massaMuscular
        }
        if (percentualGordura != null) {
            dadosMedida["percentualGordura"] = percentualGordura
            dadosPerfil["percentualGordura"] = percentualGordura
        }

        db.batch()
            .set(medidaRef, dadosMedida, SetOptions.merge())
            .set(userRef, dadosPerfil, SetOptions.merge())
            .commit()
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Calcula os indicadores e o gráfico do período a partir dos dados reais do Firestore. */
    fun calcularResumo(
        periodo: PeriodoProgresso,
        hoje: String,
        medidas: List<MedidaCorporal>,
        execucoes: List<TreinosRepository.Execucao>,
        treinos: Map<String, List<Exercicio>>,
        pesoPerfil: Double? = null,
        massaPerfil: Double? = null,
        gorduraPerfil: Double? = null
    ): ResumoProgresso {
        val inicioPeriodo = deslocarData(hoje, -(periodo.dias - 1))
        val inicioAnterior = deslocarData(hoje, -(periodo.dias * 2 - 1))

        val execucoesPeriodo = execucoes.filter { it.data in inicioPeriodo..hoje }
        val execucoesAnterior = execucoes.filter { it.data >= inicioAnterior && it.data < inicioPeriodo }

        val qtdTreinos = execucoesPeriodo.map { it.data }.toSet().size
        val qtdTreinosAnterior = execucoesAnterior.map { it.data }.toSet().size
        val diffTreinos = qtdTreinos - qtdTreinosAnterior
        val varTreinos = when {
            qtdTreinos == 0 && qtdTreinosAnterior == 0 -> "Sem treinos no período"
            diffTreinos > 0 -> "+ $diffTreinos em relação ao período anterior"
            diffTreinos < 0 -> "- ${abs(diffTreinos)} em relação ao período anterior"
            else -> "Igual ao período anterior"
        }

        val kcalAtual = calcularCalorias(execucoesPeriodo, treinos)
        val kcalAnterior = calcularCalorias(execucoesAnterior, treinos)
        val diffKcal = kcalAtual - kcalAnterior
        val varKcal = when {
            kcalAtual == 0 && kcalAnterior == 0 -> "Baseado nos treinos concluídos"
            diffKcal > 0 -> "+ ${formatarInteiro(diffKcal)} kcal vs. período anterior"
            diffKcal < 0 -> "- ${formatarInteiro(abs(diffKcal))} kcal vs. período anterior"
            else -> "Igual ao período anterior"
        }

        val medidasOrdenadas = medidas.sortedBy { it.data }
        val medidasNoPeriodo = medidasOrdenadas.filter { it.data in inicioPeriodo..hoje }
        val ultimaGeral = medidasOrdenadas.lastOrNull()
        val pesoAtual = medidasNoPeriodo.lastOrNull()?.peso ?: ultimaGeral?.peso ?: pesoPerfil
        val primeiroPesoPeriodo = medidasNoPeriodo.firstOrNull()?.peso

        val textoPeso = pesoAtual?.let { "${formatarDecimal(it)} kg" } ?: "--"
        val varPeso = when {
            pesoAtual == null -> "Registre seu peso"
            medidasNoPeriodo.size >= 2 && primeiroPesoPeriodo != null ->
                formatarDelta(pesoAtual - primeiroPesoPeriodo, "kg", "em relação ao início")
            medidasNoPeriodo.size == 1 -> "1º registro no período"
            else -> "Último peso registrado"
        }

        val massasNoPeriodo = medidasNoPeriodo.mapNotNull { it.massaMuscular }
        val massaAtual = massasNoPeriodo.lastOrNull()
            ?: medidasOrdenadas.lastOrNull { it.massaMuscular != null }?.massaMuscular
            ?: massaPerfil
        val textoMassa = massaAtual?.let { "${formatarDecimal(it)} kg" } ?: "--"
        val varMassa = when {
            massaAtual == null -> "Sem registro"
            massasNoPeriodo.size >= 2 -> formatarDelta(massaAtual - massasNoPeriodo.first(), "kg")
            massasNoPeriodo.size == 1 -> "1º registro no período"
            else -> "Último registro"
        }

        val gordurasNoPeriodo = medidasNoPeriodo.mapNotNull { it.percentualGordura }
        val gorduraAtual = gordurasNoPeriodo.lastOrNull()
            ?: medidasOrdenadas.lastOrNull { it.percentualGordura != null }?.percentualGordura
            ?: gorduraPerfil
        val textoGordura = gorduraAtual?.let { "${formatarDecimal(it)}%" } ?: "--"
        val varGordura = when {
            gorduraAtual == null -> "Sem registro"
            gordurasNoPeriodo.size >= 2 -> formatarDelta(gorduraAtual - gordurasNoPeriodo.first(), "%")
            gordurasNoPeriodo.size == 1 -> "1º registro no período"
            else -> "Último registro"
        }

        val pontosGrafico = when {
            medidasNoPeriodo.isNotEmpty() -> medidasNoPeriodo
            ultimaGeral != null -> listOf(ultimaGeral)
            pesoPerfil != null -> listOf(MedidaCorporal(hoje, pesoPerfil))
            else -> emptyList()
        }

        val pesosGrafico = pontosGrafico.map { it.peso.toFloat() }
        val datasGrafico = selecionarRotulosDatas(pontosGrafico.map { formatarDataCurta(it.data) })

        return ResumoProgresso(
            treinos = qtdTreinos.toString(),
            varTreinos = varTreinos,
            peso = textoPeso,
            varPeso = varPeso,
            kcal = "${formatarInteiro(kcalAtual)} kcal",
            varKcal = varKcal,
            massa = textoMassa,
            varMassa = varMassa,
            gordura = textoGordura,
            varGordura = varGordura,
            pesosGrafico = pesosGrafico,
            datasGrafico = datasGrafico,
            ultimaMedida = ultimaGeral ?: pesoPerfil?.let { MedidaCorporal(hoje, it, massaPerfil, gorduraPerfil) }
        )
    }

    /** Exercícios mais recentes concluídos pelo aluno (até [limite], sem repetir). */
    fun exerciciosAnteriores(
        execucoes: List<TreinosRepository.Execucao>,
        treinos: Map<String, List<Exercicio>>,
        limite: Int = 5
    ): List<Exercicio> =
        execucoes.sortedByDescending { it.data }
            .flatMap { exec ->
                exec.concluidos.map { nome ->
                    treinos[exec.letra]?.firstOrNull { it.nome == nome }
                        ?: Exercicio(nome = nome, imagem = "", series = 3, repeticoes = 12, descansoSegundos = 60, focoMuscular = "")
                }
            }
            .distinctBy { it.nome }
            .take(limite)

    private fun calcularCalorias(
        execucoes: List<TreinosRepository.Execucao>,
        treinos: Map<String, List<Exercicio>>
    ): Int = execucoes.sumOf { exec ->
        exec.concluidos.sumOf { nome ->
            val minutos = treinos[exec.letra]?.firstOrNull { it.nome == nome }
                ?.let { TreinosRepository.minutosEstimados(it) } ?: 5
            minutos * 6
        }
    }

    private fun formatarDelta(delta: Double, unidade: String, sufixo: String = ""): String {
        val arredondado = (delta * 10.0).roundToInt() / 10.0
        val extra = if (sufixo.isNotBlank()) " $sufixo" else ""
        val sep = if (unidade == "%") "" else " "
        return when {
            arredondado > 0.0 -> "+ ${formatarDecimal(arredondado)}$sep$unidade$extra"
            arredondado < 0.0 -> "- ${formatarDecimal(abs(arredondado))}$sep$unidade$extra"
            else -> "Sem variação$extra"
        }
    }

    private val LOCALE_BR: Locale = Locale.forLanguageTag("pt-BR")

    fun formatarDecimal(valor: Double): String {
        val arredondado = (valor * 10.0).roundToInt() / 10.0
        return if (arredondado % 1.0 == 0.0) {
            arredondado.toInt().toString()
        } else {
            String.format(LOCALE_BR, "%.1f", arredondado)
        }
    }

    fun formatarInteiro(valor: Int): String = String.format(LOCALE_BR, "%,d", valor)

    fun formatarDataCurta(dataIso: String): String =
        if (dataIso.length >= 10) "${dataIso.substring(8, 10)}/${dataIso.substring(5, 7)}" else dataIso

    private fun selecionarRotulosDatas(datas: List<String>): List<String> {
        if (datas.size <= 4) return datas
        val indices = listOf(0, datas.size / 3, (datas.size * 2) / 3, datas.lastIndex).distinct()
        return indices.map { datas[it] }
    }

    private fun mensagem(erro: Exception): String = when {
        erro is FirebaseNetworkException -> "Sem conexão com a internet. Tente novamente."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Sem permissão para salvar suas medidas."
        erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Sem conexão com a internet. Tente novamente."
        else -> "Não foi possível salvar. Tente novamente."
    }
}
