package com.example.myapplication.admin

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository
import com.google.firebase.firestore.ListenerRegistration
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.R
import com.example.myapplication.navigation.*

/** Presentation of the administrator feed and its prototype transitions. */
class FeedAdministradorActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.admin_activity_feed)

        // Ensure session knows user is in Administrator mode
        DemoSession(this).enterDemo(AccessRole.ADMIN)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val root = findViewById<View>(R.id.admin_feed_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
        findViewById<View>(R.id.admin_back_button).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        // Aulas de hoje vindas do Firestore (RF09): próxima atividade, contadores e lista
        findViewById<View>(R.id.admin_add_activity).setOnClickListener {
            abrirPainel(AdminActivityDialog.novaAula(AulasRepository.dia(0), alturaNavegacao()))
        }
        findViewById<View>(R.id.admin_nav_home).setOnClickListener {
            findViewById<androidx.core.widget.NestedScrollView>(R.id.admin_feed_scroll).smoothScrollTo(0, 0)
        }
        findViewById<View>(R.id.admin_nav_chat).setOnClickListener { AppNavigation.chat(this) }
        findViewById<View>(R.id.admin_nav_training).setOnClickListener {
            startActivity(Intent(this, AdminWorkoutsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        findViewById<View>(R.id.admin_nav_profile).setOnClickListener {
            startActivity(Intent(this, AdminPerfilActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        findViewById<View>(R.id.admin_nav_agenda).setOnClickListener {
            startActivity(Intent(this, AdminAgendaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        com.example.myapplication.navigation.FontAccessibility.bind(this, R.id.admin_accessibility_badge)
        AppNavigation.dashboardBack(this)
    }

    private var escuta: ListenerRegistration? = null

    override fun onStart() {
        super.onStart()
        escuta = AulasRepository.observar(listOf(AulasRepository.dia(0)), onMudou = { aulas ->
            mostrarHoje(aulas)
        }, onErro = { mensagem ->
            findViewById<TextView>(R.id.admin_home_today_empty).apply { visibility = View.VISIBLE; text = mensagem }
        })
    }

    override fun onStop() {
        escuta?.remove()
        escuta = null
        super.onStop()
    }

    private fun mostrarHoje(aulas: List<Aula>) {
        val ativas = aulas.filter { it.status != Aula.STATUS_CANCELADA }
        findViewById<TextView>(R.id.admin_home_count).text = ativas.size.toString()
        findViewById<TextView>(R.id.admin_home_minutes).text = ativas.sumOf { it.minutos }.toString()
        AulasAdminUi.preencher(this, findViewById(R.id.admin_home_today_list), findViewById(R.id.admin_home_today_empty), aulas) { aula ->
            abrirPainel(AdminActivityDialog.paraAula(aula, alturaNavegacao()))
        }

        // Próxima atividade: a primeira de hoje que ainda não começou (ou a última do dia)
        val agora = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val proxima = ativas.firstOrNull { it.horaInicio >= agora } ?: ativas.lastOrNull()
        val card = findViewById<View>(R.id.admin_next_activity)
        val stats = card.findViewById<View>(R.id.admin_stats)
        val ver = card.findViewById<View>(R.id.admin_view_activity)
        if (proxima == null) {
            card.findViewById<TextView>(R.id.admin_next_activity_title).text = "Nenhuma aula hoje"
            card.findViewById<TextView>(R.id.admin_time).text = ""
            stats.visibility = View.GONE
            ver.visibility = View.GONE
        } else {
            card.findViewById<TextView>(R.id.admin_next_activity_title).text = proxima.nome
            card.findViewById<TextView>(R.id.admin_time).text = proxima.horario
            stats.visibility = View.VISIBLE
            stats.findViewById<TextView>(R.id.admin_students).text = "${proxima.inscritos.size}/${proxima.vagas}"
            stats.findViewById<TextView>(R.id.admin_duration).text =
                if (proxima.minutos == 60) "1 hora" else "${proxima.minutos / 60} horas"
            stats.findViewById<TextView>(R.id.admin_room).text = proxima.sala.ifBlank { "--" }
            ver.visibility = View.VISIBLE
            ver.setOnClickListener { abrirPainel(AdminActivityDialog.paraAula(proxima, alturaNavegacao())) }
        }
    }

    private fun alturaNavegacao() = findViewById<View>(R.id.admin_bottom_navigation)?.height ?: 0

    private fun abrirPainel(painel: AdminActivityDialog) {
        if (supportFragmentManager.findFragmentByTag(AdminActivityDialog.TAG) != null) return
        painel.show(supportFragmentManager, AdminActivityDialog.TAG)
    }
}
