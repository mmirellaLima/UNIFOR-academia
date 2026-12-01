package com.example.myapplication.questionario2

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class Questionario2Repository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val usuarioAtual: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid }
) {
    fun carregar(uid: String): Task<Map<EtapaQuestionario2, RespostaQuestionario2>> {
        if (uid != usuarioAtual()) return Tasks.forException(ContaAlteradaException())
        return db.collection("users").document(uid).get().continueWith { task ->
            if (uid != usuarioAtual()) throw ContaAlteradaException()
            task.exception?.let { throw it }
            val snapshot = task.result
            val dados = snapshot.get("questionario2.respostas") as? Map<*, *> ?: emptyMap<Any, Any>()
            EtapaQuestionario2.entries.mapNotNull { etapa ->
                RespostaQuestionario2.doMapa(etapa, dados[etapa.chave])?.let { etapa to it }
            }.toMap()
        }
    }

    fun salvar(uid: String, etapa: EtapaQuestionario2, resposta: RespostaQuestionario2): Task<Void> {
        if (uid != usuarioAtual()) return Tasks.forException(ContaAlteradaException())
        if (!resposta.valida(etapa)) return Tasks.forException(IllegalArgumentException("Resposta inválida"))
        // merge atualiza só esta etapa: não substitui perfil, objetivos ou as respostas anteriores.
        return db.collection("users").document(uid).set(mapOf("questionario2" to mapOf(
            "versao" to 1,
            "respostas" to mapOf(etapa.chave to resposta.paraMapa(etapa)),
            "concluido" to false,
            "concluidoEm" to FieldValue.delete(),
            "atualizadoEm" to FieldValue.serverTimestamp()
        )), SetOptions.merge())
    }

    fun concluir(uid: String): Task<Void> {
        if (uid != usuarioAtual()) return Tasks.forException(ContaAlteradaException())
        val doc = db.collection("users").document(uid)
        return db.runTransaction { transaction ->
            if (uid != usuarioAtual()) throw ContaAlteradaException()
            val snapshot = transaction.get(doc)
            val respostas = snapshot.get("questionario2.respostas") as? Map<*, *> ?: emptyMap<Any, Any>()
            if (EtapaQuestionario2.entries.any { RespostaQuestionario2.doMapa(it, respostas[it.chave]) == null }) {
                throw QuestionarioIncompletoException()
            }
            transaction.set(doc, mapOf("questionario2" to mapOf(
                "concluido" to true, "concluidoEm" to FieldValue.serverTimestamp()
            )), SetOptions.merge())
            null
        }
    }
}

class ContaAlteradaException : IllegalStateException("Conta alterada")
class QuestionarioIncompletoException : IllegalStateException("Questionário incompleto")
