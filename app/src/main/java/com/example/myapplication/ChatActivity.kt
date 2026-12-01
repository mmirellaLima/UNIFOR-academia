package com.example.myapplication

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.chat.ChatRepository
import com.example.myapplication.chat.ContextoAluno
import com.example.myapplication.chat.MoemIaService
import com.example.myapplication.navigation.DemoSession

class ChatActivity : BaseActivity() {

    private val mensagens = mutableListOf<Mensagem>()
    private lateinit var adapter: MensagemAdapter
    private lateinit var rvMensagens: RecyclerView
    private lateinit var etMensagem: EditText
    private lateinit var btnEnviar: View

    private var contextoAluno = ContextoAluno()
    private var aguardandoResposta = false
    private var indiceDigitando = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.example.myapplication.navigation.AppNavigation.styleSystemBars(this)
        setContentView(R.layout.activity_chat)

        val cabecalho = findViewById<View>(R.id.cabecalho)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.chat)) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val teclado = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(barras.left, 0, barras.right, maxOf(barras.bottom, teclado.bottom))
            cabecalho.setPadding(
                cabecalho.paddingLeft, barras.top, cabecalho.paddingRight, cabecalho.paddingBottom
            )
            insets
        }

        rvMensagens = findViewById(R.id.rvMensagens)
        etMensagem = findViewById(R.id.etMensagem)
        btnEnviar = findViewById(R.id.btnEnviar)

        contextoAluno = ContextoAluno(nome = DemoSession(this).displayName)

        adapter = MensagemAdapter(mensagens)
        rvMensagens.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        rvMensagens.adapter = adapter

        findViewById<View>(R.id.btnVoltar).setOnClickListener { finish() }
        findViewById<View>(R.id.btnLimparChat).setOnClickListener { confirmarLimpeza() }
        btnEnviar.setOnClickListener { enviarMensagem() }
        etMensagem.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                enviarMensagem()
                true
            } else {
                false
            }
        }
        com.example.myapplication.navigation.LegacyNavigation.bind(this, 2)

        carregarDadosIniciais()
    }

    private fun carregarDadosIniciais() {
        ChatRepository.carregarContextoAluno { ctx ->
            if (isDestroyed) return@carregarContextoAluno
            contextoAluno = if (ctx.nome.isBlank()) ctx.copy(nome = DemoSession(this).displayName) else ctx
            if (mensagens.size == 1 && !mensagens[0].enviada && !aguardandoResposta) {
                mensagens[0] = Mensagem(MoemIaService.mensagemBoasVindas(contextoAluno), enviada = false)
                adapter.notifyItemChanged(0)
            }
        }

        ChatRepository.carregarHistorico(
            onSucesso = { historico ->
                if (isDestroyed) return@carregarHistorico
                mensagens.clear()
                if (historico.isEmpty()) {
                    mensagens.add(Mensagem(MoemIaService.mensagemBoasVindas(contextoAluno), enviada = false))
                } else {
                    mensagens.addAll(historico)
                }
                adapter.notifyDataSetChanged()
                rolarParaFim()
            },
            onErro = {
                if (isDestroyed) return@carregarHistorico
                if (mensagens.isEmpty()) {
                    mensagens.add(Mensagem(MoemIaService.mensagemBoasVindas(contextoAluno), enviada = false))
                    adapter.notifyItemInserted(0)
                }
            }
        )
    }

    private fun enviarMensagem() {
        if (aguardandoResposta) return
        val texto = etMensagem.text.toString().trim()
        if (texto.isEmpty()) return

        etMensagem.text.clear()
        val msgUsuario = Mensagem(texto, enviada = true)
        mensagens.add(msgUsuario)
        adapter.notifyItemInserted(mensagens.lastIndex)
        rolarParaFim()

        val agora = System.currentTimeMillis()
        ChatRepository.salvarMensagem(texto, enviada = true, criadoEmMs = agora)

        val historicoParaIa = mensagens.toList()
        aguardandoResposta = true
        btnEnviar.isEnabled = false
        btnEnviar.alpha = 0.5f

        indiceDigitando = mensagens.size
        mensagens.add(Mensagem("MoemIA Fit está digitando...", enviada = false))
        adapter.notifyItemInserted(indiceDigitando)
        rolarParaFim()

        MoemIaService.responder(
            historico = historicoParaIa,
            contexto = contextoAluno
        ) { resposta ->
            if (isDestroyed) return@responder
            aguardandoResposta = false
            btnEnviar.isEnabled = true
            btnEnviar.alpha = 1f

            val msgIa = Mensagem(resposta, enviada = false)
            if (indiceDigitando in mensagens.indices) {
                mensagens[indiceDigitando] = msgIa
                adapter.notifyItemChanged(indiceDigitando)
            } else {
                mensagens.add(msgIa)
                adapter.notifyItemInserted(mensagens.lastIndex)
            }
            indiceDigitando = -1
            rolarParaFim()

            ChatRepository.salvarMensagem(resposta, enviada = false, criadoEmMs = System.currentTimeMillis())
        }
    }

    private fun confirmarLimpeza() {
        if (aguardandoResposta) return
        AlertDialog.Builder(this)
            .setTitle("Limpar conversa?")
            .setMessage("Todas as mensagens da MoemIA Fit serão removidas do histórico.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Limpar") { _, _ ->
                ChatRepository.limparHistorico(
                    onSucesso = {
                        if (isDestroyed) return@limparHistorico
                        mensagens.clear()
                        mensagens.add(Mensagem(MoemIaService.mensagemBoasVindas(contextoAluno), enviada = false))
                        adapter.notifyDataSetChanged()
                        rolarParaFim()
                    },
                    onErro = { msg ->
                        if (!isDestroyed) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
            .show()
    }

    private fun rolarParaFim() {
        if (mensagens.isNotEmpty()) {
            rvMensagens.scrollToPosition(mensagens.lastIndex)
        }
    }
}
