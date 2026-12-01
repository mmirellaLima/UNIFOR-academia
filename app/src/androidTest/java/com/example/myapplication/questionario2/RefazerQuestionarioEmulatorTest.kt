package com.example.myapplication.questionario2

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.example.myapplication.ConfiguracoesActivity
import com.example.myapplication.R
import com.example.myapplication.navigation.AppNavigation
import com.example.myapplication.navigation.AccessRole
import com.example.myapplication.navigation.DemoSession
import com.example.myapplication.navigation.SetupStep
import com.example.myapplication.onboarding.TermosActivity
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Substitui o app Firebase padrão por um demo ANTES de abrir qualquer tela. */
@RunWith(AndroidJUnit4::class)
class RefazerQuestionarioEmulatorTest {
    private fun <T> Task<T>.aguardar(): T = Tasks.await(this, 45, TimeUnit.SECONDS)
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test fun termosLevamAoQuestionario2QueSalvaEVoltaAsConfiguracoes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }?.delete()
        val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
            .setProjectId("demo-questionario-unifor").setApplicationId("1:123456789:android:0123456789abcdef")
            .setApiKey("fake-api-key-emulator-only").build())
        val auth = FirebaseAuth.getInstance(app).apply { useEmulator("10.0.2.2", 9098) }
        val db = FirebaseFirestore.getInstance(app).apply { useEmulator("10.0.2.2", 8088) }
        check(db.firestoreSettings.host == "10.0.2.2:8088" && !db.firestoreSettings.isSslEnabled)
        val uid = auth.createUserWithEmailAndPassword("refazer-${UUID.randomUUID()}@example.test", "SenhaTeste123!").aguardar().user!!.uid
        val respostas = mapOf(
            EtapaQuestionario2.ORIGEM to RespostaQuestionario2(opcoes = listOf("instagram")),
            EtapaQuestionario2.MOTIVO to RespostaQuestionario2(opcoes = listOf("preco")),
            EtapaQuestionario2.FREQUENCIA to RespostaQuestionario2(dias = 3),
            EtapaQuestionario2.INATIVIDADE to RespostaQuestionario2(texto = "Um mês fictício"),
            EtapaQuestionario2.EXPERIENCIA to RespostaQuestionario2(sim = false),
            EtapaQuestionario2.LESAO to RespostaQuestionario2(sim = false),
            EtapaQuestionario2.DOR to RespostaQuestionario2(sim = false),
            EtapaQuestionario2.HABITOS to RespostaQuestionario2(fuma = false, alcool = false),
            EtapaQuestionario2.CIRURGIA to RespostaQuestionario2(sim = false))
        db.collection("users").document(uid).set(mapOf("papel" to "aluno", "nome" to "Teste refazer",
            "objetivos" to listOf("Saúde"), "questionario1" to mapOf("marcador" to "preservar"))).aguardar()
        val repository = Questionario2Repository(db) { auth.currentUser?.uid }
        respostas.forEach { (etapa, resposta) -> repository.salvar(uid, etapa, resposta).aguardar() }
        repository.concluir(uid).aguardar()
        val session = DemoSession(context)
        session.enterDemo(AccessRole.STUDENT)
        session.step = SetupStep.COMPLETION
        session.reviewTerms = false
        repeat(10) { session.saveAnswer(it, "Não", retake = true) }
        val scenario = ActivityScenario.launch<ConfiguracoesActivity>(Intent(context, ConfiguracoesActivity::class.java))
        try {
            scenario.onActivity { it.startActivity(Intent(it, TermosActivity::class.java).putExtra(AppNavigation.EXTRA_RETAKE, true)) }
            val terms = esperar(TermosActivity::class.java)
            instrumentation.runOnMainSync {
                terms.findViewById<android.view.View>(R.id.ob_checkbox_termos).performClick()
                terms.findViewById<android.view.View>(R.id.ob_button_proximo).performClick()
            }
            val etapas = listOf(Questionario2Activity::class.java, ReasonActivity::class.java, FrequencyActivity::class.java,
                InactivityActivity::class.java, ExperienceActivity::class.java, InjuryActivity::class.java,
                PainActivity::class.java, HabitsActivity::class.java, SurgeryActivity::class.java, CompletionActivity::class.java)
            etapas.forEach { tipo ->
                val tela = esperar(tipo, pronta = true)
                instrumentation.runOnMainSync {
                    assertTrue(tela.intent.getBooleanExtra(AppNavigation.EXTRA_RETAKE, false))
                    if (tela is FrequencyActivity) tela.findViewById<android.view.View>(R.id.q2_option_frequency_5).performClick()
                    tela.findViewById<android.view.View>(R.id.q2_next_button).performClick()
                }
            }
            esperar(ConfiguracoesActivity::class.java)
            assertTrue(session.configured)
            assertEquals(SetupStep.COMPLETION, session.step)
            assertEquals(5, repository.carregar(uid).aguardar()[EtapaQuestionario2.FREQUENCIA]?.dias)
            val salvo = db.collection("users").document(uid).get(Source.SERVER).aguardar()
            assertEquals(true, salvo.getBoolean("questionario2.concluido"))
            assertEquals("preservar", salvo.getString("questionario1.marcador"))
            assertEquals(listOf("Saúde"), salvo.get("objetivos"))
        } finally {
            scenario.close()
            auth.signOut()
            db.terminate().aguardar()
            app.delete()
        }
    }

    private fun esperar(tipo: Class<out Activity>, pronta: Boolean = false): Activity {
        val limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (System.nanoTime() < limite) {
            var atual: Activity? = null
            instrumentation.runOnMainSync {
                atual = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .firstOrNull { tipo.isInstance(it) && (!pronta || it.findViewById<TextView>(R.id.q2_next_button)?.isEnabled == true) }
            }
            if (atual != null) return requireNotNull(atual)
            Thread.sleep(100)
        }
        throw AssertionError("A tela ${tipo.simpleName} não ficou pronta")
    }
}
