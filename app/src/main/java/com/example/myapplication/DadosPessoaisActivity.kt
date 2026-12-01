package com.example.myapplication

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.myapplication.auth.AuthRepository
import com.example.myapplication.navigation.AppNavigation
import com.example.myapplication.navigation.DemoSession
import com.example.myapplication.perfil.FotoPerfilRepository
import com.google.firebase.auth.FirebaseAuth

class DadosPessoaisActivity : BaseActivity() {

    private lateinit var tvNome: TextView
    private lateinit var tvEmail: TextView
    private lateinit var imgAvatar: ImageView
    private val fotoRepo = FotoPerfilRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_dados_pessoais)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.dadosPessoais)) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }

        tvNome = findViewById(R.id.tvNome)
        tvEmail = findViewById(R.id.tvEmail)
        imgAvatar = findViewById(R.id.imgAvatar)

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }
        findViewById<View>(R.id.btnVerPerfil).setOnClickListener { AppNavigation.profile(this) }
        findViewById<View>(R.id.btnEditarEmail).setOnClickListener {
            startActivity(Intent(this, EditarEmailActivity::class.java))
        }
        findViewById<View>(R.id.btnAlterarSenha).setOnClickListener {
            startActivity(Intent(this, AlterarSenhaActivity::class.java))
        }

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
        carregarConta()
        carregarAvatar()
    }

    private fun carregarConta() {
        val sessao = DemoSession(this)
        tvNome.text = sessao.displayName
        AuthRepository.emailAtual()?.takeIf { it.isNotBlank() }?.let { tvEmail.text = it }

        AuthRepository.carregarDadosConta(
            onSucesso = { perfil ->
                if (isDestroyed || perfil == null) return@carregarDadosConta
                if (perfil.nome.isNotBlank()) {
                    tvNome.text = perfil.nome
                    sessao.salvarUsuario(perfil.nome, perfil.matricula.ifBlank { sessao.usuarioMatricula })
                }
                if (perfil.email.isNotBlank()) {
                    tvEmail.text = perfil.email
                }
            }
        )
    }

    private fun carregarAvatar() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        fotoRepo.carregar(uid).addOnSuccessListener { bytes ->
            if (isDestroyed || bytes == null) return@addOnSuccessListener
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@addOnSuccessListener
            val circular = RoundedBitmapDrawableFactory.create(resources, bitmap).apply {
                isCircular = true
            }
            imgAvatar.imageTintList = null
            imgAvatar.setPadding(0, 0, 0, 0)
            imgAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
            imgAvatar.setImageDrawable(circular)
        }
    }
}
