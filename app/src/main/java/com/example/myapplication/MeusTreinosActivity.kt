package com.example.myapplication

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.myapplication.navigation.*
import com.example.myapplication.treinos.TreinosRepository

class MeusTreinosActivity : BaseActivity() {

    // letra do treino -> botão dele na tela
    private val botoes = mapOf(
        "A" to R.id.btnTreinoA,
        "B" to R.id.btnTreinoB,
        "C" to R.id.btnTreinoC,
        "D" to R.id.btnTreinoD
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.example.myapplication.navigation.AppNavigation.styleSystemBars(this)
        setContentView(R.layout.activity_meustreinos)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.meusTreinos)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val session = DemoSession(this)
        findViewById<TextView>(R.id.tvNome).text = session.displayName
        findViewById<TextView>(R.id.tvMatricula).text = session.displayRegistration
        botoes.forEach { (letra, id) ->
            findViewById<View>(id).setOnClickListener {
                AppNavigation.workout(this, "Treino $letra")
            }
        }
        findViewById<View>(R.id.btnVoltar).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        LegacyNavigation.bind(this, 3)
    }

    override fun onResume() {
        super.onResume()
        val session = DemoSession(this)
        findViewById<TextView>(R.id.tvNome).text = session.displayName
        findViewById<TextView>(R.id.tvMatricula).text = session.displayRegistration
        com.example.myapplication.perfil.AvatarUi.carregar(this, findViewById(R.id.imgAvatar))
        // mostra só os treinos que o instrutor cadastrou para este aluno
        TreinosRepository.carregarTodosMeus(
            onSucesso = { treinos ->
                if (isFinishing || isDestroyed) return@carregarTodosMeus
                botoes.forEach { (letra, id) ->
                    findViewById<View>(id).visibility =
                        if (letra in treinos) View.VISIBLE else View.GONE
                }
                findViewById<View>(R.id.tvSemTreinos).visibility =
                    if (treinos.isEmpty()) View.VISIBLE else View.GONE
            },
            onErro = { /* se der erro, deixa os botões como estão */ }
        )
    }
}