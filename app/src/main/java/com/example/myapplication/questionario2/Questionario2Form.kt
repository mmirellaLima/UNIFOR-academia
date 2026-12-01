package com.example.myapplication.questionario2

import android.app.Activity
import android.widget.CheckBox
import android.widget.EditText
import com.example.myapplication.R
import com.google.android.material.button.MaterialButton

internal object Questionario2Form {
    fun etapa(activity: Activity): EtapaQuestionario2? = when (activity) {
        is Questionario2Activity -> EtapaQuestionario2.ORIGEM
        is ReasonActivity -> EtapaQuestionario2.MOTIVO
        is FrequencyActivity -> EtapaQuestionario2.FREQUENCIA
        is InactivityActivity -> EtapaQuestionario2.INATIVIDADE
        is ExperienceActivity -> EtapaQuestionario2.EXPERIENCIA
        is InjuryActivity -> EtapaQuestionario2.LESAO
        is PainActivity -> EtapaQuestionario2.DOR
        is HabitsActivity -> EtapaQuestionario2.HABITOS
        is SurgeryActivity -> EtapaQuestionario2.CIRURGIA
        else -> null
    }

    private val origens = listOf(R.id.q2_option_instagram to "instagram", R.id.q2_option_facebook to "facebook",
        R.id.q2_option_youtube to "youtube", R.id.q2_option_referral to "indicacao", R.id.q2_option_google to "google", R.id.q2_option_other to "outro")
    private val motivos = listOf(R.id.q2_option_price to "preco", R.id.q2_option_recommendation to "indicacao",
        R.id.q2_option_professional to "indicacao_profissional", R.id.q2_option_service to "servico",
        R.id.q2_option_mobility to "mobilidade", R.id.q2_option_student_employee to "aluno_funcionario", R.id.q2_option_other to "outro")
    private val frequencias = listOf(R.id.q2_option_frequency_1, R.id.q2_option_frequency_2, R.id.q2_option_frequency_3,
        R.id.q2_option_frequency_4, R.id.q2_option_frequency_5, R.id.q2_option_frequency_6, R.id.q2_option_frequency_7)

    private fun sim(activity: Activity, yes: Int, no: Int): Boolean? = when {
        activity.findViewById<MaterialButton>(yes).isChecked -> true
        activity.findViewById<MaterialButton>(no).isChecked -> false
        else -> null
    }
    private fun selecionar(activity: Activity, yes: Int, no: Int, resposta: Boolean?) {
        activity.findViewById<MaterialButton>(yes).isChecked = resposta == true
        activity.findViewById<MaterialButton>(no).isChecked = resposta == false
    }
    private fun detalhes(etapa: EtapaQuestionario2) = when (etapa) {
        EtapaQuestionario2.LESAO -> Triple(R.id.q2_injury_yes, R.id.q2_injury_no, R.id.q2_injury_input)
        EtapaQuestionario2.DOR -> Triple(R.id.q2_pain_yes, R.id.q2_pain_no, R.id.q2_pain_input)
        else -> Triple(R.id.q2_surgery_yes, R.id.q2_surgery_no, R.id.q2_surgery_input)
    }
    fun ler(activity: Activity): RespostaQuestionario2? {
        val etapa = etapa(activity) ?: return null
        return when (etapa) {
            EtapaQuestionario2.ORIGEM, EtapaQuestionario2.MOTIVO -> {
                val lista = if (etapa == EtapaQuestionario2.ORIGEM) origens else motivos
                val opcoes = lista.filter { activity.findViewById<CheckBox>(it.first).isChecked }.map { it.second }
                RespostaQuestionario2(opcoes = opcoes,
                    texto = if ("outro" in opcoes) activity.findViewById<EditText>(R.id.q2_other_input).text.toString() else "")
            }
            EtapaQuestionario2.FREQUENCIA -> RespostaQuestionario2(dias = frequencias.indexOfFirst { activity.findViewById<CheckBox>(it).isChecked }.takeIf { it >= 0 }?.plus(1))
            EtapaQuestionario2.INATIVIDADE -> RespostaQuestionario2(texto = activity.findViewById<EditText>(R.id.q2_inactivity_input).text.toString())
            EtapaQuestionario2.EXPERIENCIA -> RespostaQuestionario2(sim = sim(activity, R.id.q2_experience_yes, R.id.q2_experience_no))
            EtapaQuestionario2.HABITOS -> RespostaQuestionario2(fuma = sim(activity, R.id.q2_smoking_yes, R.id.q2_smoking_no), alcool = sim(activity, R.id.q2_alcohol_yes, R.id.q2_alcohol_no))
            else -> detalhes(etapa).let { (yes, no, input) ->
                val resposta = sim(activity, yes, no)
                RespostaQuestionario2(sim = resposta, texto = if (resposta == true) activity.findViewById<EditText>(input).text.toString() else "")
            }
        }
    }
    fun preencher(activity: Activity, resposta: RespostaQuestionario2) {
        when (val etapa = etapa(activity)) {
            EtapaQuestionario2.ORIGEM, EtapaQuestionario2.MOTIVO -> {
                (if (etapa == EtapaQuestionario2.ORIGEM) origens else motivos).forEach { (id, valor) ->
                    activity.findViewById<CheckBox>(id).isChecked = valor in resposta.opcoes
                }
                activity.findViewById<EditText>(R.id.q2_other_input).setText(resposta.texto)
            }
            EtapaQuestionario2.FREQUENCIA -> frequencias.forEachIndexed { index, id -> activity.findViewById<CheckBox>(id).isChecked = resposta.dias == index + 1 }
            EtapaQuestionario2.INATIVIDADE -> activity.findViewById<EditText>(R.id.q2_inactivity_input).setText(resposta.texto)
            EtapaQuestionario2.EXPERIENCIA -> selecionar(activity, R.id.q2_experience_yes, R.id.q2_experience_no, resposta.sim)
            EtapaQuestionario2.HABITOS -> {
                selecionar(activity, R.id.q2_smoking_yes, R.id.q2_smoking_no, resposta.fuma)
                selecionar(activity, R.id.q2_alcohol_yes, R.id.q2_alcohol_no, resposta.alcool)
            }
            EtapaQuestionario2.LESAO, EtapaQuestionario2.DOR, EtapaQuestionario2.CIRURGIA -> detalhes(etapa).let { (yes, no, input) ->
                selecionar(activity, yes, no, resposta.sim)
                activity.findViewById<EditText>(input).setText(resposta.texto)
            }
            null -> Unit
        }
    }
}
