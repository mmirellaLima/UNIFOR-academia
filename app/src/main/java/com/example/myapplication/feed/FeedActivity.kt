package com.example.myapplication.feed

import com.example.myapplication.navigation.*
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.R
import com.example.myapplication.BaseActivity
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository
import com.example.myapplication.treinos.CatalogoExercicios
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import com.google.firebase.firestore.ListenerRegistration

class FeedActivity : BaseActivity() {
    private var escutaAulas: ListenerRegistration? = null
    private var letraDeHoje = "A"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_feed)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.feed_root)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        findViewById<View>(R.id.feed_back).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        findViewById<View>(R.id.feed_start).setOnClickListener { AppNavigation.workout(this, "Treino $letraDeHoje") }
        LegacyNavigation.bind(this, 0, R.id.feed_nav)
        com.example.myapplication.navigation.FontAccessibility.bind(this, R.id.feed_font)
        AppNavigation.dashboardBack(this)
    }

    override fun onStart() {
        super.onStart()
        carregarResumo()
        com.example.myapplication.perfil.AvatarUi.carregar(this, findViewById(R.id.feed_avatar))
        // Aulas de hoje e amanhã (RF09); a lista atualiza sozinha quando as vagas mudam
        val hoje = AulasRepository.dia(0)
        escutaAulas = AulasRepository.observar(listOf(hoje, AulasRepository.dia(1)), onMudou = { aulas ->
            mostrarAulas(aulas.filter { it.status != Aula.STATUS_CANCELADA }, hoje)
        }, onErro = { mensagem ->
            findViewById<TextView>(R.id.feed_aulas_vazio).apply { visibility = View.VISIBLE; text = mensagem }
        })
    }

    override fun onStop() {
        escutaAulas?.remove()
        escutaAulas = null
        super.onStop()
    }

    private fun mostrarAulas(aulas: List<Aula>, hoje: String) {
        val lista = findViewById<android.widget.LinearLayout>(R.id.feed_aulas)
        lista.removeAllViews()
        val uid = AulasRepository.uidAtual
        aulas.forEach { aula ->
            val card = layoutInflater.inflate(R.layout.item_aula_feed, lista, false)
            val inscrito = aula.inscrito(uid)
            card.findViewById<android.widget.ImageView>(R.id.aula_foto).setImageResource(aula.foto)
            card.findViewById<TextView>(R.id.aula_nome).text = aula.nome
            card.findViewById<TextView>(R.id.aula_professor).text = aula.professor
            card.findViewById<TextView>(R.id.aula_horario).text =
                (if (aula.data == hoje) "Hoje" else "Amanhã") + " · " + aula.horario
            card.findViewById<TextView>(R.id.aula_vagas).apply {
                text = if (aula.lotada && !inscrito) "Lotada" else getString(R.string.feed_vacancies, aula.vagasRestantes)
                setTextColor(android.graphics.Color.parseColor(if (inscrito) "#90FF63" else "#4A52FF"))
            }
            card.findViewById<AppCompatButton>(R.id.aula_acao).apply {
                setText(if (inscrito) R.string.feed_leave else R.string.feed_join)
                val cor = if (inscrito) "#B93630" else if (aula.lotada) "#55555C" else "#3E46F4"
                backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor(cor))
                isEnabled = inscrito || !aula.lotada
                setOnClickListener {
                    if (supportFragmentManager.findFragmentByTag(ClassEnrollmentDialog.TAG) == null) {
                        ClassEnrollmentDialog.paraAula(aula, saindo = inscrito)
                            .showNow(supportFragmentManager, ClassEnrollmentDialog.TAG)
                    }
                }
            }
            lista.addView(card)
        }
        findViewById<TextView>(R.id.feed_aulas_vazio).apply {
            visibility = if (aulas.isEmpty()) View.VISIBLE else View.GONE
            text = "Nenhuma aula marcada para hoje ou amanhã."
        }
    }

    // ---- Dados reais do aluno: nome, treino de hoje, semana e recentes ----

    private fun carregarResumo() {
        val hora = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        findViewById<TextView>(R.id.feed_saudacao).text = when (hora) {
            in 5..11 -> "Bom dia,"
            in 12..17 -> "Boa tarde,"
            else -> "Boa noite,"
        }
        val sessao = DemoSession(this)
        findViewById<TextView>(R.id.feed_nome).text = sessao.displayName
        // Nome do Firestore (corrige também quem já estava logado antes de o nome ser salvo na sessão)
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val nome = doc.getString("nome").orEmpty()
                    if (nome.isNotBlank() && !isDestroyed) {
                        sessao.salvarUsuario(nome, doc.getString("matricula").orEmpty())
                        findViewById<TextView>(R.id.feed_nome).text = nome
                    }
                }
        }

        val desde = AulasRepository.dia(-30)
        TreinosRepository.carregarTodosMeus(onSucesso = { treinos ->
            TreinosRepository.carregarExecucoesDesde(desde, onSucesso = { execucoes ->
                if (!isDestroyed) mostrarResumo(treinos, execucoes)
            }, onErro = { if (!isDestroyed) mostrarResumo(treinos, emptyList()) })
        }, onErro = { if (!isDestroyed) mostrarResumo(emptyMap(), emptyList()) })
    }

    private fun mostrarResumo(
        treinos: Map<String, List<Exercicio>>,
        execucoes: List<TreinosRepository.Execucao>
    ) {
        val hoje = AulasRepository.dia(0)
        val feitosHoje = execucoes.filter { it.data == hoje }.associate { it.letra to it.concluidos.toSet() }

        // Treino de hoje: o primeiro (A a D) que ainda não foi terminado hoje
        val treinoHoje = treinos.entries.firstOrNull { (letra, lista) ->
            !lista.all { it.nome in feitosHoje[letra].orEmpty() }
        } ?: treinos.entries.firstOrNull()
        val botao = findViewById<AppCompatButton>(R.id.feed_start)
        if (treinoHoje == null) {
            findViewById<TextView>(R.id.feed_treino_titulo).text = "Nenhum treino ainda"
            findViewById<TextView>(R.id.feed_treino_qtd).text = "0"
            findViewById<TextView>(R.id.feed_treino_duracao).text = "--"
            botao.text = "Fale com seu instrutor"
            botao.isEnabled = false
        } else {
            letraDeHoje = treinoHoje.key
            val lista = treinoHoje.value
            val focos = lista.map { it.focoMuscular.trim() }.filter { it.isNotBlank() }.distinct()
            findViewById<TextView>(R.id.feed_treino_titulo).text = "Treino ${treinoHoje.key}\n" + juntar(focos)
            findViewById<TextView>(R.id.feed_treino_qtd).text = lista.size.toString()
            findViewById<TextView>(R.id.feed_treino_duracao).text = "${lista.sumOf { TreinosRepository.minutosEstimados(it) }} min"
            val terminado = lista.all { it.nome in feitosHoje[treinoHoje.key].orEmpty() }
            botao.text = if (terminado) "Treino concluído hoje ✓" else "Iniciar Treino ${treinoHoje.key}"
            botao.isEnabled = true
        }

        // Semana (segunda a domingo): dias com exercício concluído e tempo estimado
        val cal = java.util.Calendar.getInstance()
        val diaDaSemana = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 // segunda = 0
        val segunda = AulasRepository.dia(-diaDaSemana)
        val daSemana = execucoes.filter { it.data >= segunda }
        val diasComTreino = daSemana.map { it.data }.toSet()
        val minutos = daSemana.sumOf { exec ->
            exec.concluidos.sumOf { nome ->
                treinos[exec.letra]?.firstOrNull { it.nome == nome }?.let { TreinosRepository.minutosEstimados(it) } ?: 5
            }
        }
        findViewById<TextView>(R.id.feed_semana_treinos).text = diasComTreino.size.toString()
        findViewById<TextView>(R.id.feed_semana_minutos).text = "$minutos min"
        val dias = findViewById<android.widget.LinearLayout>(R.id.feed_dias)
        for (i in 0 until dias.childCount) {
            val dia = dias.getChildAt(i) as TextView
            val data = AulasRepository.dia(i - diaDaSemana)
            val treinou = data in diasComTreino
            dia.setBackgroundResource(if (treinou) R.drawable.feed_day_active else R.drawable.feed_day)
            dia.setTextColor(android.graphics.Color.parseColor(when {
                treinou -> "#454DFF"
                i == diaDaSemana -> "#FFFFFF"
                else -> "#777777"
            }))
            dia.contentDescription = if (treinou) "Treinou neste dia" else null
        }

        // Treinos recentes: os últimos exercícios concluídos (até 3, sem repetir)
        val recentes = execucoes.flatMap { exec ->
            exec.concluidos.mapNotNull { nome -> treinos[exec.letra]?.firstOrNull { it.nome == nome } }
        }.distinctBy { it.nome }.take(3)
        val listaRecentes = findViewById<android.widget.LinearLayout>(R.id.feed_recentes)
        listaRecentes.removeAllViews()
        recentes.forEach { ex ->
            val card = layoutInflater.inflate(R.layout.item_recente_feed, listaRecentes, false)
            card.findViewById<android.widget.ImageView>(R.id.recente_foto)
                .setImageResource(CatalogoExercicios.imagem(this, ex.imagem))
            card.findViewById<TextView>(R.id.recente_nome).text = ex.nome
            card.findViewById<TextView>(R.id.recente_sets).text = "${ex.series} sets  ›"
            card.setOnClickListener {
                startActivity(android.content.Intent(this, com.example.myapplication.ExercicioSeletActivity::class.java)
                    .putExtra("nome", ex.nome).putExtra("imagem", ex.imagem)
                    .putExtra("series", ex.series).putExtra("repeticoes", ex.repeticoes)
                    .putExtra("descanso", ex.descansoSegundos).putExtra("foco", ex.focoMuscular))
            }
            listaRecentes.addView(card)
        }
        findViewById<View>(R.id.feed_recentes_vazio).visibility = if (recentes.isEmpty()) View.VISIBLE else View.GONE
    }

    /** ["Peito", "Ombros", "Bíceps"] -> "Peito, Ombros e Bíceps" */
    private fun juntar(itens: List<String>): String = when {
        itens.isEmpty() -> "Treino"
        itens.size == 1 -> itens[0]
        itens.size <= 3 -> itens.dropLast(1).joinToString(", ") + " e " + itens.last()
        else -> itens.take(2).joinToString(", ") + " e mais ${itens.size - 2}"
    }
}
