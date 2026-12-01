package com.example.myapplication.admin

import com.example.myapplication.R

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.ArrayRes
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.appcompat.widget.ListPopupWindow
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import android.widget.Toast
import com.example.myapplication.aulas.Aula
import com.example.myapplication.aulas.AulasRepository

/** Compact activity panels, anchored in the same positions as the reference images. */
class AdminActivityDialog : AppCompatDialogFragment() {
    private var panel: View? = null
    private var selector: ListPopupWindow? = null
    private val createMode get() = arguments?.getBoolean(ARG_CREATE) == true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.admin_dialog_activity, container, false).also { panel = it }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.clipToOutline = true
        val sample = AdminActivityPreview.entries.firstOrNull {
            it.name == arguments?.getString(ARG_PREVIEW)
        } ?: AdminActivityPreview.FUNCTIONAL
        val title = view.findViewById<EditText>(R.id.admin_title)
        val displayTitle = view.findViewById<TextView>(R.id.admin_activity_title)
        val time = view.findViewById<TextView>(R.id.admin_time)
        val teacher = view.findViewById<TextView>(R.id.admin_teacher)
        val capacity = view.findViewById<TextView>(R.id.admin_capacity)
        val teacherSelector = view.findViewById<TextView>(R.id.admin_teacher_selector)
        val capacitySelector = view.findViewById<TextView>(R.id.admin_capacity_selector)
        val statusSelector = view.findViewById<TextView>(R.id.admin_status_selector)
        view.findViewById<TextView>(R.id.admin_heading).setText(
            if (createMode) R.string.admin_add_activity_heading else R.string.admin_next_activity
        )
        title.isVisible = createMode
        displayTitle.isVisible = !createMode
        (time.layoutParams as ConstraintLayout.LayoutParams).apply {
            startToEnd = if (createMode) R.id.admin_title else R.id.admin_activity_title
        }
        displayTitle.setText(sample.title)
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.admin_ic_edit, 0)
        time.setText(if (createMode) R.string.admin_time else sample.time)
        val stats = view.findViewById<View>(R.id.admin_stats)
        stats.findViewById<TextView>(R.id.admin_students).setText(if (createMode) R.string.admin_placeholder else sample.students)
        stats.findViewById<TextView>(R.id.admin_duration).setText(if (createMode) R.string.admin_placeholder else R.string.admin_one_hour)
        stats.findViewById<TextView>(R.id.admin_room).setText(if (createMode) R.string.admin_placeholder else sample.room)
        teacher.setText(sample.teacher)
        teacher.isVisible = !createMode
        capacity.setText(sample.capacity)
        capacity.isVisible = !createMode
        capacitySelector.isVisible = createMode
        teacherSelector.setText(if (createMode) R.string.admin_add_teacher else R.string.admin_substitute_teacher)
        // Aula real do Firestore (RF09): preenche o painel com os dados dela
        val aulaId = arguments?.getString(ARG_AULA_ID)
        if (!createMode && aulaId != null) {
            val args = requireArguments()
            displayTitle.text = args.getString(ARG_NOME)
            time.text = args.getString(ARG_HORARIO)
            val vagas = args.getInt(ARG_VAGAS)
            val inscritos = args.getInt(ARG_INSCRITOS)
            val minutos = args.getInt(ARG_MINUTOS, 60)
            stats.findViewById<TextView>(R.id.admin_students).text = inscritos.toString()
            stats.findViewById<TextView>(R.id.admin_duration).text = Aula.formatarDuracao(minutos)
            stats.findViewById<TextView>(R.id.admin_room).text = args.getString(ARG_SALA).orEmpty().ifBlank { "--" }
            teacher.text = args.getString(ARG_PROFESSOR)
            capacity.text = "$inscritos / $vagas Vagas Preenchidas"
            statusSelector.text = args.getString(ARG_STATUS) ?: Aula.STATUS_AGENDADA
        }
        val cancel = view.findViewById<TextView>(R.id.admin_cancel)
        cancel.setText(if (createMode) R.string.admin_cancel else R.string.admin_cancel_activity)
        cancel.setOnClickListener {
            if (createMode || aulaId == null) dismiss() else confirmarExclusao(aulaId)
        }
        val primary = view.findViewById<TextView>(R.id.admin_primary_action)
        primary.setText(if (createMode) R.string.admin_add_activity else R.string.admin_collapse_activity)
        primary.setOnClickListener {
            if (createMode && arguments?.getString(ARG_DATA) != null) salvarNovaAula(title, time, teacherSelector, capacitySelector, primary)
            else dismiss()
        }
        teacherSelector.setOnClickListener {
            showSelector(teacherSelector, R.array.admin_teachers) { professor ->
                if (aulaId != null && !createMode) {
                    teacher.text = professor
                    atualizar(aulaId, mapOf("professor" to professor), "Professor alterado para $professor")
                }
            }
        }
        capacitySelector.setOnClickListener { showSelector(capacitySelector, R.array.admin_capacities) }
        statusSelector.setOnClickListener {
            showSelector(statusSelector, R.array.admin_statuses) { status ->
                if (aulaId != null && !createMode) atualizar(aulaId, mapOf("status" to status), "Status: $status")
            }
        }
        if (createMode) {
            time.isClickable = true
            time.isFocusable = true
            time.setOnClickListener { showSelector(time, R.array.admin_times) }
        }
        savedInstanceState?.let { state ->
            for (id in SELECTOR_IDS) {
                val field = view.findViewById<TextView>(id)
                field.text = state.getCharSequence(id.toString(), field.text)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val window = dialog?.window ?: return
        val view = panel ?: return
        val metrics = resources.displayMetrics
        val bars = ViewCompat.getRootWindowInsets(requireActivity().window.decorView)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val gutter = resources.getDimensionPixelSize(R.dimen.admin_gutter)
        val width = minOf(metrics.widthPixels - (bars?.left ?: 0) - (bars?.right ?: 0) - gutter * 2, dp(480))
        val navigation = arguments?.getInt(ARG_NAVIGATION) ?: dp(56)
        val anchor = arguments?.getInt(ARG_ANCHOR, -1) ?: -1
        val top = if (!createMode && anchor >= 0) (anchor - (bars?.top ?: 0)).coerceAtLeast(0) else 0
        val height = metrics.heightPixels - (bars?.top ?: 0) - (bars?.bottom ?: 0) - navigation - top - dp(8)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        window.setDimAmount(0.6f)
        window.setLayout(width, minOf(view.measuredHeight, height.coerceAtLeast(dp(120))))
        window.attributes = window.attributes.apply {
            gravity = when {
                createMode -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                anchor >= 0 -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                else -> Gravity.CENTER
            }
            y = if (createMode) navigation + dp(8) else top
            windowAnimations = R.style.AdminPanelAnimation
        }
    }

    private fun salvarNovaAula(title: EditText, time: TextView, teacher: TextView, capacity: TextView, botao: TextView) {
        val nome = title.text.toString().trim()
        val horario = time.text.toString()
        val professor = teacher.text.toString()
        val vagas = capacity.text.toString().trim().toIntOrNull()
        val erro = when {
            nome.isEmpty() -> "Digite o nome da atividade."
            horario !in resources.getStringArray(R.array.admin_times) -> "Escolha o horário."
            professor !in resources.getStringArray(R.array.admin_teachers) -> "Escolha o professor."
            vagas == null -> "Escolha o número de vagas."
            else -> null
        }
        if (erro != null) {
            Toast.makeText(requireContext(), erro, Toast.LENGTH_SHORT).show()
            return
        }
        botao.isEnabled = false
        val contexto = requireContext().applicationContext
        AulasRepository.criar(nome, professor, "", requireArguments().getString(ARG_DATA)!!, horario, vagas!!,
            onSucesso = {
                Toast.makeText(contexto, "Aula \"$nome\" criada", Toast.LENGTH_SHORT).show()
                if (isAdded) dismissAllowingStateLoss()
            },
            onErro = { mensagem ->
                botao.isEnabled = true
                Toast.makeText(contexto, mensagem, Toast.LENGTH_LONG).show()
            })
    }

    private fun atualizar(aulaId: String, campos: Map<String, Any>, sucesso: String) {
        AulasRepository.atualizar(aulaId, campos,
            onSucesso = { context?.let { Toast.makeText(it, sucesso, Toast.LENGTH_SHORT).show() } },
            onErro = { mensagem -> context?.let { Toast.makeText(it, mensagem, Toast.LENGTH_LONG).show() } })
    }

    private fun confirmarExclusao(aulaId: String) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Cancelar atividade?")
            .setMessage("A aula será removida da agenda e os alunos inscritos perdem a vaga. Isso não pode ser desfeito.")
            .setNegativeButton("Voltar", null)
            .setPositiveButton("Cancelar atividade") { _, _ ->
                val contexto = requireContext().applicationContext
                AulasRepository.excluir(aulaId,
                    onSucesso = {
                        Toast.makeText(contexto, "Atividade cancelada", Toast.LENGTH_SHORT).show()
                        if (isAdded) dismissAllowingStateLoss()
                    },
                    onErro = { mensagem -> Toast.makeText(contexto, mensagem, Toast.LENGTH_LONG).show() })
            }
            .show()
    }

    private fun showSelector(anchor: TextView, @ArrayRes choices: Int, calendar: Boolean = false, onEscolha: ((String) -> Unit)? = null) {
        selector?.dismiss()
        val options = resources.getStringArray(choices)
        selector = ListPopupWindow(requireContext()).apply {
            setAdapter(ArrayAdapter(requireContext(), R.layout.admin_popup_item, options))
            anchorView = anchor
            width = maxOf(anchor.width, dp(120))
            isModal = true
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            setBackgroundDrawable(ContextCompat.getDrawable(requireContext(), R.drawable.admin_popup_background))
            setOnItemClickListener { _, _, position, _ ->
                anchor.text = options[position]
                dismiss()
                onEscolha?.invoke(options[position])
                if (calendar && childFragmentManager.findFragmentByTag(AdminCalendarDialog.TAG) == null) {
                    AdminCalendarDialog().show(childFragmentManager, AdminCalendarDialog.TAG)
                }
            }
            show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        panel?.let { root ->
            for (id in SELECTOR_IDS) outState.putCharSequence(id.toString(), root.findViewById<TextView>(id).text)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        selector?.dismiss()
        selector = null
        panel = null
        super.onDestroyView()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        internal const val TAG = "admin_activity_panel"
        private const val ARG_CREATE = "create"
        private const val ARG_PREVIEW = "preview"
        private const val ARG_ANCHOR = "anchor"
        private const val ARG_NAVIGATION = "navigation"
        private val SELECTOR_IDS = intArrayOf(R.id.admin_teacher_selector, R.id.admin_capacity_selector, R.id.admin_status_selector, R.id.admin_time)

        private const val ARG_AULA_ID = "aula_id"
        private const val ARG_NOME = "nome"
        private const val ARG_HORARIO = "horario"
        private const val ARG_PROFESSOR = "professor"
        private const val ARG_SALA = "sala"
        private const val ARG_VAGAS = "vagas"
        private const val ARG_INSCRITOS = "inscritos"
        private const val ARG_MINUTOS = "minutos"
        private const val ARG_STATUS = "status"
        private const val ARG_DATA = "data"

        /** Painel de uma aula que já existe no Firestore. */
        internal fun paraAula(aula: Aula, navigation: Int) =
            newInstance(AdminActivityPreview.FUNCTIONAL, false, -1, navigation).apply {
                requireArguments().apply {
                    putString(ARG_AULA_ID, aula.id)
                    putString(ARG_NOME, aula.nome)
                    putString(ARG_HORARIO, aula.horario)
                    putString(ARG_PROFESSOR, aula.professor)
                    putString(ARG_SALA, aula.sala)
                    putInt(ARG_VAGAS, aula.vagas)
                    putInt(ARG_INSCRITOS, aula.inscritos.size)
                    putInt(ARG_MINUTOS, aula.minutos)
                    putString(ARG_STATUS, aula.status)
                }
            }

        /** Painel para criar uma aula na data dada (yyyy-MM-dd). */
        internal fun novaAula(data: String, navigation: Int) =
            newInstance(AdminActivityPreview.FUNCTIONAL, true, -1, navigation).apply {
                requireArguments().putString(ARG_DATA, data)
            }

        internal fun newInstance(sample: AdminActivityPreview, create: Boolean, anchor: Int, navigation: Int) =
            AdminActivityDialog().apply {
                arguments = Bundle().apply {
                    putBoolean(ARG_CREATE, create)
                    putString(ARG_PREVIEW, sample.name)
                    putInt(ARG_ANCHOR, anchor)
                    putInt(ARG_NAVIGATION, navigation)
                }
            }
    }
}
