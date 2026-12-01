package com.example.myapplication

import android.content.SharedPreferences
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class NotificacoesActivity : BaseActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var swAtualizacoes: SwitchCompat
    private lateinit var swComunicados: SwitchCompat
    private var carregandoRemoto = false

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

        prefs = getSharedPreferences("notificacoes", MODE_PRIVATE)
        swAtualizacoes = findViewById(R.id.swAtualizacoes)
        swComunicados = findViewById(R.id.swComunicados)

        configurarSwitch(swAtualizacoes, "atualizacoes", true)
        configurarSwitch(swComunicados, "comunicados", false)
        carregarDoFirestore()

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }
        findViewById<View>(R.id.btnFonte).setOnClickListener { abrirMenuAcessibilidade() }

        val barra = findViewById<LinearLayout>(R.id.barraInferior)
        barra.getChildAt(0).setOnClickListener { AppNavigation.home(this) }
        barra.getChildAt(1).setOnClickListener { AppNavigation.progress(this) }
        findViewById<View>(R.id.btnChat).setOnClickListener { AppNavigation.chat(this) }
        barra.getChildAt(3).setOnClickListener { AppNavigation.workouts(this) }
        barra.getChildAt(4).setOnClickListener { AppNavigation.profile(this) }
    }

    private fun configurarSwitch(sw: SwitchCompat, chave: String, padrao: Boolean) {
        val estados = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.trackTintList = ColorStateList(
            estados,
            intArrayOf(Color.parseColor("#8AB4FF"), Color.parseColor("#4A4A4F"))
        )
        sw.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        sw.isChecked = prefs.getBoolean(chave, padrao)
        sw.setOnCheckedChangeListener { _, marcado ->
            prefs.edit().putBoolean(chave, marcado).apply()
            if (!carregandoRemoto) salvarNoFirestore()
        }
    }

    private fun carregarDoFirestore() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                if (isDestroyed) return@addOnSuccessListener
                val mapa = doc.get("notificacoes") as? Map<*, *> ?: return@addOnSuccessListener
                carregandoRemoto = true
                (mapa["atualizacoes"] as? Boolean)?.let {
                    prefs.edit().putBoolean("atualizacoes", it).apply()
                    swAtualizacoes.isChecked = it
                }
                (mapa["comunicados"] as? Boolean)?.let {
                    prefs.edit().putBoolean("comunicados", it).apply()
                    swComunicados.isChecked = it
                }
                carregandoRemoto = false
            }
    }

    private fun salvarNoFirestore() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val dados = mapOf(
            "notificacoes" to mapOf(
                "atualizacoes" to swAtualizacoes.isChecked,
                "comunicados" to swComunicados.isChecked
            )
        )
        FirebaseFirestore.getInstance().collection("users").document(uid)
            .set(dados, SetOptions.merge())
    }
}
