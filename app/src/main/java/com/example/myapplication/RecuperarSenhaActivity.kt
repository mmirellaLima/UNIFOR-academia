package com.example.myapplication

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.example.myapplication.auth.AuthRepository

class RecuperarSenhaActivity : BaseActivity() {

    private var enviado = false
    private var carregando = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_recuperar_senha)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.RecuperarSenha)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val tvTitulo = findViewById<TextView>(R.id.tvTitulo)
        val tvDescricao = findViewById<TextView>(R.id.tvDescricao)
        val tvLabel = findViewById<TextView>(R.id.tvLabel)
        val campo = findViewById<View>(R.id.campoMatricula)
        val etMatricula = findViewById<EditText>(R.id.etMatricula)
        val tvErroCampo = findViewById<TextView>(R.id.tvErroCampo)
        val btnContinuar = findViewById<AppCompatButton>(R.id.btnContinuar)

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }

        etMatricula.doAfterTextChanged { tvErroCampo.visibility = View.GONE }

        btnContinuar.setOnClickListener {
            if (carregando) return@setOnClickListener
            if (enviado) {
                finish()
                return@setOnClickListener
            }
            val matricula = etMatricula.text.toString().trim()
            if (matricula.isEmpty()) {
                tvErroCampo.visibility = View.VISIBLE
                return@setOnClickListener
            }

            carregando = true
            btnContinuar.isEnabled = false
            btnContinuar.text = "Verificando..."

            AuthRepository.recuperarSenhaPorMatricula(
                matricula = matricula,
                onSucesso = { emailMascarado ->
                    carregando = false
                    if (isDestroyed) return@recuperarSenhaPorMatricula
                    enviado = true
                    tvTitulo.text = "E-mail enviado com sucesso!"
                    tvDescricao.text = "E-mail enviado para $emailMascarado com as informações para alteração de senha"
                    tvLabel.visibility = View.GONE
                    campo.visibility = View.GONE
                    tvErroCampo.visibility = View.GONE
                    btnContinuar.isEnabled = true
                    btnContinuar.text = "Voltar"
                },
                onNaoEncontrada = {
                    carregando = false
                    if (isDestroyed) return@recuperarSenhaPorMatricula
                    tvTitulo.text = "Matrícula não encontrada!"
                    tvDescricao.text = "Ops, não foi possível identificar uma conta correspondente. " +
                        "Verifique as informações e tente novamente"
                    btnContinuar.isEnabled = true
                    btnContinuar.text = "Continuar"
                },
                onErro = { mensagem ->
                    carregando = false
                    if (isDestroyed) return@recuperarSenhaPorMatricula
                    btnContinuar.isEnabled = true
                    btnContinuar.text = "Continuar"
                    Toast.makeText(this, mensagem, Toast.LENGTH_LONG).show()
                }
            )
        }
    }
}
