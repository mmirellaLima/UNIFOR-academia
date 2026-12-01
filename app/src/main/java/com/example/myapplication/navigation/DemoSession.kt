package com.example.myapplication.navigation

import android.content.Context

/** Shared local presentation state; deliberately excludes passwords. */
class DemoSession(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("navigation_demo", Context.MODE_PRIVATE)
    var active: Boolean
        get() = prefs.getBoolean("active", false)
        private set(value) { prefs.edit().putBoolean("active", value).apply() }
    var role: AccessRole
        get() = AccessRole.entries.firstOrNull { it.name == prefs.getString("role", null) } ?: AccessRole.STUDENT
        private set(value) { prefs.edit().putString("role", value.name).apply() }
    var configured: Boolean
        get() = prefs.getBoolean("configured", false)
        private set(value) { prefs.edit().putBoolean("configured", value).apply() }
    var step: SetupStep
        get() = SetupStep.entries.firstOrNull { it.name == prefs.getString("step", null) } ?: SetupStep.AGE
        set(value) { prefs.edit().putString("step", value.name).apply() }
    var name: String
        get() = prefs.getString("name", "Lucas Vasconcelo").orEmpty()
        set(value) { prefs.edit().putString("name", value).apply() }
    var registration: String
        get() = prefs.getString("registration", "2512000").orEmpty()
        set(value) { prefs.edit().putString("registration", value).apply() }
    var age: Int
        get() = prefs.getInt("age", 25)
        set(value) { prefs.edit().putInt("age", value).apply() }
    var weight: Int
        get() = prefs.getInt("weight", 65)
        set(value) { prefs.edit().putInt("weight", value).putFloat("weight_decimal", value.toFloat()).apply() }
    var weightDecimal: Double
        get() = if (prefs.contains("weight_decimal")) prefs.getFloat("weight_decimal", weight.toFloat()).toDouble() else weight.toDouble()
        set(value) { prefs.edit().putFloat("weight_decimal", value.toFloat()).putInt("weight", kotlin.math.round(value).toInt()).apply() }
    var height: Int
        get() = prefs.getInt("height", 170)
        set(value) { prefs.edit().putInt("height", value).apply() }
    var healthIndex: Int
        get() = prefs.getInt("health_index", 0).coerceIn(0, 9)
        set(value) { prefs.edit().putInt("health_index", value).apply() }
    var termsAccepted: Boolean
        get() = prefs.getBoolean("terms", false)
        set(value) { prefs.edit().putBoolean("terms", value).apply() }
    var objectives: Set<String>
        get() = prefs.getStringSet("objectives", emptySet()) ?: emptySet()
        set(value) { prefs.edit().putStringSet("objectives", value).apply() }

    fun state() = FlowState(active, role, configured)
    fun beginRegistration(fullName: String, studentId: String) {
        listOf("Questionario2", "Reason", "Frequency", "Inactivity", "Experience", "Injury",
            "Pain", "Habits", "Surgery", "Completion").forEach {
            appContext.getSharedPreferences("form_" + it + "Activity", Context.MODE_PRIVATE).edit().clear().apply()
        }
        prefs.edit().clear().putString("name", fullName).putString("registration", studentId)
            .putString("usuario_nome", fullName).putString("usuario_matricula", studentId)
            .putInt("weight", 65).putInt("height", 170).putBoolean("has_draft", true).apply()
        active = true
        role = AccessRole.STUDENT
        configured = false
        step = SetupStep.AGE
    }
    fun hasDraft() = prefs.getBoolean("has_draft", false)
    fun resumeRegistration() {
        active = true
        role = AccessRole.STUDENT
        configured = false
    }
    fun enterDemo(selectedRole: AccessRole) {
        // Keep an unfinished registration separately from the configured demonstration account.
        role = selectedRole
        active = true
        configured = true
    }
    /** Nome e matrícula reais de quem fez login (vêm do Firestore); vazios na conta de demonstração. */
    val usuarioNome: String get() = prefs.getString("usuario_nome", "").orEmpty()
    val usuarioMatricula: String get() = prefs.getString("usuario_matricula", "").orEmpty()
    fun salvarUsuario(nome: String, matricula: String) {
        prefs.edit().putString("usuario_nome", nome).putString("usuario_matricula", matricula).apply()
    }
    val displayName: String
        get() = usuarioNome.ifBlank {
            if (role == AccessRole.ADMIN) "Amanda Alves" else if (configured) "Lucas Vasconcelo" else name
        }
    val displayRegistration: String
        get() = usuarioMatricula.ifBlank { if (configured) "2512000" else registration }
    val displayWeight: Int get() = weight
    val displayWeightDecimal: Double get() = weightDecimal
    val displayHeight: Int get() = height
    fun answer(index: Int, retake: Boolean = false): String =
        prefs.getString("${if (retake) "review" else "health"}_$index", "").orEmpty()
    fun saveAnswer(index: Int, value: String, retake: Boolean = false) {
        prefs.edit().putString("${if (retake) "review" else "health"}_$index", value).apply()
    }
    fun startHealthReview() {
        val edit = prefs.edit().putBoolean("review_terms", false)
        repeat(10) { edit.remove("review_$it") }
        edit.apply()
    }
    fun completeHealthReview() {
        repeat(10) { saveAnswer(it, answer(it, retake = true)) }
        reviewTerms = true
    }
    var reviewTerms: Boolean
        get() = prefs.getBoolean("review_terms", false)
        set(value) { prefs.edit().putBoolean("review_terms", value).apply() }
    fun logout() {
        active = false
        prefs.edit().remove("usuario_nome").remove("usuario_matricula")
            .remove("weight").remove("weight_decimal").remove("height").apply()
        com.example.myapplication.auth.AuthRepository.sair()
    }
}
