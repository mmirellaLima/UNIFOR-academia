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
import com.example.myapplication.aulas.AulasRepository
import com.example.myapplication.treinos.CatalogoExercicios
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import java.util.Calendar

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
        atualizarDiasSemana()
        TreinosRepository.carregarMeu(letra, onSucesso = { lista ->
            if (isFinishing || isDestroyed) return@carregarMeu
            atualizarCategoria(lista)
            if (lista.isEmpty()) {
                mostrar(lista, emptySet())
                status.text = "Nenhum exercício cadastrado neste treino ainda. Fale com o seu instrutor."
                return@carregarMeu
            }
            TreinosRepository.carregarConcluidos(letra, onSucesso = { concluidos ->
                if (isFinishing || isDestroyed) return@carregarConcluidos
                mostrar(lista, concluidos)
                status.visibility = View.GONE
            }, onErro = {
                if (isFinishing || isDestroyed) return@carregarConcluidos
                mostrar(lista, emptySet())
                status.visibility = View.GONE
            })
        }, onErro = { mensagem ->
            if (isFinishing || isDestroyed) return@carregarMeu
            status.text = mensagem
        })
    }

    private fun atualizarCategoria(exercicios: List<Exercicio>) {
        val focos = exercicios.map { it.focoMuscular.trim() }.filter { it.isNotBlank() }.distinct()
        val texto = when {
            focos.isEmpty() -> "Treino $letra"
            focos.size == 1 -> focos[0]
            focos.size <= 3 -> focos.dropLast(1).joinToString(", ") + " e " + focos.last()
            else -> focos.take(2).joinToString(", ") + " +${focos.size - 2}"
        }
        findViewById<TextView>(R.id.tvCategoriaTreino).text = texto
    }

    private fun atualizarDiasSemana() {
        val cal = Calendar.getInstance()
        val diaDaSemana = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val segunda = AulasRepository.dia(-diaDaSemana)
        TreinosRepository.carregarExecucoesDesde(
            desde = segunda,
            onSucesso = { execucoes ->
                if (isFinishing || isDestroyed) return@carregarExecucoesDesde
                val datas = execucoes.filter { it.letra == letra }.map { it.data }.toSet()
                val container = findViewById<LinearLayout>(R.id.containerDiasSemana)
                for (i in 0 until container.childCount) {
                    val tv = container.getChildAt(i) as? TextView ?: continue
                    val dataDia = AulasRepository.dia(i - diaDaSemana)
                    val ponto = if (dataDia in datas) R.drawable.ponto_azul else R.drawable.ponto_cinza
                    tv.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, ponto)
                }
            },
            onErro = {}
        )
    }

    private fun mostrar(exercicios: List<Exercicio>, concluidos: Set<String>) {
        val pendentes = findViewById<LinearLayout>(R.id.containerExercicios)
        val feitos = findViewById<LinearLayout>(R.id.containerConcluidos)
        pendentes.removeAllViews()
        feitos.removeAllViews()
        val inflater = LayoutInflater.from(this)
        exercicios.forEach { ex ->
            val concluido = ex.nome in concluidos
            val destino = if (concluido) feitos else pendentes
            val card = inflater.inflate(R.layout.item_exercicio_treino, destino, false)
            card.findViewById<ImageView>(R.id.imgExercicioItem)
                .setImageResource(CatalogoExercicios.imagem(this, ex.imagem))
            card.findViewById<TextView>(R.id.tvNomeExercicioItem).text = ex.nome
            card.findViewById<TextView>(R.id.tvSetsItem).text = "${ex.series} sets"
            if (concluido) card.alpha = 0.5f
            card.setOnClickListener { abrirExercicio(ex, concluido) }
            destino.addView(card)
        }
        val temConcluidos = feitos.childCount > 0
        findViewById<View>(R.id.tvConcluidosTitulo).visibility = if (temConcluidos) View.VISIBLE else View.GONE
        feitos.visibility = if (temConcluidos) View.VISIBLE else View.GONE
    }

    private fun abrirExercicio(ex: Exercicio, concluido: Boolean) {
        startActivity(
            Intent(this, ExercicioSeletActivity::class.java)
                .putExtra("letra", letra)
                .putExtra("concluido", concluido)
                .putExtra("nome", ex.nome)
                .putExtra("imagem", ex.imagem)
                .putExtra("series", ex.series)
                .putExtra("repeticoes", ex.repeticoes)
                .putExtra("descanso", ex.descansoSegundos)
                .putExtra("foco", ex.focoMuscular)
        )
    }
}
