package com.example.myapplication.aulas

import com.example.myapplication.R
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Aula coletiva (RF09): professor, horário e vagas, com a lista de alunos inscritos. */
data class Aula(
    val id: String,
    val nome: String,
    val professor: String,
    val sala: String,
    /** yyyy-MM-dd */
    val data: String,
    /** Ex.: "13h - 14h" */
    val horario: String,
    val vagas: Int,
    val inscritos: List<String>,
    val status: String
) {
    val vagasRestantes: Int get() = (vagas - inscritos.size).coerceAtLeast(0)

    /** Hora de início e duração em minutos a partir de "13h - 14h". */
    val horaInicio: Int get() = Regex("\\d+").findAll(horario).firstOrNull()?.value?.toIntOrNull() ?: 0
    val minutos: Int
        get() {
            val horas = Regex("\\d+").findAll(horario).mapNotNull { it.value.toIntOrNull() }.toList()
            return if (horas.size >= 2 && horas[1] > horas[0]) (horas[1] - horas[0]) * 60 else 60
        }
    val lotada: Boolean get() = inscritos.size >= vagas
    fun inscrito(uid: String?) = uid != null && uid in inscritos

    /** Foto do card do feed escolhida pelo nome da aula. */
    val foto: Int
        get() = nome.lowercase().let {
            when {
                "pilates" in it -> R.drawable.feed_pilates
                "jiu" in it || "luta" in it -> R.drawable.feed_jiu_jitsu
                "supino" in it || "muscula" in it || "força" in it || "forca" in it -> R.drawable.feed_supino_maquina
                else -> R.drawable.feed_unifor
            }
        }

    /** Ícone da linha na agenda do admin. */
    val icone: Int
        get() = if ("yoga" in nome.lowercase() || "pilates" in nome.lowercase()) R.drawable.admin_ic_yoga
        else R.drawable.admin_ic_strength

    companion object {
        const val STATUS_AGENDADA = "Agendada"
        const val STATUS_CANCELADA = "Cancelada"

        fun de(doc: DocumentSnapshot): Aula? {
            val nome = doc.getString("nome") ?: return null
            return Aula(
                id = doc.id,
                nome = nome,
                professor = doc.getString("professor").orEmpty(),
                sala = doc.getString("sala").orEmpty(),
                data = doc.getString("data").orEmpty(),
                horario = doc.getString("horario").orEmpty(),
                vagas = (doc.get("vagas") as? Number)?.toInt() ?: 0,
                inscritos = (doc.get("inscritos") as? List<*>).orEmpty().filterIsInstance<String>(),
                status = doc.getString("status") ?: STATUS_AGENDADA
            )
        }
    }
}

/**
 * Aulas no Firestore: `aulas/{id}` com nome, professor, sala, data, horario, vagas,
 * inscritos (uids) e status. As vagas restantes são `vagas - inscritos.size`.
 */
object AulasRepository {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val aulas get() = db.collection("aulas")
    val uidAtual: String? get() = FirebaseAuth.getInstance().currentUser?.uid

    private val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun dia(deslocamento: Int = 0): String =
        formato.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, deslocamento) }.time)

    /** Escuta as aulas das datas dadas; a lista se atualiza sozinha quando alguém se inscreve. */
    fun observar(
        datas: List<String>,
        onMudou: (List<Aula>) -> Unit,
        onErro: (String) -> Unit
    ): ListenerRegistration =
        aulas.whereIn("data", datas).addSnapshotListener { snap, erro ->
            if (erro != null) {
                onErro(mensagem(erro))
                return@addSnapshotListener
            }
            val lista = snap?.documents.orEmpty().mapNotNull(Aula::de)
                .sortedWith(compareBy({ it.data }, { horaInicial(it.horario) }, { it.nome }))
            onMudou(lista)
        }

    fun criar(
        nome: String,
        professor: String,
        sala: String,
        data: String,
        horario: String,
        vagas: Int,
        onSucesso: () -> Unit,
        onErro: (String) -> Unit
    ) {
        aulas.add(
            mapOf(
                "nome" to nome,
                "professor" to professor,
                "sala" to sala,
                "data" to data,
                "horario" to horario,
                "vagas" to vagas,
                "inscritos" to emptyList<String>(),
                "status" to Aula.STATUS_AGENDADA,
                "criadoPor" to uidAtual,
                "criadoEm" to FieldValue.serverTimestamp()
            )
        ).addOnSuccessListener { onSucesso() }.addOnFailureListener { onErro(mensagem(it)) }
    }

    fun atualizar(id: String, campos: Map<String, Any>, onSucesso: () -> Unit, onErro: (String) -> Unit) {
        aulas.document(id).update(campos)
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    fun excluir(id: String, onSucesso: () -> Unit, onErro: (String) -> Unit) {
        aulas.document(id).delete()
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Inscreve o aluno logado se ainda houver vaga (transação: dois alunos não pegam a mesma vaga). */
    fun inscrever(id: String, onSucesso: () -> Unit, onErro: (String) -> Unit) {
        val uid = uidAtual ?: return onErro("Faça login para se inscrever.")
        val ref = aulas.document(id)
        db.runTransaction { transacao ->
            val aula = Aula.de(transacao.get(ref)) ?: throw ErroAula("Esta aula não existe mais.")
            when {
                aula.inscrito(uid) -> Unit
                aula.status == Aula.STATUS_CANCELADA -> throw ErroAula("Esta aula foi cancelada.")
                aula.lotada -> throw ErroAula("Não há mais vagas nesta aula.")
                else -> transacao.update(ref, "inscritos", FieldValue.arrayUnion(uid))
            }
        }.addOnSuccessListener { onSucesso() }.addOnFailureListener { onErro(mensagem(it)) }
    }

    /** Cancela a inscrição do aluno logado; a vaga volta a ficar livre. */
    fun cancelarInscricao(id: String, onSucesso: () -> Unit, onErro: (String) -> Unit) {
        val uid = uidAtual ?: return onErro("Faça login para cancelar a inscrição.")
        aulas.document(id).update("inscritos", FieldValue.arrayRemove(uid))
            .addOnSuccessListener { onSucesso() }
            .addOnFailureListener { onErro(mensagem(it)) }
    }

    private class ErroAula(msg: String) : Exception(msg)

    /** "13h - 14h" -> 13, para ordenar as aulas do dia. */
    private fun horaInicial(horario: String) = Regex("\\d+").find(horario)?.value?.toIntOrNull() ?: 99

    private fun mensagem(erro: Exception): String {
        val causa = generateSequence<Throwable>(erro) { it.cause }.firstOrNull { it is ErroAula }
        return when {
            causa != null -> causa.message.orEmpty()
            erro is FirebaseNetworkException -> "Sem conexão com a internet. Tente novamente."
            erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Sem permissão para esta ação."
            erro is FirebaseFirestoreException && erro.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Sem conexão com a internet. Tente novamente."
            else -> "Não foi possível concluir. Tente novamente."
        }
    }
}
