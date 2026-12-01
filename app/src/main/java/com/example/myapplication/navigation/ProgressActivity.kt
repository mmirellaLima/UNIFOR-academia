package com.example.myapplication.navigation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.myapplication.ExercicioSeletActivity
import com.example.myapplication.ui.progresso.ProgressoScreen
import com.example.myapplication.ui.theme.AcademiaUniforTheme

class ProgressActivity : ComponentActivity() {
    private var refreshKey by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppNavigation.styleSystemBars(this)
        setContent {
            AcademiaUniforTheme {
                ProgressoScreen(
                    refreshKey = refreshKey,
                    onVoltar = { onBackPressedDispatcher.onBackPressed() },
                    onInicio = { AppNavigation.home(this) },
                    onTreinos = { AppNavigation.workouts(this) },
                    onPerfil = { AppNavigation.profile(this) },
                    onChat = { AppNavigation.chat(this) },
                    onExercicio = { ex ->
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
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshKey++
    }
}
