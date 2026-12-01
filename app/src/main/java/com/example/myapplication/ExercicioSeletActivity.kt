package com.example.myapplication

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.myapplication.navigation.AppNavigation

class ExercicioSeletActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_exercicioselet)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.ExSelet)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val nome = intent.getStringExtra("nome")
        if (nome != null) {
            findViewById<TextView>(R.id.tvTituloExercicio).text = nome
        }

        // Dados do exercício cadastrado pelo admin (vêm do TreinoAActivity)
        val imagem = intent.getStringExtra("imagem")
        val foto = if (imagem != null) com.example.myapplication.treinos.CatalogoExercicios.imagem(this, imagem)
        else when {
            nome?.contains("rosca", ignoreCase = true) == true -> R.drawable.ex_rosca_biceps
            nome?.contains("ombro", ignoreCase = true) == true ||
                    nome?.contains("desenvolvimento", ignoreCase = true) == true ->
                R.drawable.ex_desenvolvimento_ombros
            else -> R.drawable.ex_supino_maquina
        }
        findViewById<ImageView>(R.id.imgExercicio).setImageResource(foto)

        if (intent.hasExtra("series")) {
            findViewById<TextView>(R.id.tvSeries).text = intent.getIntExtra("series", 0).toString()
            findViewById<TextView>(R.id.tvRepeticoes).text = intent.getIntExtra("repeticoes", 0).toString()
            findViewById<TextView>(R.id.tvDescanso).text = "${intent.getIntExtra("descanso", 0)}\""
        }
        intent.getStringExtra("foco")?.takeIf { it.isNotBlank() }?.let { foco ->
            findViewById<TextView>(R.id.tvFocoMuscular).text = "Foco Muscular: $foco"
            // Mapa do corpo (frente e costas) com o músculo do exercício em vermelho
            com.example.myapplication.treinos.CatalogoExercicios.mapaMuscular(this, foco)?.let { (frente, costas) ->
                listOf(R.id.imgCorpoFrente to frente, R.id.imgCorpoCostas to costas).forEach { (viewId, img) ->
                    findViewById<ImageView>(viewId).apply {
                        imageTintList = null
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setImageResource(img)
                    }
                }
            }
        }

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }
        // Concluído (RF10.7 a 10.9): salva no Firestore; se já estava concluído, desfaz.
        val botao = findViewById<android.widget.Button>(R.id.button2)
        val letra = intent.getStringExtra("letra")
        val jaConcluido = intent.getBooleanExtra("concluido", false)
        if (jaConcluido) botao.text = "Desfazer conclusão"
        botao.setOnClickListener {
            if (letra == null || nome == null) {
                finish()
                return@setOnClickListener
            }
            botao.isEnabled = false
            com.example.myapplication.treinos.TreinosRepository.marcarConcluido(letra, nome, !jaConcluido,
                onSucesso = {
                    android.widget.Toast.makeText(
                        this, if (jaConcluido) "Exercício desmarcado" else "Exercício concluído!",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    finish()
                },
                onErro = { mensagem ->
                    botao.isEnabled = true
                    android.widget.Toast.makeText(this, mensagem, android.widget.Toast.LENGTH_LONG).show()
                })
        }

        com.example.myapplication.navigation.LegacyNavigation.bind(this, 3)
    }
}