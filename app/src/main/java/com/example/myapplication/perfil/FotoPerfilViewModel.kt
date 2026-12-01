package com.example.myapplication.perfil

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import com.example.myapplication.R
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.Executors

/** Mantém o envio durante rotação, sem guardar Activity ou View. */
class FotoPerfilViewModel(application: Application) : AndroidViewModel(application) {
    data class Estado(val foto: Bitmap? = null, val ocupado: Boolean = false, val mensagem: Int? = null)
    private val repository = FotoPerfilRepository()
    private val executor = Executors.newSingleThreadExecutor()
    private var owner: String? = null
    private var generation = 0
    private var closed = false
    private val handler = Handler(Looper.getMainLooper())
    var estado = Estado()
        private set
    var observar: ((Estado) -> Unit)? = null

    private fun atualizar(value: Estado) {
        if (closed) return
        estado = value
        if (!value.ocupado) handler.removeCallbacksAndMessages(null)
        observar?.invoke(value)
    }

    private fun limitarEspera(request: Int, uid: String, erro: Int) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (atual(request, uid)) {
                generation++
                atualizar(estado.copy(ocupado = false, mensagem = erro))
            }
        }, 60_000)
    }

    fun carregar() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != owner) {
            generation++
            owner = uid
            atualizar(Estado())
        }
        if (uid == null || estado.ocupado) return
        val request = ++generation
        atualizar(estado.copy(ocupado = true, mensagem = null))
        limitarEspera(request, uid, R.string.perfil_foto_load_error)
        repository.carregar(uid).continueWithTask { task ->
            task.exception?.let { throw it }
            Tasks.call(executor) { task.result?.let { requireNotNull(BitmapFactory.decodeByteArray(it, 0, it.size)) } }
        }.addOnCompleteListener { task ->
            if (!atual(request, uid)) return@addOnCompleteListener
            if (task.isSuccessful) atualizar(Estado(foto = task.result))
            else atualizar(estado.copy(ocupado = false, mensagem = R.string.perfil_foto_load_error))
        }
    }

    fun salvar(uri: Uri) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) { atualizar(Estado(mensagem = R.string.perfil_foto_login)); return }
        if (estado.ocupado) return
        if (uid != owner) { owner = uid; atualizar(Estado()) }
        val request = ++generation
        atualizar(estado.copy(ocupado = true, mensagem = null))
        limitarEspera(request, uid, R.string.perfil_foto_save_error)
        Tasks.call(executor) { PrepararFoto.jpeg(getApplication<Application>().contentResolver, uri) }
            .continueWithTask { prepared ->
                prepared.exception?.let { throw it }
                check(atual(request, uid)) { "Conta alterada" }
                val bytes = prepared.result
                repository.salvar(uid, bytes).continueWithTask { saved ->
                    saved.exception?.let { throw it }
                    Tasks.call(executor) { requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) }
                }
            }.addOnCompleteListener { task ->
                if (!atual(request, uid)) return@addOnCompleteListener
                if (task.isSuccessful) atualizar(Estado(task.result, mensagem = R.string.perfil_foto_saved))
                else atualizar(estado.copy(ocupado = false, mensagem = R.string.perfil_foto_save_error))
            }
    }

    fun mensagemExibida() { estado = estado.copy(mensagem = null) }
    private fun atual(request: Int, uid: String) = !closed && request == generation && uid == FirebaseAuth.getInstance().currentUser?.uid
    override fun onCleared() {
        closed = true
        generation++
        observar = null
        handler.removeCallbacksAndMessages(null)
        executor.shutdown()
    }
}
