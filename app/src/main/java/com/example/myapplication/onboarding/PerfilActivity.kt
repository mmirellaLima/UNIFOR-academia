package com.example.myapplication.onboarding

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import android.widget.ImageView
import com.example.myapplication.perfil.FotoPerfilViewModel
import com.google.android.material.snackbar.Snackbar
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.ObjetivosActivity
import com.example.myapplication.ObjetivosRepository
import com.example.myapplication.R
import com.example.myapplication.navigation.*
import com.example.myapplication.progresso.ProgressoRepository

class PerfilActivity : com.example.myapplication.BaseActivity() {
    private val foto by viewModels<FotoPerfilViewModel>()
    private var mensagemFoto: Snackbar? = null
    private val escolherFoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) foto.salvar(uri)
    }

    private lateinit var layoutVazio: View
    private lateinit var layoutLista: View
    private lateinit var containerCards: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.ob_activity_perfil)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.flow_profile_root)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            findViewById<View>(R.id.ob_profile_header).setPadding(0, bars.top, 0, 0)
            insets
        }

        renderDadosPerfil()

        layoutVazio = findViewById(R.id.layout_objetivo_vazio)
        layoutLista = findViewById(R.id.layout_objetivos_lista)
        containerCards = findViewById(R.id.container_cards_objetivos)

        findViewById<View>(R.id.ob_back_button).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        findViewById<View>(R.id.ob_button_settings).setOnClickListener { AppNavigation.settings(this) }

        val openGoals = View.OnClickListener {
            startActivity(Intent(this, ObjetivosActivity::class.java))
        }
        findViewById<View>(R.id.ob_button_add_objetivo).setOnClickListener(openGoals)
        findViewById<View>(R.id.flow_all_goals).setOnClickListener(openGoals)
        findViewById<View>(R.id.btn_add_mais_objetivo).setOnClickListener(openGoals)

        listOf(R.id.ob_button_add_resultado, R.id.flow_all_results).forEach {
            findViewById<View>(it).setOnClickListener { AppNavigation.progress(this) }
        }
        listOf(R.id.ob_workout_card_thumbnail, R.id.flow_all_workouts).forEach {
            findViewById<View>(it).setOnClickListener { AppNavigation.workouts(this) }
        }
        findViewById<View>(R.id.ob_button_add_avatar).setOnClickListener {
            selecionarFoto()
        }
        findViewById<View>(R.id.ob_avatar_container).apply {
            contentDescription = getString(R.string.perfil_foto_change)
            isFocusable = true
            setOnClickListener { selecionarFoto() }
        }
        findViewById<View>(R.id.ob_button_salvar).setOnClickListener { AppNavigation.home(this) }

        LegacyNavigation.bind(this, 4)
    }

    private fun selecionarFoto() {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            Snackbar.make(findViewById(R.id.flow_profile_root), R.string.perfil_foto_login, Snackbar.LENGTH_LONG).show()
        } else if (!foto.estado.ocupado) {
            escolherFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    override fun onStart() {
        super.onStart()
        foto.observar = ::renderFoto
        renderFoto(foto.estado)
        foto.carregar()
    }

    private fun renderFoto(estado: FotoPerfilViewModel.Estado) {
        val avatar = findViewById<ImageView>(R.id.ob_profile_avatar)
        if (estado.foto == null) avatar.setImageResource(R.drawable.ob_ic_avatar_placeholder)
        else avatar.setImageDrawable(RoundedBitmapDrawableFactory.create(resources, estado.foto).apply { isCircular = true })
        findViewById<View>(R.id.ob_button_add_avatar).isEnabled = !estado.ocupado
        findViewById<View>(R.id.ob_avatar_container).apply {
            isEnabled = !estado.ocupado
            contentDescription = getString(if (estado.ocupado) R.string.perfil_foto_loading else R.string.perfil_foto_change)
        }
        findViewById<View>(R.id.ob_foto_progress).visibility = if (estado.ocupado) View.VISIBLE else View.GONE
        estado.mensagem?.let { mensagem ->
            mensagemFoto?.dismiss()
            mensagemFoto = Snackbar.make(findViewById(R.id.flow_profile_root), mensagem, Snackbar.LENGTH_LONG).apply {
                if (mensagem == R.string.perfil_foto_load_error) setAction(R.string.q2_retry) { foto.carregar() }
                show()
            }
            foto.mensagemExibida()
        }
    }

    override fun onStop() {
        foto.observar = null
        mensagemFoto?.dismiss()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        renderDadosPerfil()
        renderObjectives()
        ProgressoRepository.carregarPerfilMedidas(onSucesso = { perfil ->
            if (perfil != null && !isDestroyed) {
                val session = DemoSession(this)
                if (perfil.nome.isNotBlank()) session.salvarUsuario(perfil.nome, perfil.matricula)
                if (perfil.peso != null && perfil.peso > 0.0) session.weightDecimal = perfil.peso
                if (perfil.alturaCm != null && perfil.alturaCm > 0) session.height = perfil.alturaCm
                renderDadosPerfil()
                val resumo = ProgressoRepository.textoResumoPerfil(perfil)
                findViewById<TextView>(R.id.ob_meus_resultados_resumo).text =
                    resumo ?: getString(R.string.ob_meus_resultados_description)
            }
        })
        ObjetivosRepository.carregar { goals ->
            if (goals != null && !isDestroyed) {
                DemoSession(this).objectives = goals.toMutableSet()
                renderObjectives()
            }
        }
    }

    private fun renderDadosPerfil() {
        val session = DemoSession(this)
        findViewById<TextView>(R.id.ob_user_name).text = session.displayName
        findViewById<TextView>(R.id.ob_user_birthdate).text = session.displayRegistration
        findViewById<TextView>(R.id.ob_text_peso_value).text =
            "${ProgressoRepository.formatarDecimal(session.displayWeightDecimal)} kg"
        findViewById<TextView>(R.id.ob_text_altura_value).text = getString(
            R.string.ob_altura_selected_value, AlturaActivity.formatHeight(session.displayHeight)
        )
    }

    private fun renderObjectives() {
        val session = DemoSession(this)
        val goals = session.objectives

        if (goals.isEmpty()) {
            layoutVazio.visibility = View.VISIBLE
            layoutLista.visibility = View.GONE
        } else {
            layoutVazio.visibility = View.GONE
            layoutLista.visibility = View.VISIBLE
            containerCards.removeAllViews()

            val inflater = LayoutInflater.from(this)
            goals.forEach { goalName ->
                val card = inflater.inflate(R.layout.item_perfil_objetivo, containerCards, false)
                card.findViewById<TextView>(R.id.tv_nome_objetivo).text = goalName
                card.setOnClickListener {
                    startActivity(Intent(this, ObjetivosActivity::class.java))
                }
                containerCards.addView(card)
            }
        }
    }
}
