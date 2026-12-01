package com.example.myapplication

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.myapplication.treinos.CatalogoExercicios
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository

/** Treino do aluno logado (A/B/C/D), com os exercícios que o admin cadastrou no Firestore. */
class TreinoAActivity : BaseActivity() {
    private lateinit var letra: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_treinoa)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.TreinoA)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Titulo vem do Meus treinos / Feed ("Treino A", "Treino B"...)
        val titulo = intent.getStringExtra("treino") ?: "Treino A"
        findViewById<TextView>(R.id.tvTitulo).text = titulo
        letra = titulo.trim().takeLast(1).uppercase().takeIf { it in TreinosRepository.LETRAS } ?: "A"

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }

        com.example.myapplication.navigation.LegacyNavigation.bind(this, 3)
    }

    override fun onResume() {
        super.onResume()
        carregar()
    }

    private fun carregar() {
        val status = findViewById<TextView>(R.id.tvStatusTreino)
        status.visibility = View.VISIBLE
        status.text = "Carregando treino..."
        TreinosRepository.carregarMeu(letra, onSucesso = { lista ->
            if (isFinishing || isDestroyed) return@carregarMeu
            mostrar(lista)
            if (lista.isEmpty()) status.text = "Nenhum exercício cadastrado neste treino ainda. Fale com o seu instrutor."
            else status.visibility = View.GONE
        }, onErro = { mensagem ->
            if (isFinishing || isDestroyed) return@carregarMeu
            status.text = mensagem
        })
    }

    private fun mostrar(exercicios: List<Exercicio>) {
        val container = findViewById<LinearLayout>(R.id.containerExercicios)
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        exercicios.forEach { ex ->
            val card = inflater.inflate(R.layout.item_exercicio_treino, container, false)
            card.findViewById<ImageView>(R.id.imgExercicioItem)
                .setImageResource(CatalogoExercicios.imagem(this, ex.imagem))
            card.findViewById<TextView>(R.id.tvNomeExercicioItem).text = ex.nome
            card.findViewById<TextView>(R.id.tvSetsItem).text = "${ex.series} sets"
            card.setOnClickListener { abrirExercicio(ex) }
            container.addView(card)
        }
    }

    private fun abrirExercicio(ex: Exercicio) {
        startActivity(
            Intent(this, ExercicioSeletActivity::class.java)
                .putExtra("nome", ex.nome)
                .putExtra("imagem", ex.imagem)
                .putExtra("series", ex.series)
                .putExtra("repeticoes", ex.repeticoes)
                .putExtra("descanso", ex.descansoSegundos)
                .putExtra("foco", ex.focoMuscular)
        )
    }
}
