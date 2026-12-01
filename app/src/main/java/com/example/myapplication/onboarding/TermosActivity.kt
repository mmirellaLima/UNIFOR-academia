package com.example.myapplication.onboarding

import com.example.myapplication.R

import com.example.myapplication.navigation.*
import android.content.Intent
import android.os.Bundle
import android.text.Html
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.saude.Questionario1Repository

class TermosActivity : com.example.myapplication.BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.ob_activity_termos)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.ob_main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val statementView = findViewById<TextView>(R.id.ob_text_termos_statement)
        statementView.text = Html.fromHtml(getString(R.string.ob_termos_checkbox_text), Html.FROM_HTML_MODE_LEGACY)

        val checkbox = findViewById<AppCompatCheckBox>(R.id.ob_checkbox_termos)
        val erroView = findViewById<TextView>(R.id.ob_termos_error)
        val btnProximo = findViewById<AppCompatButton>(R.id.ob_button_proximo)

        findViewById<ImageButton>(R.id.ob_back_button).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Only a user click advances the preview; restoring the checkbox must not open another screen.
        val reviewing = intent.getBooleanExtra(AppNavigation.EXTRA_RETAKE, false)
        val session = DemoSession(this)
        var salvando = false
        if (savedInstanceState == null) checkbox.isChecked = if (reviewing) session.reviewTerms else session.termsAccepted
        fun continuar() {
            if (reviewing) {
                session.completeHealthReview()
                startActivity(Intent(this, com.example.myapplication.questionario2.Questionario2Activity::class.java)
                    .putExtra(AppNavigation.EXTRA_RETAKE, true))
            } else {
                session.termsAccepted = true
                AppNavigation.setup(this, SetupStep.SOURCE)
            }
        }
        fun advanceFromTerms() {
            if (salvando) return
            if (!checkbox.isChecked) {
                erroView.visibility = View.VISIBLE
                return
            }
            erroView.visibility = View.GONE
            val respostas = List(Questionario1Repository.TOTAL_PERGUNTAS) { i ->
                session.answer(i, reviewing).ifBlank { session.answer(i, retake = false) }
            }
            if (!Questionario1Repository.usuarioLogado()) {
                continuar()
                return
            }
            salvando = true
            checkbox.isEnabled = false
            btnProximo.isEnabled = false
            Questionario1Repository.concluir(
                respostas = respostas,
                termosAceitos = true,
                idade = if (!reviewing) session.age else null,
                peso = if (!reviewing) session.weight.toDouble() else null,
                alturaCm = if (!reviewing) session.height else null,
                onSucesso = {
                    salvando = false
                    if (!isDestroyed) {
                        checkbox.isEnabled = true
                        btnProximo.isEnabled = true
                        continuar()
                    }
                },
                onErro = { mensagem ->
                    salvando = false
                    if (!isDestroyed) {
                        checkbox.isEnabled = true
                        btnProximo.isEnabled = true
                        Toast.makeText(this, mensagem, Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
        checkbox.setOnClickListener {
            if (reviewing) session.reviewTerms = checkbox.isChecked
            else session.termsAccepted = checkbox.isChecked
            if (checkbox.isChecked) erroView.visibility = View.GONE
        }
        findViewById<LinearLayout>(R.id.ob_terms_layout).setOnClickListener {
            checkbox.performClick()
        }
        btnProximo.setOnClickListener { advanceFromTerms() }
    }
    override fun onResume() {
        super.onResume()
        if (!intent.getBooleanExtra(AppNavigation.EXTRA_RETAKE, false)) DemoSession(this).step = SetupStep.TERMS
    }

}
