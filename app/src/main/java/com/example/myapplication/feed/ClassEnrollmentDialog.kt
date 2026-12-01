package com.example.myapplication.feed

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import com.example.myapplication.R

class ClassEnrollmentDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        val aulaId = args.getString(ARG_ID)!!
        val leaving = args.getBoolean(ARG_SAINDO)
        val content = requireActivity().layoutInflater.inflate(R.layout.feed_enrollment_dialog, null)
        content.findViewById<android.widget.ImageView>(R.id.feed_enrollment_photo).setImageResource(args.getInt(ARG_FOTO))
        content.findViewById<TextView>(R.id.feed_enrollment_class).text = args.getString(ARG_NOME)
        content.findViewById<TextView>(R.id.feed_enrollment_teacher).text = args.getString(ARG_PROFESSOR)
        content.findViewById<TextView>(R.id.feed_enrollment_time).text = args.getString(ARG_HORARIO)
        content.findViewById<TextView>(R.id.feed_enrollment_title)
            .setText(if (leaving) R.string.feed_confirm_leave else R.string.feed_confirm_enrollment)
        val confirm = content.findViewById<androidx.appcompat.widget.AppCompatButton>(R.id.feed_enrollment_confirm)
        confirm.setText(if (leaving) R.string.feed_leave else R.string.feed_confirm)
        confirm.backgroundTintList = android.content.res.ColorStateList.valueOf(
            Color.parseColor(if (leaving) "#B93630" else "#3E46F4"))
        content.findViewById<View>(R.id.feed_enrollment_check).visibility = if (leaving) View.VISIBLE else View.GONE
        val scale = com.example.myapplication.AcessibilidadePrefs.getEscala(requireContext())
        scaleText(content, scale)
        content.findViewById<View>(R.id.feed_enrollment_cancel).setOnClickListener { dismiss() }
        confirm.setOnClickListener { button ->
            button.isEnabled = false
            val contexto = requireContext().applicationContext
            val aoTerminar = {
                Toast.makeText(contexto, if (leaving) R.string.feed_leave_success else R.string.feed_enrollment_success, Toast.LENGTH_SHORT).show()
                dismissAllowingStateLoss()
            }
            val aoFalhar = { mensagem: String ->
                button.isEnabled = true
                Toast.makeText(contexto, mensagem, Toast.LENGTH_LONG).show()
            }
            // RF09: inscrever ocupa uma vaga; sair devolve a vaga. O feed se atualiza sozinho.
            if (leaving) com.example.myapplication.aulas.AulasRepository.cancelarInscricao(aulaId, aoTerminar, aoFalhar)
            else com.example.myapplication.aulas.AulasRepository.inscrever(aulaId, aoTerminar, aoFalhar)
        }
        return AlertDialog.Builder(requireContext()).setView(content).create().apply {
            setCanceledOnTouchOutside(true)
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val density = resources.displayMetrics.density
            val available = requireActivity().findViewById<View>(R.id.feed_root).let {
                it.width - it.paddingLeft - it.paddingRight
            }
            setLayout(minOf((340 * density).toInt(), available - (32 * density).toInt()),
                ViewGroup.LayoutParams.WRAP_CONTENT)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.65f)
        }
    }

    private fun scaleText(view: View, scale: Float) {
        if (view is TextView) view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, view.textSize * scale)
        if (view is ViewGroup) for (index in 0 until view.childCount) scaleText(view.getChildAt(index), scale)
    }

    companion object {
        const val TAG = "feed_class_enrollment"
        private const val ARG_ID = "aula_id"
        private const val ARG_NOME = "nome"
        private const val ARG_PROFESSOR = "professor"
        private const val ARG_HORARIO = "horario"
        private const val ARG_FOTO = "foto"
        private const val ARG_SAINDO = "saindo"

        fun paraAula(aula: com.example.myapplication.aulas.Aula, saindo: Boolean) = ClassEnrollmentDialog().apply {
            arguments = Bundle().apply {
                putString(ARG_ID, aula.id)
                putString(ARG_NOME, aula.nome)
                putString(ARG_PROFESSOR, aula.professor)
                putString(ARG_HORARIO, aula.horario)
                putInt(ARG_FOTO, aula.foto)
                putBoolean(ARG_SAINDO, saindo)
            }
        }
    }
}
