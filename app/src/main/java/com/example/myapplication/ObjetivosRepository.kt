package com.example.myapplication

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

object ObjetivosRepository {

    // referência do documento do usuário logado, ou null se não houver login
    private fun doc() = FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
        FirebaseFirestore.getInstance().collection("users").document(uid)
    }

    fun salvar(objetivos: Collection<String>) {
        doc()?.set(mapOf("objetivos" to objetivos.toList()), SetOptions.merge())
    }

    // devolve null se não houver login, não conseguir ler ou o campo não existir
    fun carregar(onResult: (List<String>?) -> Unit) {
        val ref = doc() ?: return onResult(null)
        ref.get()
            .addOnSuccessListener { snapshot ->
                @Suppress("UNCHECKED_CAST")
                onResult(snapshot.get("objetivos") as? List<String>)
            }
            .addOnFailureListener { onResult(null) }
    }
}