package com.example.myapplication.admin

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.R
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository
import com.example.myapplication.auth.AuthRepository
import com.example.myapplication.auth.PerfilUsuario
import com.example.myapplication.navigation.AppNavigation
import com.example.myapplication.navigation.DemoSession
import com.example.myapplication.perfil.AvatarUi
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class AdminPerfilActivity : AppCompatActivity() {

    private var escutaAulas: ListenerRegistration? = null
    private var aulasAtuais: List<Aula> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.admin_activity_perfil)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.admin_profile_root)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            findViewById<View>(R.id.admin_profile_header).setPadding(0, bars.top, 0, 0)
            insets
        }

        findViewById<View>(R.id.admin_back_button).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        findViewById<View>(R.id.admin_button_settings).setOnClickListener {
            AppNavigation.confirmLogout(this)
        }

        findViewById<View>(R.id.admin_button_salvar).setOnClickListener {
            AppNavigation.home(this)
        }

        findViewById<View>(R.id.admin_ver_todas_atividades).setOnClickListener {
            startActivity(Intent(this, AdminAgendaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }

        listOf(R.id.admin_ver_todos_alunos, R.id.admin_card_gestao_alunos).forEach {
            findViewById<View>(it).setOnClickListener {
                startActivity(Intent(this, AdminWorkoutsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
        }

        setupBottomNavigation()
    }

    override fun onStart() {
        super.onStart()
        carregarPerfilAdmin()
        carregarContagemAlunos()
        val hoje = AulasRepository.dia(0)
        escutaAulas = AulasRepository.observar(
            datas = listOf(hoje, AulasRepository.dia(1)),
            onMudou = { aulas ->
                if (!isDestroyed) atualizarAulas(aulas, hoje)
            },
            onErro = {}
        )
    }

    override fun onStop() {
        escutaAulas?.remove()
        escutaAulas = null
        super.onStop()
    }

    private fun carregarPerfilAdmin() {
        val sessao = DemoSession(this)
        val tvNome = findViewById<TextView>(R.id.admin_user_name)
        tvNome.text = sessao.displayName
        AvatarUi.carregar(this, findViewById(R.id.admin_profile_avatar))

        AuthRepository.carregarDadosConta(
            onSucesso = { perfil ->
                if (isDestroyed || perfil == null || perfil.nome.isBlank()) return@carregarDadosConta
                sessao.salvarUsuario(perfil.nome, perfil.matricula.ifBlank { sessao.usuarioMatricula })
                tvNome.text = perfil.nome
            }
        )
    }

    private fun carregarContagemAlunos() {
        FirebaseFirestore.getInstance().collection("users")
            .whereEqualTo("papel", PerfilUsuario.PAPEL_ALUNO)
            .get()
            .addOnSuccessListener { snap ->
                if (isDestroyed) return@addOnSuccessListener
                val total = snap.size()
                val textoCurto = if (total == 1) "1 Matriculado" else "$total Matriculados"
                val textoLongo = if (total == 1) "1 aluno em acompanhamento regular"
                else "$total alunos em acompanhamento regular"
                findViewById<TextView>(R.id.admin_stat_alunos).text = textoCurto
                findViewById<TextView>(R.id.admin_gestao_titulo).text = textoLongo
            }
    }

    private fun atualizarAulas(aulas: List<Aula>, hoje: String) {
        val ativas = aulas.filter { it.status != Aula.STATUS_CANCELADA }
        aulasAtuais = ativas
        val hojeQtd = ativas.count { it.data == hoje }
        findViewById<TextView>(R.id.admin_stat_aulas).text =
            if (hojeQtd == 1) "1 Atividade" else "$hojeQtd Atividades"

        val card1 = findViewById<View>(R.id.admin_card_atividade_funcional)
        val card2 = findViewById<View>(R.id.admin_card_atividade_yoga)

        val primeira = ativas.getOrNull(0)
        if (primeira == null) {
            card1.visibility = View.VISIBLE
            findViewById<TextView>(R.id.admin_card_1_titulo).text = "Nenhuma aula agendada"
            findViewById<TextView>(R.id.admin_card_1_subtitulo).text = "Toque para abrir a agenda"
            card1.setOnClickListener {
                startActivity(Intent(this, AdminAgendaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
            card2.visibility = View.GONE
            return
        }

        preencherCard(
            card = card1,
            tituloId = R.id.admin_card_1_titulo,
            subtituloId = R.id.admin_card_1_subtitulo,
            aula = primeira,
            hoje = hoje
        )

        val segunda = ativas.getOrNull(1)
        if (segunda == null) {
            card2.visibility = View.GONE
        } else {
            card2.visibility = View.VISIBLE
            preencherCard(
                card = card2,
                tituloId = R.id.admin_card_2_titulo,
                subtituloId = R.id.admin_card_2_subtitulo,
                aula = segunda,
                hoje = hoje
            )
        }
    }

    private fun preencherCard(card: View, tituloId: Int, subtituloId: Int, aula: Aula, hoje: String) {
        val prefixoDia = if (aula.data == hoje) "" else "Amanhã • "
        findViewById<TextView>(tituloId).text = "${aula.nome} • $prefixoDia${aula.horario}"
        val alunos = aula.inscritos.size
        val sufixoAlunos = if (alunos == 1) "1 Aluno matriculado" else "$alunos Alunos matriculados"
        findViewById<TextView>(subtituloId).text = "Sala ${aula.sala} • $sufixoAlunos"
        card.setOnClickListener {
            if (supportFragmentManager.findFragmentByTag(AdminActivityDialog.TAG) == null) {
                AdminActivityDialog.paraAula(aula, 0).show(supportFragmentManager, AdminActivityDialog.TAG)
            }
        }
    }

    private fun setupBottomNavigation() {
        val homeNav = findViewById<ViewGroup>(R.id.admin_nav_home)
        (homeNav.getChildAt(0) as? ImageView)?.setColorFilter(ContextCompat.getColor(this, R.color.admin_text))
        (homeNav.getChildAt(1) as? TextView)?.setTextColor(ContextCompat.getColor(this, R.color.admin_text))

        val profileNav = findViewById<ViewGroup>(R.id.admin_nav_profile)
        (profileNav.getChildAt(0) as? ImageView)?.setColorFilter(ContextCompat.getColor(this, R.color.admin_navigation_active))
        (profileNav.getChildAt(1) as? TextView)?.setTextColor(ContextCompat.getColor(this, R.color.admin_navigation_active))

        findViewById<View>(R.id.admin_nav_home).setOnClickListener {
            startActivity(Intent(this, FeedAdministradorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        findViewById<View>(R.id.admin_nav_agenda).setOnClickListener {
            startActivity(Intent(this, AdminAgendaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        findViewById<View>(R.id.admin_nav_chat).setOnClickListener {
            AppNavigation.chat(this)
        }
        findViewById<View>(R.id.admin_nav_training).setOnClickListener {
            startActivity(Intent(this, AdminWorkoutsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }
}
