package com.example.myapplication

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.myapplication.navigation.AppNavigation

class NotificacoesActivity : BaseActivity() {

    // true enquanto a tela aplica os valores vindos do Firestore (evita regravar o que acabou de ler)
    private var aplicandoRemoto = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_notificacoes)
        val header = findViewById<View>(R.id.cabecalho)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.notificacoes)) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, 0, b.right, b.bottom)
            header.setPadding(header.paddingLeft, b.top, header.paddingRight, header.paddingBottom)
            insets
        }

        // Cache local (abre rápido) + sincronização com o Firestore
        val prefs = getSharedPreferences("notificacoes", MODE_PRIVATE)
        val swAtualizacoes = findViewById<SwitchCompat>(R.id.swAtualizacoes)
        val swComunicados = findViewById<SwitchCompat>(R.id.swComunicados)
        configurarSwitch(swAtualizacoes, "atualizacoes", true, prefs)
        configurarSwitch(swComunicados, "comunicados", true, prefs)

        // O que estiver salvo na conta vale mais que o cache do aparelho
        NotificacoesRepository.carregar { remoto ->
            if (remoto == null || isFinishing || isDestroyed) return@carregar
            remoto.forEach { (chave, valor) -> prefs.edit().putBoolean(chave, valor).apply() }
            aplicandoRemoto = true
            remoto["atualizacoes"]?.let { swAtualizacoes.isChecked = it }
            remoto["comunicados"]?.let { swComunicados.isChecked = it }
            aplicandoRemoto = false
        }

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }
        findViewById<View>(R.id.btnFonte).setOnClickListener { abrirMenuAcessibilidade() }

        val barra = findViewById<LinearLayout>(R.id.barraInferior)
        barra.getChildAt(0).setOnClickListener { AppNavigation.home(this) }
        barra.getChildAt(1).setOnClickListener { AppNavigation.progress(this) }
        findViewById<View>(R.id.btnChat).setOnClickListener { AppNavigation.chat(this) }
        barra.getChildAt(3).setOnClickListener { AppNavigation.workouts(this) }
        barra.getChildAt(4).setOnClickListener { AppNavigation.profile(this) }
    }

    private fun configurarSwitch(
        sw: SwitchCompat,
        chave: String,
        padrao: Boolean,
        prefs: android.content.SharedPreferences
    ) {
        val estados = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.trackTintList = ColorStateList(
            estados,
            intArrayOf(Color.parseColor("#8AB4FF"), Color.parseColor("#4A4A4F"))
        )
        sw.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        sw.isChecked = prefs.getBoolean(chave, padrao)
        sw.setOnCheckedChangeListener { _, marcado ->
            if (aplicandoRemoto) return@setOnCheckedChangeListener
            prefs.edit().putBoolean(chave, marcado).apply()
            NotificacoesRepository.salvar(chave, marcado)
        }
    }
}