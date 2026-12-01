package com.example.myapplication

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

object ObjetivosRepository {

    // Documento do usuário logado; null quando ninguém fez login (aí os objetivos ficam só no aparelho).
    private fun doc() =
        FirebaseAuth.getInstance().currentUser?.uid?.let {
            FirebaseFirestore.getInstance().collection("users").document(it)
        }

    fun salvar(objetivos: Collection<String>) {
        doc()?.set(mapOf("objetivos" to objetivos.toList()), SetOptions.merge())
    }

    // devolve null se não conseguir ler (sem login, sem internet, erro etc.)
    fun carregar(onResult: (List<String>?) -> Unit) {
        val doc = doc() ?: return onResult(null)
        doc.get()
            .addOnSuccessListener { snapshot ->
                @Suppress("UNCHECKED_CAST")
                onResult(snapshot.get("objetivos") as? List<String>)
            }
            .addOnFailureListener { onResult(null) }
    }
}