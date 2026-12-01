package com.example.myapplication

import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.myapplication.auth.AuthRepository
import com.example.myapplication.navigation.AppNavigation

class EditarEmailActivity : BaseActivity() {

    private lateinit var tvEmailAtual: TextView
    private lateinit var etEmailNovo: EditText
    private lateinit var btnConfirmar: AppCompatButton
    private var salvando = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_editar_email)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.editarEmail)) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }

        tvEmailAtual = findViewById(R.id.tvEmailAtual)
        etEmailNovo = findViewById(R.id.etEmailNovo)
        btnConfirmar = findViewById(R.id.btnConfirmar)

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }
        btnConfirmar.setOnClickListener { validarESalvar() }

        findViewById<View>(R.id.btnFonte).setOnClickListener { abrirMenuAcessibilidade() }

        val barra = findViewById<LinearLayout>(R.id.barraInferior)
        barra.getChildAt(0).setOnClickListener { AppNavigation.home(this) }
        barra.getChildAt(1).setOnClickListener { AppNavigation.progress(this) }
        findViewById<View>(R.id.btnChat).setOnClickListener { AppNavigation.chat(this) }
        barra.getChildAt(3).setOnClickListener { AppNavigation.workouts(this) }
        barra.getChildAt(4).setOnClickListener { AppNavigation.profile(this) }
    }

    override fun onResume() {
        super.onResume()
        AuthRepository.emailAtual()?.takeIf { it.isNotBlank() }?.let { tvEmailAtual.text = it }
        AuthRepository.carregarDadosConta(
            onSucesso = { perfil ->
                if (!isDestroyed && perfil != null && perfil.email.isNotBlank()) {
                    tvEmailAtual.text = perfil.email
                }
            }
        )
    }

    private fun validarESalvar() {
        if (salvando) return
        val email = etEmailNovo.text.toString().trim()
        when {
            email.isEmpty() ->
                Toast.makeText(this, "Digite o novo e-mail", Toast.LENGTH_SHORT).show()
            !Patterns.EMAIL_ADDRESS.matcher(email).matches() ->
                Toast.makeText(this, "E-mail inválido", Toast.LENGTH_SHORT).show()
            else -> enviarAtualizacao(email, senhaAtual = null)
        }
    }

    private fun enviarAtualizacao(email: String, senhaAtual: String?) {
        definirCarregando(true)
        AuthRepository.atualizarEmail(
            novoEmail = email,
            senhaAtual = senhaAtual,
            onSucesso = { msg ->
                definirCarregando(false)
                if (isDestroyed) return@atualizarEmail
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                finish()
            },
            onRequerSenha = {
                definirCarregando(false)
                if (!isDestroyed) pedirSenhaAtual(email)
            },
            onErro = { msg ->
                definirCarregando(false)
                if (!isDestroyed) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun pedirSenhaAtual(novoEmail: String) {
        val campo = EditText(this).apply {
            hint = "Senha atual"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val container = FrameLayout(this).apply {
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(campo)
        }
        AlertDialog.Builder(this)
            .setTitle("Confirme sua senha")
            .setMessage("Por segurança, digite sua senha atual para alterar o e-mail.")
            .setView(container)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Confirmar") { _, _ ->
                val senha = campo.text.toString()
                if (senha.isBlank()) {
                    Toast.makeText(this, "Digite sua senha atual", Toast.LENGTH_SHORT).show()
                } else {
                    enviarAtualizacao(novoEmail, senha)
                }
            }
            .show()
    }

    private fun definirCarregando(ativo: Boolean) {
        salvando = ativo
        btnConfirmar.isEnabled = !ativo
        btnConfirmar.text = if (ativo) "Salvando..." else "Confirmar"
    }
}
