package com.example.myapplication.perfil

import android.app.Activity
import android.graphics.BitmapFactory
import android.widget.ImageView
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import com.google.firebase.auth.FirebaseAuth

object AvatarUi {
    private val repo = FotoPerfilRepository()

    fun carregar(activity: Activity, view: ImageView?) {
        val destino = view ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        repo.carregar(uid).addOnSuccessListener { bytes ->
            if (activity.isFinishing || activity.isDestroyed || bytes == null) return@addOnSuccessListener
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@addOnSuccessListener
            val circular = RoundedBitmapDrawableFactory.create(activity.resources, bitmap).apply {
                isCircular = true
            }
            destino.imageTintList = null
            destino.setPadding(0, 0, 0, 0)
            destino.scaleType = ImageView.ScaleType.CENTER_CROP
            destino.setImageDrawable(circular)
        }
    }
}
