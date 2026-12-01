package com.example.myapplication.chat

import android.os.Handler
import android.os.Looper
import com.example.myapplication.BuildConfig
import com.example.myapplication.Mensagem
import com.example.myapplication.progresso.ProgressoRepository
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Motor de respostas da MoemIA Fit (RF13):
 * - Quando `GEMINI_API_KEY` está configurada em `local.properties`, consulta a Gemini
 *   Interactions API v1 (`POST /v1/interactions`) com o modelo `gemini-4-hydrogen`.
 * - Quando não há chave configurada ou a rede/API falha, responde com um fallback local
 *   inteligente baseado nos dados reais do aluno no Firestore (perfil, medidas, objetivos,
 *   treinos A–D e aulas).
 */
object MoemIaService {
    const val MODELO_PADRAO = "gemini-4-hydrogen"
    private const val ENDPOINT_INTERACTIONS = "https://generativelanguage.googleapis.com/v1/interactions"
    private const val LIMITE_HISTORICO = 16

    private val executor = Executors.newSingleThreadExecutor()

    fun mensagemBoasVindas(contexto: ContextoAluno): String {
        val primeiroNome = contexto.nome.trim().substringBefore(" ")
        val saudacao = if (primeiroNome.isNotBlank()) "Olá, $primeiroNome! " else "Olá! "
        return "${saudacao}Sou a MoemIA Fit, sua assistente virtual da Academia UNIFOR.\n" +
            "Posso te ajudar com seus treinos, execução de exercícios, alimentação, aulas coletivas e acompanhamento do seu progresso. Como posso ajudar hoje?"
    }

    fun montarSystemInstruction(contexto: ContextoAluno): String {
        val dados = mutableListOf<String>()
        if (contexto.nome.isNotBlank()) dados.add("Nome: ${contexto.nome}")
        contexto.idade?.let { dados.add("Idade: $it anos") }
        contexto.peso?.let { dados.add("Peso atual: ${ProgressoRepository.formatarDecimal(it)} kg") }
        contexto.alturaCm?.let {
            dados.add("Altura: ${it / 100},${(it % 100).toString().padStart(2, '0')} m")
        }
        contexto.massaMuscular?.let { dados.add("Massa muscular: ${ProgressoRepository.formatarDecimal(it)} kg") }
        contexto.percentualGordura?.let { dados.add("Percentual de gordura: ${ProgressoRepository.formatarDecimal(it)}%") }
        if (contexto.objetivos.isNotEmpty()) dados.add("Objetivos: ${contexto.objetivos.joinToString(", ")}")
        if (contexto.alertaSaudeQ1) {
            dados.add("Alerta de saúde: o aluno respondeu 'Sim' a pelo menos uma pergunta do questionário PAR-Q — sempre lembre de seguir orientação médica e dos instrutores.")
        }
        if (contexto.treinos.isNotEmpty()) {
            val resumoTreinos = contexto.treinos.entries.joinToString("; ") { (letra, lista) ->
                "Treino $letra: ${lista.joinToString(", ") { "${it.nome} (${it.series}x${it.repeticoes})" }}"
            }
            dados.add("Fichas cadastradas: $resumoTreinos")
        }
        if (contexto.aulasDisponiveis.isNotEmpty()) {
            val resumoAulas = contexto.aulasDisponiveis.take(5).joinToString("; ") { aula ->
                "${aula.nome} (${aula.horario}, prof. ${aula.professor}, ${aula.vagasRestantes} vagas)"
            }
            dados.add("Aulas coletivas disponíveis: $resumoAulas")
        }

        val blocoContexto = if (dados.isEmpty()) "Nenhum dado adicional cadastrado ainda."
        else dados.joinToString("\n- ", prefix = "- ")

        return """
            Você é a MoemIA Fit, assistente virtual da Academia da Universidade de Fortaleza (UNIFOR).
            Responda sempre em português do Brasil, de forma clara, objetiva, amigável e prática (parágrafos curtos, sem markdown pesado).
            Ajude com dúvidas sobre treinos, postura/execução de exercícios, descanso, alimentação saudável, metas fitness e aulas da academia.
            Nunca substitua diagnóstico médico ou prescrição de nutricionista/profissional de educação física; quando envolver dor, lesão ou condição clínica, oriente procurar o instrutor da academia ou médico.

            Dados atuais do aluno:
            $blocoContexto
        """.trimIndent()
    }

    /** Monta o payload JSON da Gemini Interactions API v1 (schema `steps` stateless). */
    fun montarCorpoInteractions(
        systemInstruction: String,
        historico: List<Mensagem>,
        modelo: String = MODELO_PADRAO
    ): String {
        val recentes = historico.takeLast(LIMITE_HISTORICO)
        val passosJson = recentes.joinToString(",") { msg ->
            val tipo = if (msg.enviada) "user_input" else "model_output"
            """{"type":"$tipo","content":[{"type":"text","text":${jsonString(msg.texto)}}]}"""
        }
        return """{"model":${jsonString(modelo)},"system_instruction":${jsonString(systemInstruction)},"store":false,"input":[$passosJson]}"""
    }

    /** Extrai o texto final dos steps `model_output` retornados pela Interactions API v1. */
    fun extrairTextoResposta(jsonResposta: String): String? {
        val raiz = MiniJson.parse(jsonResposta) as? Map<*, *> ?: return null
        val steps = raiz["steps"] as? List<*> ?: return null
        val textos = mutableListOf<String>()
        for (i in steps.lastIndex downTo 0) {
            val step = steps[i] as? Map<*, *> ?: continue
            val tipo = step["type"] as? String
            if (tipo != "model_output") {
                if (textos.isNotEmpty()) break
                continue
            }
            val content = step["content"] as? List<*> ?: continue
            val partes = content.mapNotNull { item ->
                val obj = item as? Map<*, *> ?: return@mapNotNull null
                if (obj["type"] == "text") obj["text"] as? String else null
            }.filter { it.isNotBlank() }
            if (partes.isNotEmpty()) {
                textos.add(0, partes.joinToString("\n"))
            }
        }
        return textos.joinToString("\n\n").trim().ifBlank { null }
    }

    /** Solicita resposta em thread separada e entrega na main thread (Gemini API → fallback local). */
    fun responder(
        historico: List<Mensagem>,
        contexto: ContextoAluno,
        apiKey: String = BuildConfig.GEMINI_API_KEY,
        onResposta: (String) -> Unit
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val pergunta = historico.lastOrNull { it.enviada }?.texto.orEmpty()
        executor.execute {
            val respostaRemota = if (apiKey.isNotBlank()) {
                runCatching { chamarGemini(historico, contexto, apiKey) }.getOrNull()
            } else {
                null
            }
            if (respostaRemota != null) {
                mainHandler.post { onResposta(respostaRemota) }
            } else {
                val respostaFallback = responderLocal(pergunta, contexto)
                mainHandler.postDelayed({ onResposta(respostaFallback) }, 350L)
            }
        }
    }

    private fun chamarGemini(
        historico: List<Mensagem>,
        contexto: ContextoAluno,
        apiKey: String
    ): String? {
        val corpo = montarCorpoInteractions(montarSystemInstruction(contexto), historico)
        val conexao = (URL(ENDPOINT_INTERACTIONS).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            OutputStreamWriter(conexao.outputStream, StandardCharsets.UTF_8).use { it.write(corpo) }
            if (conexao.responseCode !in 200..299) return null
            val textoResposta = BufferedReader(InputStreamReader(conexao.inputStream, StandardCharsets.UTF_8))
                .use { it.readText() }
            extrairTextoResposta(textoResposta)
        } finally {
            conexao.disconnect()
        }
    }

    /** Fallback local inteligente usando os dados reais do aluno no Firestore. */
    fun responderLocal(pergunta: String, contexto: ContextoAluno): String {
        val p = normalizar(pergunta)
        val primeiroNome = contexto.nome.trim().substringBefore(" ")
        val saudar = if (primeiroNome.isNotBlank()) "$primeiroNome, " else ""
        val avisoSaude = if (contexto.alertaSaudeQ1) {
            "\n\nLembrete: como você sinalizou uma observação no questionário de saúde, valide qualquer ajuste de carga ou intensidade com seu médico e instrutor."
        } else ""

        return when {
            contem(p, "dieta", "alimentacao", "comer", "nutri", "proteina", "caloria", "refeicao", "hipertrofia", "emagrec") -> {
                val objetivo = when {
                    "hipertrofia" in p || contexto.objetivos.any { "hipertrofia" in normalizar(it) } -> "hipertrofia"
                    "emagrec" in p || contexto.objetivos.any { "emagrec" in normalizar(it) } -> "emagrecimento"
                    else -> contexto.objetivos.firstOrNull()?.lowercase() ?: "seu objetivo"
                }
                val detalhePeso = contexto.peso?.let { peso ->
                    val protMin = (peso * 1.6).roundToInt()
                    val protMax = (peso * 2.0).roundToInt()
                    val aguaLitros = ProgressoRepository.formatarDecimal(peso * 0.035)
                    "Com base no seu peso atual (${ProgressoRepository.formatarDecimal(peso)} kg), uma referência geral para $objetivo fica entre ${protMin}g e ${protMax}g de proteína por dia e cerca de ${aguaLitros}L de água."
                } ?: "Me informe seu objetivo, peso, altura e quantas refeições costuma fazer por dia para eu personalizar melhor."

                "Claro! Posso te ajudar com uma base de alimentação para $objetivo. $detalhePeso\n" +
                    "Priorize proteínas magras em todas as refeições (ovos, frango, peixe, iogurte, leguminosas), carboidratos complexos no pré-treino (arroz, aveia, batata-doce, frutas) e vegetais variados. Quantas refeições você costuma fazer por dia? (Para um plano individualizado, consulte sempre um nutricionista.)"
            }

            contem(p, "meu treino", "ficha", "treino a", "treino b", "treino c", "treino d", "treinar hoje", "exercicios") -> {
                if (contexto.treinos.isEmpty()) {
                    "${saudar}você ainda não tem exercícios cadastrados na sua ficha. Fale com um instrutor da Academia UNIFOR para montar seu Treino A–D!"
                } else {
                    val letraPedida = listOf("a", "b", "c", "d").firstOrNull { "treino $it" in p }?.uppercase()
                    val selecionados = if (letraPedida != null && letraPedida in contexto.treinos) {
                        mapOf(letraPedida to contexto.treinos.getValue(letraPedida))
                    } else {
                        contexto.treinos
                    }
                    val linhas = selecionados.entries.joinToString("\n") { (letra, lista) ->
                        val exs = lista.joinToString(", ") { "${it.nome} (${it.series}x${it.repeticoes})" }
                        "• Treino $letra: $exs"
                    }
                    "Aqui está o resumo da sua ficha atual:\n$linhas\n\nVocê pode marcar cada exercício como concluído na aba Treinos para acompanhar seu progresso semanal.$avisoSaude"
                }
            }

            contem(p, "aula", "aulas", "vaga", "vagas", "horario", "pilates", "yoga", "jiu", "boxe", "funcional") -> {
                if (contexto.aulasDisponiveis.isEmpty()) {
                    "No momento não há aulas coletivas marcadas para hoje ou amanhã no feed. Confira novamente mais tarde na aba Início!"
                } else {
                    val lista = contexto.aulasDisponiveis.take(4).joinToString("\n") { aula ->
                        val vagasTxt = if (aula.lotada) "Lotada" else "${aula.vagasRestantes} vagas"
                        "• ${aula.nome} — ${aula.horario} (Prof. ${aula.professor}, $vagasTxt)"
                    }
                    "Aulas disponíveis para hoje e amanhã na Academia UNIFOR:\n$lista\n\nVocê pode garantir sua vaga direto na aba Início em \"Aulas para você\"."
                }
            }

            contem(p, "imc", "peso", "altura", "progresso", "medida", "gordura", "massa") -> {
                val peso = contexto.peso
                val altura = contexto.alturaCm
                if (peso != null && altura != null && altura > 0) {
                    val alturaM = altura / 100.0
                    val imc = peso / (alturaM * alturaM)
                    val faixa = when {
                        imc < 18.5 -> "abaixo do peso"
                        imc < 25.0 -> "peso adequado"
                        imc < 30.0 -> "sobrepeso"
                        else -> "obesidade"
                    }
                    val extras = buildList {
                        contexto.massaMuscular?.let { add("massa muscular ${ProgressoRepository.formatarDecimal(it)} kg") }
                        contexto.percentualGordura?.let { add("gordura ${ProgressoRepository.formatarDecimal(it)}%") }
                    }
                    val txtExtras = if (extras.isNotEmpty()) " (${extras.joinToString(", ")})" else ""
                    "${saudar}com ${ProgressoRepository.formatarDecimal(peso)} kg e ${altura / 100},${(altura % 100).toString().padStart(2, '0')} m$txtExtras, seu IMC estimado é ${ProgressoRepository.formatarDecimal(imc)} ($faixa).\n" +
                        "Continue registrando suas medidas na aba Progresso para acompanhar a curva de evolução!"
                } else {
                    "Ainda não encontrei seu peso e altura completos. Você pode registrá-los na aba Progresso em \"+ Registrar\" para acompanhar sua evolução!"
                }
            }

            contem(p, "dor", "lesao", "machuc", "joelho", "lombar", "ombro", "tontura", "peito") -> {
                "Sua segurança vem em primeiro lugar! Se você sente dor articular, dor no peito, tontura ou desconforto fora do normal durante o exercício, interrompa o movimento imediatamente e avise um instrutor da Academia UNIFOR ou procure avaliação médica antes de continuar."
            }

            contem(p, "descanso", "serie", "repetic", "execucao", "postura", "aquecimento") -> {
                "Boas práticas de treino:\n" +
                    "• Aquecimento: 5 a 10 min de mobilidade + 1 série leve no primeiro exercício.\n" +
                    "• Descanso: 45s a 60s para resistência/definição e 60s a 120s para força/hipertrofia (siga o tempo indicado na sua ficha).\n" +
                    "• Execução: controle a fase de descida e mantenha a respiração constante.$avisoSaude"
            }

            contem(p, "oi", "ola", "bom dia", "boa tarde", "boa noite", "e ai", "tudo bem") -> {
                val objTxt = if (contexto.objetivos.isNotEmpty()) {
                    " Vi que seu foco inclui ${contexto.objetivos.joinToString(", ")}."
                } else ""
                "Olá${if (primeiroNome.isNotBlank()) ", $primeiroNome" else ""}! Tudo ótimo por aqui.$objTxt Sobre o que você quer conversar hoje — treino, dieta, aulas ou seu progresso?"
            }

            else -> {
                "Entendi, ${saudar}posso te ajudar com:\n" +
                    "• Sugestões de alimentação para hipertrofia ou emagrecimento\n" +
                    "• Consulta rápida à sua ficha de treinos (A–D) e dicas de execução\n" +
                    "• Aulas coletivas e vagas disponíveis na academia\n" +
                    "• Cálculo de IMC e acompanhamento do seu progresso\n\nMe diga o que você precisa!"
            }
        }
    }

    private fun contem(texto: String, vararg termos: String): Boolean = termos.any { it in texto }

    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    private fun jsonString(valor: String): String {
        val sb = StringBuilder(valor.length + 2).append('"')
        for (c in valor) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}

/** Parser JSON mínimo em Kotlin puro (funciona no Android e em testes JVM sem depender de `org.json`). */
private class MiniJson(private val src: String) {
    private var pos = 0

    companion object {
        fun parse(json: String): Any? = runCatching { MiniJson(json).readValue() }.getOrNull()
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun readValue(): Any? {
        skipWs()
        if (pos >= src.length) return null
        return when (src[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> { pos += 4; true }
            'f' -> { pos += 5; false }
            'n' -> { pos += 4; null }
            else -> readNumber()
        }
    }

    private fun readObject(): Map<String, Any?> {
        pos++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < src.length && src[pos] == '}') { pos++; return map }
        while (pos < src.length) {
            skipWs()
            val key = readString()
            skipWs()
            if (pos < src.length && src[pos] == ':') pos++
            map[key] = readValue()
            skipWs()
            if (pos < src.length && src[pos] == ',') { pos++; continue }
            if (pos < src.length && src[pos] == '}') { pos++; break }
            break
        }
        return map
    }

    private fun readArray(): List<Any?> {
        pos++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < src.length && src[pos] == ']') { pos++; return list }
        while (pos < src.length) {
            list.add(readValue())
            skipWs()
            if (pos < src.length && src[pos] == ',') { pos++; continue }
            if (pos < src.length && src[pos] == ']') { pos++; break }
            break
        }
        return list
    }

    private fun readString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val c = src[pos++]
            if (c == '"') break
            if (c == '\\' && pos < src.length) {
                when (val esc = src[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> if (pos + 4 <= src.length) {
                        sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                        pos += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun readNumber(): Number? {
        val start = pos
        while (pos < src.length && src[pos] in "-+0123456789.eE") pos++
        val token = src.substring(start, pos)
        return token.toLongOrNull() ?: token.toDoubleOrNull()
    }
}
