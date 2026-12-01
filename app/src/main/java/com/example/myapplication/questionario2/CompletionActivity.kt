package com.example.myapplication.questionario2

import android.content.Intent
import com.example.myapplication.ObjetivosActivity
import com.example.myapplication.R
import com.example.myapplication.navigation.AccessRole
import com.example.myapplication.navigation.AppNavigation
import com.example.myapplication.navigation.DemoSession
import com.example.myapplication.onboarding.PerfilActivity

class CompletionActivity : CadastroActivity() {
    override val screenLayout = R.layout.q2_activity_completion
    override val optionIds = emptyList<Int>()

    override fun onAnswerConfirmed() {
        val session = DemoSession(this)
        if (reviewing) {
            session.completeHealthReview()
            AppNavigation.finishReview(this)
        } else {
            // RF05.29: finaliza o questionário e direciona para a definição de objetivos (RF07),
            // deixando o Perfil (RF06) abaixo na pilha para exibir os objetivos salvos ao retornar.
            session.enterDemo(AccessRole.STUDENT)
            startActivities(
                arrayOf(
                    Intent(this, PerfilActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    Intent(this, ObjetivosActivity::class.java)
                )
            )
            finish()
        }
    }
}
