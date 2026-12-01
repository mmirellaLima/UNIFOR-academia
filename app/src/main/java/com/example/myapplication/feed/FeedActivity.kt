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
import com.google.firebase.firestore.ListenerRegistration

class FeedActivity : BaseActivity() {
    private var escutaAulas: ListenerRegistration? = null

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
       findViewById<View>(R.id.feed_start).setOnClickListener { AppNavigation.workout(this, "Treino A") }
        LegacyNavigation.bind(this, 0, R.id.feed_nav)
        listOf(R.id.feed_bench_card to R.string.feed_bench,
            R.id.feed_curl_card to R.string.feed_curl,
            R.id.feed_shoulder_card to R.string.feed_shoulder).forEach { (id, title) ->
            findViewById<View>(id).setOnClickListener {
                AppNavigation.exercise(this, getString(title))
            }
        }
        com.example.myapplication.navigation.FontAccessibility.bind(this, R.id.feed_font)
        AppNavigation.dashboardBack(this)
    }

    override fun onStart() {
        super.onStart()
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
}
