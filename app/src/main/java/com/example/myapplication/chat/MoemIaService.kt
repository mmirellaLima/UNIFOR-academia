package com.example.myapplication.chat

import android.os.Handler
import android.os.Looper
import com.example.myapplication.BuildConfig
import com.example.myapplication.Mensagem
import com.example.myapplication.progresso.ProgressoRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Integração do chat MoemIA Fit com a API do Gemini e fallback local com os dados do aluno. */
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
        if (contexto.matricula.isNotBlank()) dados.add("Matrícula: ${contexto.matricula}")
        contexto.idade?.let { dados.add("Idade: $it anos") }
        contexto.peso?.let { dados.add("Peso atual: ${ProgressoRepository.formatarDecimal(it)} kg") }
        contexto.pesoInicial?.let { dados.add("Peso inicial no cadastro: ${ProgressoRepository.formatarDecimal(it)} kg") }
        contexto.alturaCm?.let {
            dados.add("Altura: ${it / 100},${(it % 100).toString().padStart(2, '0')} m")
        }
        contexto.massaMuscular?.let { dados.add("Massa muscular: ${ProgressoRepository.formatarDecimal(it)} kg") }
        contexto.percentualGordura?.let { dados.add("Percentual de gordura: ${ProgressoRepository.formatarDecimal(it)}%") }
        if (contexto.objetivos.isNotEmpty()) dados.add("Objetivos: ${contexto.objetivos.joinToString(", ")}")

        if (contexto.condicoesSaudeSim.isNotEmpty()) {
            dados.add("Questionário 1 (Saúde / PAR-Q) - condições marcadas como SIM: ${contexto.condicoesSaudeSim.joinToString("; ")}")
        } else if (contexto.q1Respostas.any { it.isNotBlank() }) {
            dados.add("Questionário 1 (Saúde / PAR-Q): todas as perguntas respondidas como NÃO")
        }

        val q2 = mutableListOf<String>()
        contexto.frequenciaSemanal?.let { q2.add("frequência pretendida: $it vezes/semana") }
        if (contexto.tempoSemExercicios.isNotBlank()) q2.add("tempo sem exercícios: ${contexto.tempoSemExercicios}")
        contexto.jaPraticouAcademia?.let { q2.add("já praticou musculação/funcional: ${if (it) "Sim" else "Não"}") }
        contexto.possuiLesao?.let {
            val txt = if (it && contexto.detalhesLesao.isNotBlank()) "Sim (${contexto.detalhesLesao})" else if (it) "Sim" else "Não"
            q2.add("histórico de lesão muscular: $txt")
        }
        contexto.possuiDor?.let {
            val txt = if (it && contexto.detalhesDor.isNotBlank()) "Sim (${contexto.detalhesDor})" else if (it) "Sim" else "Não"
            q2.add("dor articular/muscular: $txt")
        }
        contexto.fezCirurgia?.let {
            val txt = if (it && contexto.detalhesCirurgia.isNotBlank()) "Sim (${contexto.detalhesCirurgia})" else if (it) "Sim" else "Não"
            q2.add("cirurgia recente: $txt")
        }
        contexto.fuma?.let { q2.add("fuma: ${if (it) "Sim" else "Não"}") }
        contexto.ingereAlcool?.let { q2.add("ingere bebida alcoólica: ${if (it) "Sim" else "Não"}") }
        if (q2.isNotEmpty()) {
            dados.add("Questionário 2 (Anamnese): ${q2.joinToString("; ")}")
        }

        if (contexto.historicoMedidas.isNotEmpty()) {
            val resumoMedidas = contexto.historicoMedidas.takeLast(8).joinToString("; ") { m ->
                val extras = buildList {
                    m.massaMuscular?.let { add("massa ${ProgressoRepository.formatarDecimal(it)} kg") }
                    m.percentualGordura?.let { add("gordura ${ProgressoRepository.formatarDecimal(it)}%") }
                }
                val suf = if (extras.isNotEmpty()) " (${extras.joinToString(", ")})" else ""
                "${ProgressoRepository.formatarDataBr(m.data)}: ${ProgressoRepository.formatarDecimal(m.peso)} kg$suf"
            }
            dados.add("Histórico de medidas: $resumoMedidas")
        }

        if (contexto.treinos.isNotEmpty()) {
            val resumoTreinos = contexto.treinos.entries.joinToString("; ") { (letra, lista) ->
                "Treino $letra: ${lista.joinToString(", ") { "${it.nome} (${it.series}x${it.repeticoes}, descanso ${it.descansoSegundos}s, foco ${it.focoMuscular})" }}"
            }
            dados.add("Fichas cadastradas: $resumoTreinos")
        }

        if (contexto.execucoesRecentes.isNotEmpty()) {
            val diasTreinados = contexto.execucoesRecentes.map { it.data }.toSet().size
            val ultimas = contexto.execucoesRecentes.take(5).joinToString("; ") { ex ->
                "${ProgressoRepository.formatarDataBr(ex.data)} Treino ${ex.letra}: ${ex.concluidos.joinToString(", ")}"
            }
            dados.add("Treinos concluídos nos últimos 30 dias ($diasTreinados dias): $ultimas")
        }

        if (contexto.aulasDisponiveis.isNotEmpty()) {
            val resumoAulas = contexto.aulasDisponiveis.take(6).joinToString("; ") { aula ->
                val inscricao = if (aula.inscrito(contexto.uid)) " [INSCRITO]" else ""
                "${aula.nome} (${aula.horario}, prof. ${aula.professor}, ${aula.vagasRestantes} vagas)$inscricao"
            }
            dados.add("Aulas coletivas disponíveis: $resumoAulas")
        }

        val blocoContexto = if (dados.isEmpty()) "Nenhum dado adicional cadastrado ainda."
        else dados.joinToString("\n- ", prefix = "- ")

        return """
            Você é a MoemIA Fit, assistente virtual da Academia da Universidade de Fortaleza (UNIFOR).
            Responda sempre em português do Brasil, de forma clara, objetiva e prática (parágrafos curtos, sem markdown pesado).
            Use os dados do aluno abaixo para personalizar suas orientações sobre treinos, exercícios, alimentação, aulas e evolução, respeitando condições de saúde (Questionário 1), lesões, dores ou cirurgias (Questionário 2).
            Não substitua avaliação médica ou de profissionais de saúde; quando houver condição clínica, dor, lesão ou cirurgia registrada, recomende acompanhamento médico e do instrutor da academia.

            Dados do aluno:
            $blocoContexto
        """.trimIndent()
    }

    fun montarCorpoInteractions(
        systemInstruction: String,
        historico: List<Mensagem>,
        modelo: String = MODELO_PADRAO
    ): String {
        val passos = JSONArray()
        for (msg in historico.takeLast(LIMITE_HISTORICO)) {
            val parte = JSONObject()
                .put("type", "text")
                .put("text", msg.texto)
            val passo = JSONObject()
                .put("type", if (msg.enviada) "user_input" else "model_output")
                .put("content", JSONArray().put(parte))
            passos.put(passo)
        }
        return JSONObject()
            .put("model", modelo)
            .put("system_instruction", systemInstruction)
            .put("store", false)
            .put("input", passos)
            .toString()
    }

    fun extrairTextoResposta(jsonResposta: String): String? {
        val raiz = runCatching { JSONObject(jsonResposta) }.getOrNull() ?: return null
        val steps = raiz.optJSONArray("steps") ?: return null
        val textos = mutableListOf<String>()
        for (i in steps.length() - 1 downTo 0) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") != "model_output") {
                if (textos.isNotEmpty()) break
                continue
            }
            val content = step.optJSONArray("content") ?: continue
            val partes = mutableListOf<String>()
            for (j in 0 until content.length()) {
                val item = content.optJSONObject(j) ?: continue
                if (item.optString("type") == "text") {
                    val texto = item.optString("text", "")
                    if (texto.isNotBlank()) partes.add(texto)
                }
            }
            if (partes.isNotEmpty()) {
                textos.add(0, partes.joinToString("\n"))
            }
        }
        return textos.joinToString("\n\n").trim().ifBlank { null }
    }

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

    fun responderLocal(pergunta: String, contexto: ContextoAluno): String {
        val p = normalizar(pergunta)
        val primeiroNome = contexto.nome.trim().substringBefore(" ")
        val saudar = if (primeiroNome.isNotBlank()) "$primeiroNome, " else ""
        val avisoSaude = if (contexto.alertaSaudeQ1) {
            "\n\nLembrete: como você sinalizou uma observação no questionário de saúde, valide qualquer ajuste de carga ou intensidade com seu médico e instrutor."
        } else {
            ""
        }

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
                    "${saudar}você ainda não tem exercícios cadastrados na sua ficha. Fale com um instrutor da Academia UNIFOR para montar seu Treino A-D!"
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
                        "• ${aula.nome} - ${aula.horario} (Prof. ${aula.professor}, $vagasTxt)"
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

            contem(p, "questionario", "anamnese", "saude", "doenca", "restric", "cirurgia", "habito", "meus dados", "historico de saude") -> {
                val itens = mutableListOf<String>()
                if (contexto.condicoesSaudeSim.isNotEmpty()) {
                    itens.add("• Saúde (Q1): ${contexto.condicoesSaudeSim.joinToString("; ")}")
                } else if (contexto.q1Respostas.any { it.isNotBlank() }) {
                    itens.add("• Saúde (Q1): nenhuma restrição sinalizada.")
                }
                if (contexto.possuiLesao == true) {
                    itens.add("• Lesão muscular: Sim${if (contexto.detalhesLesao.isNotBlank()) " (${contexto.detalhesLesao})" else ""}")
                }
                if (contexto.possuiDor == true) {
                    itens.add("• Dor articular/muscular: Sim${if (contexto.detalhesDor.isNotBlank()) " (${contexto.detalhesDor})" else ""}")
                }
                if (contexto.fezCirurgia == true) {
                    itens.add("• Cirurgia recente: Sim${if (contexto.detalhesCirurgia.isNotBlank()) " (${contexto.detalhesCirurgia})" else ""}")
                }
                contexto.frequenciaSemanal?.let { itens.add("• Frequência pretendida: $it vezes/semana") }
                if (contexto.tempoSemExercicios.isNotBlank()) itens.add("• Tempo parado: ${contexto.tempoSemExercicios}")
                if (contexto.fuma != null || contexto.ingereAlcool != null) {
                    itens.add("• Hábitos: fuma (${if (contexto.fuma == true) "Sim" else "Não"}), álcool (${if (contexto.ingereAlcool == true) "Sim" else "Não"})")
                }
                if (itens.isEmpty()) {
                    "${saudar}ainda não encontrei respostas salvas dos seus questionários de saúde. Você pode preenchê-los ou refazê-los em Configurações > Refazer questionário de saúde."
                } else {
                    "Aqui está o resumo dos seus questionários de saúde e anamnese:\n${itens.joinToString("\n")}$avisoSaude"
                }
            }

            contem(p, "dor", "lesao", "machuc", "joelho", "lombar", "ombro", "tontura", "peito") -> {
                val contextoLesao = buildList {
                    if (contexto.possuiLesao == true && contexto.detalhesLesao.isNotBlank()) add("lesão registrada (${contexto.detalhesLesao})")
                    if (contexto.possuiDor == true && contexto.detalhesDor.isNotBlank()) add("dor registrada (${contexto.detalhesDor})")
                    if (contexto.fezCirurgia == true && contexto.detalhesCirurgia.isNotBlank()) add("cirurgia registrada (${contexto.detalhesCirurgia})")
                }
                val extra = if (contextoLesao.isNotEmpty()) "\nNotei na sua anamnese: ${contextoLesao.joinToString(", ")}." else ""
                "Sua segurança vem em primeiro lugar! Se você sente dor articular, dor no peito, tontura ou desconforto fora do normal durante o exercício, interrompa o movimento imediatamente e avise um instrutor da Academia UNIFOR ou procure avaliação médica antes de continuar.$extra"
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
                "Olá${if (primeiroNome.isNotBlank()) ", $primeiroNome" else ""}! Tudo ótimo por aqui.$objTxt Sobre o que você quer conversar hoje: treino, dieta, aulas ou seu progresso?"
            }

            else -> {
                "Entendi, ${saudar}posso te ajudar com:\n" +
                    "• Sugestões de alimentação para hipertrofia ou emagrecimento\n" +
                    "• Consulta rápida à sua ficha de treinos (A-D) e dicas de execução\n" +
                    "• Aulas coletivas e vagas disponíveis na academia\n" +
                    "• Cálculo de IMC e acompanhamento do seu progresso\n\nMe diga o que você precisa!"
            }
        }
    }

    private fun contem(texto: String, vararg termos: String): Boolean = termos.any { it in texto }

    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
}
