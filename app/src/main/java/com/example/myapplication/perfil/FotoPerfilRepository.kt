package com.example.myapplication.perfil

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

/** Avatar pequeno em documento separado: compatível com o plano Spark. */
class FotoPerfilRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val usuarioAtual: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid }
) {
    companion object { const val MAX_BYTES = 100 * 1024 }
    private fun conferirConta(uid: String) {
        check(uid.isNotBlank() && uid == usuarioAtual()) { "Conta alterada. Entre novamente." }
    }
    private fun documento(uid: String) = db.collection("users").document(uid).collection("perfil").document("foto")

    fun carregar(uid: String): Task<ByteArray?> {
        if (uid != usuarioAtual()) return Tasks.forException(IllegalStateException("Conta alterada"))
        return documento(uid).get().continueWith { task ->
            conferirConta(uid)
            task.exception?.let { throw it }
            task.result.getBlob("imagem")?.toBytes()?.also { require(it.size <= MAX_BYTES) }
        }
    }

    fun salvar(uid: String, jpeg: ByteArray): Task<Void> {
        if (uid != usuarioAtual()) return Tasks.forException(IllegalStateException("Conta alterada"))
        if (jpeg.isEmpty() || jpeg.size > MAX_BYTES) return Tasks.forException(IllegalArgumentException("Foto muito grande"))
        conferirConta(uid)
        return documento(uid).set(mapOf("imagem" to Blob.fromBytes(jpeg), "tipo" to "image/jpeg",
            "atualizadoEm" to FieldValue.serverTimestamp())).continueWithTask { task ->
            conferirConta(uid)
            task.exception?.let { throw it }
            Tasks.forResult<Void>(null)
        }
    }
}
