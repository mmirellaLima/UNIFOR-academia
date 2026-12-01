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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Registro de medidas corporais (RF11): `users/{uid}/medidas/{id}`. */
data class MedidaCorporal(
    val data: String,
    val peso: Double,
    val massaMuscular: Double? = null,
    val percentualGordura: Double? = null,
    val id: String = data,
    val inicial: Boolean = false,
    val criadoEmMs: Long = 0L
)

/** Dados de medidas e identificação salvos no documento `users/{uid}` (compartilhados com Perfil e Progresso). */
data class PerfilMedidas(
    val nome: String,
    val matricula: String,
    val idade: Int?,
    val peso: Double?,
    val alturaCm: Int?,
    val massaMuscular: Double?,
    val percentualGordura: Double?,
    val pesoInicial: Double? = null,
    val dataCadastro: String? = null
) {
    /** Primeiro peso informado pelo aluno no cadastro/perfil. */
    val pesoDoCadastro: Double? get() = pesoInicial ?: peso
}

enum class PeriodoProgresso(val rotulo: String, val dias: Int) {
    SETE_DIAS("7 dias", 7),
    UM_MES("1 mês", 30),
    TRES_MESES("3 meses", 90),
    SEIS_MESES("6 meses", 180)
}

/** Sentido visual da variação para RF11.4 e RF11.6 (`↑`, `↓` ou neutro). */
enum class SentidoVariacao {
    SUBIU,
    DESCEU,
    ESTAVEL
}

/** Dados prontos para exibição na tela de Progresso (RF11). */
data class ResumoProgresso(
    val treinos: String,
    val varTreinos: String,
    val sentidoTreinos: SentidoVariacao,
    val peso: String,
    val varPeso: String,
    val sentidoPeso: SentidoVariacao,
    val kcal: String,
    val varKcal: String,
    val sentidoKcal: SentidoVariacao,
    val massa: String,
    val varMassa: String,
    val sentidoMassa: SentidoVariacao,
    val gordura: String,
    val varGordura: String,
    val sentidoGordura: SentidoVariacao,
    val pontosGrafico: List<MedidaCorporal>,
    val pesosGrafico: List<Float>,
    val datasGrafico: List<String>,
    val ultimaMedida: MedidaCorporal?
)

/**
 * Repositório e cálculos do módulo Progresso (RF11):
 * - Histórico em `users/{uid}/medidas/{yyyy-MM-dd}` (peso, massaMuscular, percentualGordura).
 * - Sincroniza os valores mais recentes no documento `users/{uid}` para manter o Perfil atualizado.
 */
object ProgressoRepository {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val uidAtual: String? get() = FirebaseAuth.getInstance().currentUser?.uid
    private val formatoIso: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val LOCALE_BR: Locale = Locale.forLanguageTag("pt-BR")

    fun usuarioLogado(): Boolean = uidAtual != null

    fun hoje(): String = LocalDate.now().format(formatoIso)

    fun deslocarData(dataIso: String, dias: Int): String =
        LocalDate.parse(dataIso, formatoIso).plusDays(dias.toLong()).format(formatoIso)

    fun validarData(dataIso: String, dataReferencia: String = hoje()): String? {
        val data = runCatching { LocalDate.parse(dataIso, formatoIso) }.getOrNull()
            ?: return "Data inválida."
        val limite = LocalDate.parse(dataReferencia, formatoIso)
        return if (data.isAfter(limite)) "A data não pode ser futura." else null
    }

    fun carregarPerfilMedidas(
        onSucesso: (PerfilMedidas?) -> Unit,
        onErro: (String) -> Unit = {}
    ) {
        val uid = uidAtual ?: return onSucesso(null)
        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                val dataCadastro = doc.getTimestamp("criadoEm")?.toDate()?.toInstant()
                    ?.atZone(ZoneId.systemDefault())?.toLocalDate()?.format(formatoIso)
                onSucesso(
                    PerfilMedidas(
                        nome = doc.getString("nome").orEmpty(),
                        matricula = doc.getString("matricula").orEmpty(),
                        idade = (doc.get("idade") as? Number)?.toInt(),
                        peso = (doc.get("peso") as? Number)?.toDouble(),
                        alturaCm = (doc.get("altura") as? Number)?.toInt(),
                        massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                        percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble(),
                        pesoInicial = (doc.get("pesoInicial") as? Number)?.toDouble(),
                        dataCadastro = dataCadastro
                    )
                )
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /**
     * Garante que o peso inicial informado no cadastro exista como primeiro registro (`inicial`)
     * em `users/{uid}/medidas/inicial` sem nunca ser sobrescrito por novos lançamentos no mesmo dia.
     */
    fun garantirMedidaInicial(
        pesoInicial: Double,
        dataCadastro: String? = null,
        onCriada: (MedidaCorporal) -> Unit = {}
    ) {
        if (validarMedida(pesoInicial, null, null) != null) return
        val uid = uidAtual ?: return
        val data = dataCadastro?.takeIf { validarData(it) == null } ?: hoje()
        val userRef = db.collection("users").document(uid)
        val inicialRef = userRef.collection("medidas").document("inicial")
        inicialRef.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    val medida = MedidaCorporal(
                        data = data,
                        peso = pesoInicial,
                        id = "inicial",
                        inicial = true,
                        criadoEmMs = 0L
                    )
                    db.batch()
                        .set(
                            inicialRef,
                            mapOf(
                                "data" to data,
                                "peso" to pesoInicial,
                                "inicial" to true,
                                "criadoEmMs" to 0L,
                                "atualizadoEm" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                        .set(
                            userRef,
                            mapOf("pesoInicial" to pesoInicial),
                            SetOptions.merge()
                        )
                        .commit()
                        .addOnSuccessListener { onCriada(medida) }
                }
            }
    }

    fun carregarHistoricoMedidas(
        onSucesso: (List<MedidaCorporal>) -> Unit,
        onErro: (String) -> Unit
    ) {
        val uid = uidAtual ?: return onSucesso(emptyList())
        db.collection("users").document(uid).collection("medidas").get()
            .addOnSuccessListener { snap ->
                val lista = ordenarMedidas(
                    snap.documents.mapNotNull { doc ->
                        val data = doc.getString("data") ?: doc.id.take(10)
                        val peso = (doc.get("peso") as? Number)?.toDouble() ?: return@mapNotNull null
                        MedidaCorporal(
                            data = data,
                            peso = peso,
                            massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                            percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble(),
                            id = doc.id,
                            inicial = doc.getBoolean("inicial") == true || doc.id == "inicial",
                            criadoEmMs = (doc.get("criadoEmMs") as? Number)?.toLong() ?: 0L
                        )
                    }
                )
                onSucesso(lista)
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    internal fun ordenarMedidas(lista: List<MedidaCorporal>): List<MedidaCorporal> =
        lista.sortedWith(compareBy({ it.data }, { if (it.inicial) 0 else 1 }, { it.criadoEmMs }, { it.id }))

    fun validarMedida(peso: Double?, massaMuscular: Double?, percentualGordura: Double?): String? = when {
        peso == null || peso < 20.0 || peso > 300.0 -> "Informe um peso válido (entre 20 e 300 kg)."
        massaMuscular != null && (massaMuscular < 5.0 || massaMuscular > 150.0) ->
            "Massa muscular inválida (entre 5 e 150 kg)."
        percentualGordura != null && (percentualGordura < 1.0 || percentualGordura > 70.0) ->
            "Percentual de gordura inválido (entre 1% e 70%)."
        else -> null
    }

    /**
     * Grava um registro em `users/{uid}/medidas/{docId}` (novo ID único para novos registros,
     * preservando o registro `inicial` e registros anteriores do mesmo dia) e sincroniza
     * `users/{uid}` com o registro mais recente.
     */
    fun registrarMedida(
        peso: Double,
        massaMuscular: Double?,
        percentualGordura: Double?,
        data: String = hoje(),
        documentoId: String? = null,
        onSucesso: (Double) -> Unit,
        onErro: (String) -> Unit
    ) {
        validarData(data)?.let { onErro(it); return }
        validarMedida(peso, massaMuscular, percentualGordura)?.let { onErro(it); return }
        val uid = uidAtual ?: return onErro("Faça login para registrar suas medidas.")
        val userRef = db.collection("users").document(uid)
        val agoraMs = System.currentTimeMillis()
        val docId = documentoId?.takeIf { it.isNotBlank() } ?: "${data}_$agoraMs"
        val medidaRef = userRef.collection("medidas").document(docId)

        val dadosMedida = mutableMapOf<String, Any>(
            "data" to data,
            "peso" to peso,
            "atualizadoEm" to FieldValue.serverTimestamp(),
            "massaMuscular" to (massaMuscular ?: FieldValue.delete()),
            "percentualGordura" to (percentualGordura ?: FieldValue.delete())
        )
        if (documentoId == null) {
            dadosMedida["criadoEmMs"] = agoraMs
            dadosMedida["inicial"] = false
        }

        medidaRef.set(dadosMedida, SetOptions.merge())
            .addOnSuccessListener {
                sincronizarPerfilComMaisRecente(uid, fallbackPeso = peso, onConcluido = onSucesso)
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Remove um registro de medida do histórico pelo [documentoId] e re-sincroniza o Perfil. */
    fun excluirMedida(
        documentoId: String,
        onSucesso: (Double?) -> Unit,
        onErro: (String) -> Unit
    ) {
        val uid = uidAtual ?: return onErro("Faça login para gerenciar suas medidas.")
        db.collection("users").document(uid).collection("medidas").document(documentoId).delete()
            .addOnSuccessListener {
                sincronizarPerfilComMaisRecente(uid, fallbackPeso = null, onConcluido = { pesoAtual ->
                    onSucesso(pesoAtual.takeIf { it > 0.0 })
                })
            }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    private fun sincronizarPerfilComMaisRecente(
        uid: String,
        fallbackPeso: Double?,
        onConcluido: (Double) -> Unit
    ) {
        val userRef = db.collection("users").document(uid)
        userRef.collection("medidas").get()
            .addOnSuccessListener { snap ->
                val medidas = ordenarMedidas(
                    snap.documents.mapNotNull { doc ->
                        val d = doc.getString("data") ?: doc.id.take(10)
                        val p = (doc.get("peso") as? Number)?.toDouble() ?: return@mapNotNull null
                        MedidaCorporal(
                            data = d,
                            peso = p,
                            massaMuscular = (doc.get("massaMuscular") as? Number)?.toDouble(),
                            percentualGordura = (doc.get("percentualGordura") as? Number)?.toDouble(),
                            id = doc.id,
                            inicial = doc.getBoolean("inicial") == true || doc.id == "inicial",
                            criadoEmMs = (doc.get("criadoEmMs") as? Number)?.toLong() ?: 0L
                        )
                    }
                )

                val maisRecente = medidas.lastOrNull()
                if (maisRecente == null) {
                    userRef.set(
                        mapOf(
                            "massaMuscular" to FieldValue.delete(),
                            "percentualGordura" to FieldValue.delete(),
                            "medidasAtualizadasEm" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).addOnCompleteListener { onConcluido(fallbackPeso ?: 0.0) }
                    return@addOnSuccessListener
                }

                val massaMaisRecente = medidas.lastOrNull { it.massaMuscular != null }?.massaMuscular
                val gorduraMaisRecente = medidas.lastOrNull { it.percentualGordura != null }?.percentualGordura
                val dadosPerfil = mutableMapOf<String, Any>(
                    "peso" to maisRecente.peso,
                    "massaMuscular" to (massaMaisRecente ?: FieldValue.delete()),
                    "percentualGordura" to (gorduraMaisRecente ?: FieldValue.delete()),
                    "medidasAtualizadasEm" to FieldValue.serverTimestamp()
                )
                userRef.set(dadosPerfil, SetOptions.merge())
                    .addOnCompleteListener { onConcluido(maisRecente.peso) }
            }
            .addOnFailureListener { onConcluido(fallbackPeso ?: 0.0) }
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
        val sentidoTreinos = sentido(diffTreinos.toDouble())
        val varTreinos = when {
            qtdTreinos == 0 && qtdTreinosAnterior == 0 -> "Sem treinos no período"
            diffTreinos > 0 -> "+ $diffTreinos em relação ao período anterior"
            diffTreinos < 0 -> "- ${abs(diffTreinos)} em relação ao período anterior"
            else -> "Igual ao período anterior"
        }

        val kcalAtual = calcularCalorias(execucoesPeriodo, treinos)
        val kcalAnterior = calcularCalorias(execucoesAnterior, treinos)
        val diffKcal = kcalAtual - kcalAnterior
        val sentidoKcal = sentido(diffKcal.toDouble())
        val varKcal = when {
            kcalAtual == 0 && kcalAnterior == 0 -> "Baseado nos treinos concluídos"
            diffKcal > 0 -> "+ ${formatarInteiro(diffKcal)} kcal vs. período anterior"
            diffKcal < 0 -> "- ${formatarInteiro(abs(diffKcal))} kcal vs. período anterior"
            else -> "Igual ao período anterior"
        }

        val medidasOrdenadas = ordenarMedidas(medidas)
        val medidasNoPeriodo = medidasOrdenadas.filter { it.data in inicioPeriodo..hoje }
        val ultimaGeral = medidasOrdenadas.lastOrNull()
        val pesoAtual = medidasNoPeriodo.lastOrNull()?.peso ?: ultimaGeral?.peso ?: pesoPerfil
        val primeiroPesoPeriodo = medidasNoPeriodo.firstOrNull()?.peso

        val textoPeso = pesoAtual?.let { "${formatarDecimal(it)} kg" } ?: "--"
        val deltaPeso = if (medidasNoPeriodo.size >= 2 && pesoAtual != null && primeiroPesoPeriodo != null) {
            pesoAtual - primeiroPesoPeriodo
        } else null
        val sentidoPeso = deltaPeso?.let(::sentido) ?: SentidoVariacao.ESTAVEL
        val varPeso = when {
            pesoAtual == null -> "Registre seu peso"
            deltaPeso != null -> formatarDelta(deltaPeso, "kg", "em relação ao início")
            medidasNoPeriodo.size == 1 -> "1º registro no período"
            else -> "Último peso registrado"
        }

        val massasNoPeriodo = medidasNoPeriodo.mapNotNull { it.massaMuscular }
        val massaAtual = massasNoPeriodo.lastOrNull()
            ?: medidasOrdenadas.lastOrNull { it.massaMuscular != null }?.massaMuscular
            ?: massaPerfil
        val textoMassa = massaAtual?.let { "${formatarDecimal(it)} kg" } ?: "--"
        val deltaMassa = if (massasNoPeriodo.size >= 2 && massaAtual != null) {
            massaAtual - massasNoPeriodo.first()
        } else null
        val sentidoMassa = deltaMassa?.let(::sentido) ?: SentidoVariacao.ESTAVEL
        val varMassa = when {
            massaAtual == null -> "Sem registro"
            deltaMassa != null -> formatarDelta(deltaMassa, "kg")
            massasNoPeriodo.size == 1 -> "1º registro no período"
            else -> "Último registro"
        }

        val gordurasNoPeriodo = medidasNoPeriodo.mapNotNull { it.percentualGordura }
        val gorduraAtual = gordurasNoPeriodo.lastOrNull()
            ?: medidasOrdenadas.lastOrNull { it.percentualGordura != null }?.percentualGordura
            ?: gorduraPerfil
        val textoGordura = gorduraAtual?.let { "${formatarDecimal(it)}%" } ?: "--"
        val deltaGordura = if (gordurasNoPeriodo.size >= 2 && gorduraAtual != null) {
            gorduraAtual - gordurasNoPeriodo.first()
        } else null
        val sentidoGordura = deltaGordura?.let(::sentido) ?: SentidoVariacao.ESTAVEL
        val varGordura = when {
            gorduraAtual == null -> "Sem registro"
            deltaGordura != null -> formatarDelta(deltaGordura, "%")
            gordurasNoPeriodo.size == 1 -> "1º registro no período"
            else -> "Último registro"
        }

        val pontosGrafico = when {
            medidasNoPeriodo.isNotEmpty() -> medidasNoPeriodo
            ultimaGeral != null -> listOf(ultimaGeral)
            pesoPerfil != null -> listOf(MedidaCorporal(hoje, pesoPerfil, massaPerfil, gorduraPerfil))
            else -> emptyList()
        }

        val pesosGrafico = pontosGrafico.map { it.peso.toFloat() }
        val datasGrafico = selecionarRotulosDatas(
            pontosGrafico.map { ponto ->
                if (ponto.inicial && pontosGrafico.count { it.data == ponto.data } > 1) "Início"
                else formatarDataCurta(ponto.data)
            }
        )

        return ResumoProgresso(
            treinos = qtdTreinos.toString(),
            varTreinos = varTreinos,
            sentidoTreinos = sentidoTreinos,
            peso = textoPeso,
            varPeso = varPeso,
            sentidoPeso = sentidoPeso,
            kcal = "${formatarInteiro(kcalAtual)} kcal",
            varKcal = varKcal,
            sentidoKcal = sentidoKcal,
            massa = textoMassa,
            varMassa = varMassa,
            sentidoMassa = sentidoMassa,
            gordura = textoGordura,
            varGordura = varGordura,
            sentidoGordura = sentidoGordura,
            pontosGrafico = pontosGrafico,
            pesosGrafico = pesosGrafico,
            datasGrafico = datasGrafico,
            ultimaMedida = ultimaGeral ?: pesoPerfil?.let { MedidaCorporal(hoje, it, massaPerfil, gorduraPerfil) }
        )
    }

    /** Resumo textual curto para a seção "Meus Resultados" do Perfil (RF06.6). */
    fun textoResumoPerfil(perfil: PerfilMedidas): String? {
        val partes = mutableListOf<String>()
        perfil.peso?.takeIf { it > 0.0 }?.let { partes.add("Peso: ${formatarDecimal(it)} kg") }
        perfil.massaMuscular?.takeIf { it > 0.0 }?.let { partes.add("Massa: ${formatarDecimal(it)} kg") }
        perfil.percentualGordura?.takeIf { it > 0.0 }?.let { partes.add("Gordura: ${formatarDecimal(it)}%") }
        return if (partes.isEmpty()) null else partes.joinToString(" · ")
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

    private fun sentido(delta: Double): SentidoVariacao {
        val arredondado = (delta * 10.0).roundToInt() / 10.0
        return when {
            arredondado > 0.0 -> SentidoVariacao.SUBIU
            arredondado < 0.0 -> SentidoVariacao.DESCEU
            else -> SentidoVariacao.ESTAVEL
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

    fun formatarDataBr(dataIso: String): String =
        if (dataIso.length >= 10) "${dataIso.substring(8, 10)}/${dataIso.substring(5, 7)}/${dataIso.substring(0, 4)}" else dataIso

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
