package com.example.myapplication.questionario2

import com.example.myapplication.R


class CompletionActivity : CadastroActivity() {
    override val screenLayout = R.layout.q2_activity_completion
    override val optionIds = emptyList<Int>()

    override fun onAnswerConfirmed() {
        if (reviewing) {
            com.example.myapplication.navigation.DemoSession(this).completeHealthReview()
            com.example.myapplication.navigation.AppNavigation.finishReview(this)
        } else {
            com.example.myapplication.navigation.AppNavigation.profile(this)
        }
    }
}
