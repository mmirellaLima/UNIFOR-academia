package com.example.myapplication.questionario2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import com.example.myapplication.perfil.FotoPerfilRepository
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Usa somente um projeto demo e os emuladores locais. Nunca o Firebase real. */
@RunWith(AndroidJUnit4::class)
class Questionario2RepositoryEmulatorTest {
    private lateinit var app: FirebaseApp
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var repository: Questionario2Repository
    private lateinit var fotos: FotoPerfilRepository
    private lateinit var uid: String
    private lateinit var email: String
    private fun <T> Task<T>.aguardar(): T = Tasks.await(this, 45, TimeUnit.SECONDS)

    @Before fun preparar() {
        val project = "demo-questionario-unifor"
        require(project.startsWith("demo-"))
        app = FirebaseApp.initializeApp(ApplicationProvider.getApplicationContext<Context>(),
            FirebaseOptions.Builder().setProjectId(project)
                .setApplicationId("1:123456789:android:0123456789abcdef")
                .setApiKey("fake-api-key-emulator-only").build(), "questionario-" + UUID.randomUUID())
        auth = FirebaseAuth.getInstance(app)
        auth.useEmulator("10.0.2.2", 9098)
        db = FirebaseFirestore.getInstance(app)
        db.useEmulator("10.0.2.2", 8088)
        db.firestoreSettings = FirebaseFirestoreSettings.Builder(db.firestoreSettings)
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        check(db.firestoreSettings.host == "10.0.2.2:8088" && !db.firestoreSettings.isSslEnabled)
        email = "aluno-${UUID.randomUUID()}@example.test"
        uid = auth.createUserWithEmailAndPassword(email, "SenhaTeste123!").aguardar().user!!.uid
        db.collection("users").document(uid).set(mapOf("papel" to "aluno", "nome" to "Aluno de teste",
            "objetivos" to listOf("Hipertrofia"))).aguardar()
        repository = Questionario2Repository(db) { auth.currentUser?.uid }
        fotos = FotoPerfilRepository(db) { auth.currentUser?.uid }
    }

    @After fun limpar() {
        if (::auth.isInitialized) auth.signOut()
        if (::db.isInitialized) db.terminate().aguardar()
        if (::app.isInitialized) app.delete()
    }

    @Test fun salvaCarregaTodasAsEtapasSemSobrescreverPerfilEConclui() {
        val respostas = respostasCompletas()
        respostas.forEach { (etapa, resposta) -> repository.salvar(uid, etapa, resposta).aguardar() }
        assertEquals(respostas, repository.carregar(uid).aguardar())
        val snapshot = db.collection("users").document(uid).get(Source.SERVER).aguardar()
        assertEquals("Aluno de teste", snapshot.getString("nome"))
        assertEquals(listOf("Hipertrofia"), snapshot.get("objetivos"))
        assertEquals(false, snapshot.getBoolean("questionario2.concluido"))
        repository.concluir(uid).aguardar()
        assertEquals(true, db.collection("users").document(uid).get(Source.SERVER).aguardar().getBoolean("questionario2.concluido"))
        repository.salvar(uid, EtapaQuestionario2.FREQUENCIA, RespostaQuestionario2(dias = 5)).aguardar()
        assertEquals(5, repository.carregar(uid).aguardar()[EtapaQuestionario2.FREQUENCIA]?.dias)
        assertEquals(false, db.collection("users").document(uid).get(Source.SERVER).aguardar().getBoolean("questionario2.concluido"))
    }

    @Test fun naoConcluiQuestionarioIncompletoNemGravaRespostaInvalida() {
        repository.salvar(uid, EtapaQuestionario2.ORIGEM, respostasCompletas().getValue(EtapaQuestionario2.ORIGEM)).aguardar()
        val concluir = repository.concluir(uid)
        try { concluir.aguardar(); fail("Concluiu sem as demais respostas") } catch (_: Exception) { assertFalse(concluir.isSuccessful) }
        val invalida = repository.salvar(uid, EtapaQuestionario2.FREQUENCIA, RespostaQuestionario2(dias = 0))
        try { invalida.aguardar(); fail("Salvou frequência inválida") } catch (_: Exception) { assertFalse(invalida.isSuccessful) }
        assertEquals(1, repository.carregar(uid).aguardar().size)
    }

    @Test fun trocaDeContaNaoMisturaRespostasERegrasNegamAcessoAOutroAluno() {
        repository.salvar(uid, EtapaQuestionario2.ORIGEM, respostasCompletas().getValue(EtapaQuestionario2.ORIGEM)).aguardar()
        val primeiroUid = uid
        auth.signOut()
        val outro = auth.createUserWithEmailAndPassword("outro-${UUID.randomUUID()}@example.test", "SenhaTeste123!").aguardar().user!!.uid
        val escritaAntiga = repository.salvar(primeiroUid, EtapaQuestionario2.FREQUENCIA, RespostaQuestionario2(dias = 7))
        try { escritaAntiga.aguardar(); fail("Escreveu na conta anterior") } catch (_: Exception) { assertTrue(escritaAntiga.exception is ContaAlteradaException) }
        assertTrue(repository.carregar(outro).aguardar().isEmpty())
        val proibida = db.collection("users").document(primeiroUid).get(Source.SERVER)
        try { proibida.aguardar(); fail("Leu respostas de outro aluno") } catch (_: Exception) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, (proibida.exception as FirebaseFirestoreException).code)
        }
        auth.signInWithEmailAndPassword(email, "SenhaTeste123!").aguardar()
        assertEquals(setOf(EtapaQuestionario2.ORIGEM), repository.carregar(primeiroUid).aguardar().keys)
    }

    @Test fun fotoSalvaRecarregaSubstituiSemApagarQuestionarioOuPerfil() {
        repository.salvar(uid, EtapaQuestionario2.FREQUENCIA, RespostaQuestionario2(dias = 3)).aguardar()
        val primeira = fotoJpeg(android.graphics.Color.BLUE)
        fotos.salvar(uid, primeira).aguardar()
        val doc = db.collection("users").document(uid)
        val antes = doc.get(Source.SERVER).aguardar()
        val fotoDoc = doc.collection("perfil").document("foto")
        assertNull(antes.get("fotoPerfilCaminho"))
        assertArrayEquals(primeira, FotoPerfilRepository(db) { uid }.carregar(uid).aguardar())
        val segunda = fotoJpeg(android.graphics.Color.RED)
        fotos.salvar(uid, segunda).aguardar()
        assertArrayEquals(segunda, fotos.carregar(uid).aguardar())
        val depois = doc.get(Source.SERVER).aguardar()
        assertEquals("Aluno de teste", depois.getString("nome"))
        assertEquals(listOf("Hipertrofia"), depois.get("objetivos"))
        assertEquals(3, repository.carregar(uid).aguardar()[EtapaQuestionario2.FREQUENCIA]?.dias)
        assertNotNull(fotoDoc.get(Source.SERVER).aguardar().getTimestamp("atualizadoEm"))
    }

    @Test fun fotoRejeitaOutraContaERegrasNegamTipoETamanhoInvalidos() {
        val fotoDoc = db.collection("users").document(uid).collection("perfil").document("foto")
        fun tentar(dados: Map<String, Any>) {
            val task = fotoDoc.set(dados)
            try { task.aguardar(); fail("Aceitou foto inválida") } catch (_: Exception) {
                assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, (task.exception as FirebaseFirestoreException).code)
            }
        }
        val timestamp = com.google.firebase.firestore.FieldValue.serverTimestamp()
        tentar(mapOf("imagem" to com.google.firebase.firestore.Blob.fromBytes(byteArrayOf(1)), "tipo" to "text/plain", "atualizadoEm" to timestamp))
        tentar(mapOf("imagem" to com.google.firebase.firestore.Blob.fromBytes(ByteArray(FotoPerfilRepository.MAX_BYTES + 1)), "tipo" to "image/jpeg", "atualizadoEm" to timestamp))
        tentar(mapOf("imagem" to "não é binário", "tipo" to "image/jpeg", "atualizadoEm" to timestamp))
        fotos.salvar(uid, fotoJpeg(android.graphics.Color.BLUE)).aguardar()
        val primeiro = uid
        auth.signOut()
        auth.createUserWithEmailAndPassword("foto-${UUID.randomUUID()}@example.test", "SenhaTeste123!").aguardar()
        assertFalse(fotos.salvar(primeiro, byteArrayOf(1)).isSuccessful)
        val proibida = fotoDoc.get(Source.SERVER)
        try { proibida.aguardar(); fail("Leu foto de outro aluno") } catch (_: Exception) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, (proibida.exception as FirebaseFirestoreException).code)
        }
        tentar(mapOf("imagem" to com.google.firebase.firestore.Blob.fromBytes(fotoJpeg(android.graphics.Color.RED)), "tipo" to "image/jpeg", "atualizadoEm" to timestamp))
    }

    @Test fun preparaFotoGrandeComoJpegReduzido() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = java.io.File.createTempFile("foto-teste-", ".png", context.cacheDir)
        try {
            val original = android.graphics.Bitmap.createBitmap(1920, 1080, android.graphics.Bitmap.Config.ARGB_8888)
            original.eraseColor(android.graphics.Color.BLUE)
            file.outputStream().use { original.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            original.recycle()
            val bytes = com.example.myapplication.perfil.PrepararFoto.jpeg(context.contentResolver, android.net.Uri.fromFile(file))
            assertTrue(bytes.size <= FotoPerfilRepository.MAX_BYTES)
            assertEquals(0xff, bytes[0].toInt() and 0xff)
            assertEquals(0xd8, bytes[1].toInt() and 0xff)
            val resultado = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertEquals(512, maxOf(resultado.width, resultado.height))
            assertTrue(resultado.width > resultado.height)
            resultado.recycle()
        } finally { file.delete() }
    }

    private fun fotoJpeg(color: Int): ByteArray {
        val bitmap = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return java.io.ByteArrayOutputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
            bitmap.recycle()
            it.toByteArray()
        }
    }

    private fun respostasCompletas() = mapOf(
        EtapaQuestionario2.ORIGEM to RespostaQuestionario2(opcoes = listOf("instagram")),
        EtapaQuestionario2.MOTIVO to RespostaQuestionario2(opcoes = listOf("preco")),
        EtapaQuestionario2.FREQUENCIA to RespostaQuestionario2(dias = 3),
        EtapaQuestionario2.INATIVIDADE to RespostaQuestionario2(texto = "Dois meses"),
        EtapaQuestionario2.EXPERIENCIA to RespostaQuestionario2(sim = false),
        EtapaQuestionario2.LESAO to RespostaQuestionario2(sim = true, texto = "Exemplo fictício"),
        EtapaQuestionario2.DOR to RespostaQuestionario2(sim = false),
        EtapaQuestionario2.HABITOS to RespostaQuestionario2(fuma = false, alcool = false),
        EtapaQuestionario2.CIRURGIA to RespostaQuestionario2(sim = false)
    )
}
