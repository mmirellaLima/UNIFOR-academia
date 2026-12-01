package com.example.myapplication.questionario2

import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.myapplication.R
import com.example.myapplication.navigation.*
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException

abstract class CadastroActivity : com.example.myapplication.BaseActivity() {
    protected abstract val screenLayout: Int
    protected open val optionIds = emptyList<Int>()
    protected open val answerInputId: Int? = null
    protected open val answerError = R.string.q2_inactivity_error
    protected open val singleSelection = false
    protected open val selectionError = R.string.q2_select_source
    protected open val otherError = R.string.q2_describe_source
    protected abstract fun onAnswerConfirmed()
    protected open fun onRemoteAnswerRestored() = Unit
    protected val reviewing get() = intent.getBooleanExtra(AppNavigation.EXTRA_RETAKE, false)

    protected fun abrirEtapa(destination: Class<*>) {
        startActivity(android.content.Intent(this, destination)
            .putExtra(AppNavigation.EXTRA_RETAKE, reviewing))
    }

    private val repository by lazy { Questionario2Repository() }
    private var uid: String? = null
    private var ready = false
    private var busy = false
    private var generation = 0
    private var baseline: RespostaQuestionario2? = null
    private var originalNextText: CharSequence = ""
    private val handler = Handler(Looper.getMainLooper())
    private val enabledBeforeLoading = mutableMapOf<View, Boolean>()
    private var message: Snackbar? = null
    private val root get() = findViewById<ViewGroup>(R.id.q2_main)
    private val next get() = findViewById<TextView>(R.id.q2_next_button)
    private val draft get() = getSharedPreferences("questionario2_${uid ?: "sem_login"}_${Questionario2Form.etapa(this)?.chave ?: "conclusao"}", MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uid = FirebaseAuth.getInstance().currentUser?.uid
        enableEdgeToEdge()
        setContentView(screenLayout)
        originalNextText = next.text
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            insets
        }
        findViewById<View>(R.id.q2_back_button).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        if (savedInstanceState == null && uid != null) restoreDraft(root)
        val other = findViewById<CheckBox?>(R.id.q2_option_other)
        val input = findViewById<EditText?>(R.id.q2_other_input)
        input?.isEnabled = other?.isChecked == true
        other?.setOnCheckedChangeListener { _, checked ->
            input?.isEnabled = checked
            if (checked) input?.requestFocus() else input?.clearFocus()
        }
        if (singleSelection) optionIds.forEach { id ->
            findViewById<CheckBox>(id).setOnCheckedChangeListener { _, checked ->
                if (checked) optionIds.filter { it != id }.forEach { findViewById<CheckBox>(it).isChecked = false }
            }
        }
        next.setOnClickListener { if (ready && !busy && validateAnswer()) enviarResposta() }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        carregarResposta(preserveInstance = savedInstanceState != null)
    }

    protected open fun validateAnswer(): Boolean {
        val input = answerInputId?.let { findViewById<EditText>(it) }
        val other = findViewById<CheckBox?>(R.id.q2_option_other)
        val otherInput = findViewById<EditText?>(R.id.q2_other_input)
        return when {
            input != null && input.text.isNullOrBlank() -> {
                input.error = getString(answerError); input.requestFocus(); false
            }
            optionIds.isNotEmpty() && optionIds.none { findViewById<CheckBox>(it).isChecked } -> {
                Toast.makeText(this, selectionError, Toast.LENGTH_SHORT).show(); false
            }
            other?.isChecked == true && otherInput?.text.isNullOrBlank() -> {
                otherInput?.error = getString(otherError); otherInput?.requestFocus(); false
            }
            else -> true
        }
    }

    private fun mesmaConta() = uid != null && FirebaseAuth.getInstance().currentUser?.uid == uid

    private fun carregarResposta(preserveInstance: Boolean = false) {
        if (!mesmaConta()) { pedirLogin(); return }
        val owner = requireNotNull(uid)
        val request = ++generation
        message?.dismiss()
        setBusy(true, R.string.q2_loading_cloud)
        val timeout = Runnable {
            if (request == generation && !isDestroyed) {
                generation++
                setBusy(false)
                bloquearCarregamento()
                erro(getString(R.string.q2_load_error)) { carregarResposta(preserveInstance) }
            }
        }
        handler.postDelayed(timeout, 15_000)
        repository.carregar(owner).addOnCompleteListener { task ->
            if (isDestroyed || request != generation) return@addOnCompleteListener
            handler.removeCallbacks(timeout)
            if (!mesmaConta()) { pedirLogin(); return@addOnCompleteListener }
            setBusy(false)
            if (task.isSuccessful) {
                val remote = Questionario2Form.etapa(this)?.let { task.result[it] }
                if (!preserveInstance && !draft.getBoolean("pending", false) && remote != null) {
                    Questionario2Form.preencher(this, remote)
                    onRemoteAnswerRestored()
                }
                baseline = remote ?: Questionario2Form.ler(this)
                ready = true
                next.isEnabled = true
            } else {
                bloquearCarregamento()
                erro(mensagemErro(task.exception, loading = true)) { carregarResposta(preserveInstance) }
            }
        }
    }

    private fun bloquearCarregamento() {
        setBusy(true, R.string.q2_loading_cloud)
        next.text = originalNextText
    }

    private fun enviarResposta() {
        if (!mesmaConta()) { pedirLogin(); return }
        val owner = requireNotNull(uid)
        val etapa = Questionario2Form.etapa(this)
        val resposta = Questionario2Form.ler(this)
        if (etapa != null && resposta?.valida(etapa) != true) {
            erro(getString(R.string.q2_invalid_response)) { next.performClick() }; return
        }
        persistDraft()
        val request = ++generation
        message?.dismiss()
        setBusy(true, R.string.q2_saving_cloud)
        val timeout = Runnable {
            if (request == generation && !isDestroyed) {
                generation++
                setBusy(false)
                erro(getString(R.string.q2_save_timeout)) { enviarResposta() }
            }
        }
        handler.postDelayed(timeout, 15_000)
        val task = if (etapa == null) repository.concluir(owner) else repository.salvar(owner, etapa, requireNotNull(resposta))
        task.addOnCompleteListener { result ->
            if (isDestroyed || request != generation) return@addOnCompleteListener
            handler.removeCallbacks(timeout)
            if (!mesmaConta()) { pedirLogin(); return@addOnCompleteListener }
            setBusy(false)
            if (result.isSuccessful) {
                baseline = resposta
                draft.edit().putBoolean("pending", false).apply()
                if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) onAnswerConfirmed()
            } else {
                erro(mensagemErro(result.exception, loading = false)) { enviarResposta() }
            }
        }
    }

    private fun mensagemErro(exception: Exception?, loading: Boolean): String {
        val chain = generateSequence<Throwable>(exception) { it.cause }.toList()
        return when {
            chain.any { it is QuestionarioIncompletoException } -> getString(R.string.q2_incomplete_cloud)
            chain.any { it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED } -> getString(R.string.q2_cloud_permission)
            else -> getString(if (loading) R.string.q2_load_error else R.string.q2_save_error)
        }
    }

    private fun erro(text: String, retry: () -> Unit) {
        message?.dismiss()
        message = Snackbar.make(root, text, Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.q2_retry) { retry() }.also { it.show() }
    }

    private fun pedirLogin() {
        ready = false
        setBusy(false)
        next.isEnabled = false
        message?.dismiss()
        message = Snackbar.make(root, R.string.q2_cloud_login, Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.q2_login_action) { AppNavigation.logout(this) }.also { it.show() }
    }

    private fun setBusy(value: Boolean, text: Int = 0) {
        if (value && !busy) {
            fun disable(view: View) {
                if (view != next && view.id != R.id.q2_back_button && (view.isClickable || view.isFocusable)) {
                    enabledBeforeLoading[view] = view.isEnabled; view.isEnabled = false
                }
                if (view is ViewGroup) for (i in 0 until view.childCount) disable(view.getChildAt(i))
            }
            disable(root)
        } else if (!value) {
            enabledBeforeLoading.forEach { (view, enabled) -> view.isEnabled = enabled }
            enabledBeforeLoading.clear()
        }
        busy = value
        next.isEnabled = !value
        next.text = if (value) getString(text) else originalNextText
    }

    protected fun draftChoice(key: String, fallback: Int = -1): Int {
        val name = draft.getString(key, null) ?: return fallback
        return resources.getIdentifier(name, "id", packageName).takeIf { it != 0 } ?: fallback
    }
    protected fun saveChoice(key: String, value: Int) {
        if (!ready || !mesmaConta()) return
        val editor = draft.edit()
        if (value == -1) editor.remove(key) else editor.putString(key, resources.getResourceEntryName(value))
        editor.apply()
    }

    private fun persistDraft() {
        if (!ready || !mesmaConta()) return
        val editor = draft.edit()
        fun save(view: View) {
            val key = nomeRecurso(view)
            if (key != null) {
                when (view) {
                    is EditText -> editor.putString("text_$key", view.text.toString())
                    is CompoundButton -> editor.putBoolean("checked_$key", view.isChecked)
                }
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) save(view.getChildAt(i))
        }
        save(root)
        editor.putBoolean("pending", draft.getBoolean("pending", false) || Questionario2Form.ler(this) != baseline)
        editor.apply()
    }

    private fun restoreDraft(view: View) {
        val key = nomeRecurso(view)
        if (key != null) {
            when (view) {
                is EditText -> if (draft.contains("text_$key")) view.setText(draft.getString("text_$key", ""))
                is CompoundButton -> if (draft.contains("checked_$key")) view.isChecked = draft.getBoolean("checked_$key", false)
            }
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) restoreDraft(view.getChildAt(i))
    }

    // TextInputLayout cria filhos com IDs gerados, que não existem nos recursos XML.
    private fun nomeRecurso(view: View): String? = try {
        if (view.id == View.NO_ID) null else resources.getResourceEntryName(view.id)
    } catch (_: android.content.res.Resources.NotFoundException) { null }

    override fun onResume() {
        super.onResume()
        if (uid != null && !mesmaConta()) {
            Toast.makeText(this, R.string.q2_account_changed, Toast.LENGTH_LONG).show()
            finish(); return
        }
        if (mesmaConta() && !reviewing) DemoSession(this).step = when (this) {
            is Questionario2Activity -> SetupStep.SOURCE
            is ReasonActivity -> SetupStep.REASON
            is FrequencyActivity -> SetupStep.FREQUENCY
            is InactivityActivity -> SetupStep.INACTIVITY
            is ExperienceActivity -> SetupStep.EXPERIENCE
            is InjuryActivity -> SetupStep.INJURY
            is PainActivity -> SetupStep.PAIN
            is HabitsActivity -> SetupStep.HABITS
            is SurgeryActivity -> SetupStep.SURGERY
            else -> SetupStep.COMPLETION
        }
    }
    override fun onPause() { persistDraft(); super.onPause() }
    override fun onDestroy() {
        generation++
        handler.removeCallbacksAndMessages(null)
        message?.dismiss()
        super.onDestroy()
    }
}
