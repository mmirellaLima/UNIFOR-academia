package com.example.myapplication.admin

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository
import com.google.firebase.firestore.ListenerRegistration
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.ChatActivity
import com.example.myapplication.R
import com.example.myapplication.navigation.AccessRole
import com.example.myapplication.navigation.AppNavigation
import com.example.myapplication.navigation.DemoSession

class AdminAgendaActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_admin_agenda)

        DemoSession(this).enterDemo(AccessRole.ADMIN)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val root = findViewById<View>(R.id.feed_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)

        findViewById<View>(R.id.back_button).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Aulas de hoje e de amanhã vindas do Firestore (RF09)
        findViewById<View>(R.id.agenda_add_today)?.setOnClickListener { abrirPainel(AdminActivityDialog.novaAula(AulasRepository.dia(0), alturaNavegacao())) }
        findViewById<View>(R.id.agenda_add_tomorrow)?.setOnClickListener { abrirPainel(AdminActivityDialog.novaAula(AulasRepository.dia(1), alturaNavegacao())) }

        com.example.myapplication.navigation.FontAccessibility.bind(this, R.id.accessibility_action)

        setupBottomNavigation()
    }

    private var escuta: ListenerRegistration? = null

    override fun onStart() {
        super.onStart()
        val hoje = AulasRepository.dia(0)
        val amanha = AulasRepository.dia(1)
        escuta = AulasRepository.observar(listOf(hoje, amanha), onMudou = { aulas ->
            mostrar(R.id.agenda_today_list, R.id.agenda_today_empty, aulas.filter { it.data == hoje })
            mostrar(R.id.agenda_tomorrow_list, R.id.agenda_tomorrow_empty, aulas.filter { it.data == amanha })
        }, onErro = { mensagem ->
            listOf(R.id.agenda_today_empty, R.id.agenda_tomorrow_empty).forEach {
                findViewById<TextView>(it).apply { visibility = View.VISIBLE; text = mensagem }
            }
        })
    }

    override fun onStop() {
        escuta?.remove()
        escuta = null
        super.onStop()
    }

    private fun mostrar(listaId: Int, vazioId: Int, aulas: List<Aula>) {
        AulasAdminUi.preencher(this, findViewById(listaId), findViewById(vazioId), aulas) { aula ->
            abrirPainel(AdminActivityDialog.paraAula(aula, alturaNavegacao()))
        }
    }

    private fun alturaNavegacao() = findViewById<View>(R.id.bottom_navigation)?.height ?: 0

    private fun abrirPainel(painel: AdminActivityDialog) {
        if (supportFragmentManager.findFragmentByTag(AdminActivityDialog.TAG) != null) return
        painel.show(supportFragmentManager, AdminActivityDialog.TAG)
    }

    private fun setupBottomNavigation() {
        val nav = findViewById<View>(R.id.bottom_navigation) ?: return

        // Unhighlight home tab
        val homeNav = nav.findViewById<ViewGroup>(R.id.admin_nav_home)
        (homeNav?.getChildAt(0) as? ImageView)?.setColorFilter(ContextCompat.getColor(this, R.color.admin_text))
        (homeNav?.getChildAt(1) as? TextView)?.setTextColor(ContextCompat.getColor(this, R.color.admin_text))

        // Highlight agenda tab
        val agendaNav = nav.findViewById<ViewGroup>(R.id.admin_nav_agenda)
        (agendaNav?.getChildAt(0) as? ImageView)?.setColorFilter(ContextCompat.getColor(this, R.color.admin_navigation_active))
        (agendaNav?.getChildAt(1) as? TextView)?.setTextColor(ContextCompat.getColor(this, R.color.admin_navigation_active))

        homeNav?.setOnClickListener {
            startActivity(Intent(this, FeedAdministradorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        nav.findViewById<View>(R.id.admin_nav_chat)?.setOnClickListener {
            AppNavigation.chat(this)
        }
        nav.findViewById<View>(R.id.admin_nav_training)?.setOnClickListener {
            startActivity(Intent(this, AdminWorkoutsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        nav.findViewById<View>(R.id.admin_nav_profile)?.setOnClickListener {
            startActivity(Intent(this, AdminPerfilActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    private fun resizeText(view: View, factor: Float) {
        if (view is TextView) {
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, view.textSize * factor)
        } else if (view is ViewGroup) {
            for (index in 0 until view.childCount) resizeText(view.getChildAt(index), factor)
        }
    }
}
