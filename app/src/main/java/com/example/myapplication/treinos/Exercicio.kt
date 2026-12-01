package com.example.myapplication.treinos

import android.content.Context
import com.example.myapplication.R

/** Um exercício dentro de um treino (RF10): nome, imagem, séries, repetições, descanso e foco muscular. */
data class Exercicio(
    val nome: String,
    /** Chave do catálogo; a foto é o drawable `ex_<imagem>`. */
    val imagem: String,
    val series: Int,
    val repeticoes: Int,
    val descansoSegundos: Int,
    val focoMuscular: String
) {
    fun toMap(): Map<String, Any> = mapOf(
        "nome" to nome,
        "imagem" to imagem,
        "series" to series,
        "repeticoes" to repeticoes,
        "descansoSegundos" to descansoSegundos,
        "focoMuscular" to focoMuscular
    )

    val resumo: String get() = "${series}x$repeticoes · ${descansoSegundos}s · $focoMuscular"

    companion object {
        fun fromMap(map: Map<*, *>): Exercicio? {
            val nome = map["nome"] as? String ?: return null
            return Exercicio(
                nome = nome,
                imagem = map["imagem"] as? String ?: "",
                series = (map["series"] as? Number)?.toInt() ?: 0,
                repeticoes = (map["repeticoes"] as? Number)?.toInt() ?: 0,
                descansoSegundos = (map["descansoSegundos"] as? Number)?.toInt() ?: 0,
                focoMuscular = map["focoMuscular"] as? String ?: ""
            )
        }
    }
}

/** Exercício que o admin pode escolher ao montar um treino. */
data class ExercicioCatalogo(val chave: String, val nome: String, val focoPadrao: String)

object CatalogoExercicios {
    /**
     * Para trocar a foto de um exercício basta colocar `ex_<chave>.png` em `res/drawable`
     * (ex.: `ex_agachamento.png`). Enquanto o arquivo não existir, aparece um ícone genérico.
     */
    val itens = listOf(
        ExercicioCatalogo("supino_maquina", "Supino máquina", "Peito"),
        ExercicioCatalogo("rosca_biceps", "Rosca bíceps com halteres", "Bíceps"),
        ExercicioCatalogo("desenvolvimento_ombros", "Desenvolvimento de ombros", "Ombros"),
        ExercicioCatalogo("agachamento", "Agachamento livre", "Quadríceps e glúteos"),
        ExercicioCatalogo("leg_press", "Leg press 45°", "Quadríceps e glúteos"),
        ExercicioCatalogo("cadeira_extensora", "Cadeira extensora", "Quadríceps"),
        ExercicioCatalogo("mesa_flexora", "Mesa flexora", "Posterior de coxa"),
        ExercicioCatalogo("stiff", "Stiff", "Posterior de coxa e glúteos"),
        ExercicioCatalogo("panturrilha", "Panturrilha em pé", "Panturrilha"),
        ExercicioCatalogo("puxada_frontal", "Puxada frontal", "Costas"),
        ExercicioCatalogo("remada_baixa", "Remada baixa", "Costas"),
        ExercicioCatalogo("triceps_polia", "Tríceps na polia", "Tríceps"),
        ExercicioCatalogo("elevacao_lateral", "Elevação lateral", "Ombros"),
        ExercicioCatalogo("abdominal", "Abdominal crunch", "Abdômen")
    )

    fun porChave(chave: String) = itens.firstOrNull { it.chave == chave }

    /**
     * Grupo muscular do mapa (`mapa_<grupo>_frente.png` / `mapa_<grupo>_costas.png`) a partir do
     * texto do foco muscular, ex.: "Quadríceps e glúteos" -> "quadriceps_gluteos". Null se não reconhecer.
     */
    fun grupoDoMapa(foco: String): String? {
        val t = java.text.Normalizer.normalize(foco.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
        return when {
            "posterior" in t && "glut" in t -> "posterior_gluteos"
            "posterior" in t || "isquio" in t -> "posterior"
            "quadr" in t && "glut" in t -> "quadriceps_gluteos"
            "quadr" in t -> "quadriceps"
            "glut" in t -> "quadriceps_gluteos"
            "panturr" in t -> "panturrilha"
            "peit" in t -> "peito"
            "bicep" in t -> "biceps"
            "tricep" in t -> "triceps"
            "ombro" in t || "deltoid" in t -> "ombros"
            "costa" in t || "dorsa" in t || "trapez" in t -> "costas"
            "abdom" in t || "abdominal" in t -> "abdomen"
            else -> null
        }
    }

    /** Par (frente, costas) de drawables do mapa muscular, ou null se não houver mapa para esse foco. */
    fun mapaMuscular(context: Context, foco: String): Pair<Int, Int>? {
        val grupo = grupoDoMapa(foco) ?: return null
        @Suppress("DiscouragedApi")
        fun id(lado: String) = context.resources.getIdentifier("mapa_${grupo}_$lado", "drawable", context.packageName)
        val frente = id("frente")
        val costas = id("costas")
        return if (frente != 0 && costas != 0) frente to costas else null
    }

    /** Drawable da foto do exercício, ou um ícone genérico se a foto ainda não foi adicionada. */
    fun imagem(context: Context, chave: String): Int {
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("ex_$chave", "drawable", context.packageName)
        return if (id != 0) id else R.drawable.q2_dumbbell
    }
}
