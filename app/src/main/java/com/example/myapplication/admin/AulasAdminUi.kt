package com.example.myapplication.admin

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.myapplication.R
import com.example.myapplication.aulas.Aula

/** Desenha as aulas do Firestore como linhas da agenda (admin_today_activity.xml), na home e na agenda do admin. */
internal object AulasAdminUi {
    fun preencher(
        activity: Activity,
        lista: LinearLayout,
        vazio: TextView,
        aulas: List<Aula>,
        onClique: (Aula) -> Unit
    ) {
        lista.removeAllViews()
        aulas.forEach { aula ->
            val linha = activity.layoutInflater.inflate(R.layout.admin_today_activity, lista, false)
            (linha.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin =
                activity.resources.getDimensionPixelSize(R.dimen.admin_activity_gap)
            linha.findViewById<ImageView>(R.id.admin_icon)?.setImageResource(aula.icone)
            linha.findViewById<TextView>(R.id.admin_title)?.text =
                if (aula.status == Aula.STATUS_CANCELADA) "${aula.nome} (cancelada)" else aula.nome
            linha.findViewById<TextView>(R.id.admin_time)?.text = aula.horario
            linha.findViewById<TextView>(R.id.admin_students)?.text = "${aula.inscritos.size}/${aula.vagas}"
            linha.contentDescription = activity.getString(R.string.admin_open_activity, aula.nome)
            linha.setOnClickListener { onClique(aula) }
            lista.addView(linha)
        }
        vazio.visibility = if (aulas.isEmpty()) View.VISIBLE else View.GONE
        vazio.text = "Nenhuma aula marcada."
    }
}
