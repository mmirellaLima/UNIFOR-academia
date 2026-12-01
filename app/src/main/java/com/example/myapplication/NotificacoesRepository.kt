package com.example.myapplication

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

object NotificacoesRepository {

    // documento do usuário logado, ou null se não houver login
    private fun doc() = FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
        FirebaseFirestore.getInstance().collection("users").document(uid)
    }

    // grava só uma chave (ex.: "comunicados" = true) dentro do mapa "notificacoes"
    fun salvar(chave: String, valor: Boolean) {
        doc()?.set(mapOf("notificacoes" to mapOf(chave to valor)), SetOptions.merge())
    }

    // devolve null se não houver login, não conseguir ler ou o campo não existir
    fun carregar(onResult: (Map<String, Boolean>?) -> Unit) {
        val ref = doc() ?: return onResult(null)
        ref.get()
            .addOnSuccessListener { snapshot ->
                val mapa = snapshot.get("notificacoes") as? Map<*, *>
                onResult(
                    mapa?.entries
                        ?.filter { it.key is String && it.value is Boolean }
                        ?.associate { it.key as String to it.value as Boolean }
                )
            }
            .addOnFailureListener { onResult(null) }
    }
}