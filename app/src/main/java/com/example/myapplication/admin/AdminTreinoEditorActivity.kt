package com.example.myapplication.admin

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.treinos.AlunoResumo
import com.example.myapplication.treinos.CatalogoExercicios
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.ExercicioCatalogo
import com.example.myapplication.treinos.TreinosRepository
import com.example.myapplication.ui.components.AppColors
import com.example.myapplication.ui.components.PrimaryButton
import com.example.myapplication.ui.components.SecondaryButton
import com.example.myapplication.ui.theme.AcademiaUniforTheme

/** Admin escolhe o aluno pela matrícula e monta o Treino A/B/C/D dele (RF10). */
class AdminTreinoEditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val letra = intent.getStringExtra(EXTRA_LETRA) ?: "A"
        setContent {
            AcademiaUniforTheme {
                EditorTreino(letra = letra, onVoltar = { finish() })
            }
        }
    }

    companion object {
        const val EXTRA_LETRA = "letra"
        fun abrir(activity: Activity, letra: String) {
            activity.startActivity(Intent(activity, AdminTreinoEditorActivity::class.java).putExtra(EXTRA_LETRA, letra))
        }
    }
}

private val Painel = Color(0xFF26262C)
private val TextoSecundario = Color(0xFFB0B0B8)

@Composable
private fun campoCores() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Color.White,
    unfocusedBorderColor = AppColors.Stroke,
    errorBorderColor = AppColors.Error,
    focusedLabelColor = Color.White,
    unfocusedLabelColor = TextoSecundario,
    cursorColor = Color.White
)

@Composable
private fun EditorTreino(letra: String, onVoltar: () -> Unit) {
    val context = LocalContext.current
    var matricula by rememberSaveable { mutableStateOf("") }
    var aluno by remember { mutableStateOf<AlunoResumo?>(null) }
    val exercicios = remember { mutableStateListOf<Exercicio>() }
    var carregando by remember { mutableStateOf(false) }
    var salvando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var dialogo by remember { mutableStateOf(false) }

    fun buscar() {
        val m = matricula.trim()
        if (m.isEmpty() || !m.all { it.isDigit() }) {
            erro = "Digite a matrícula do aluno (só números)."
            return
        }
        carregando = true
        erro = null
        aluno = null
        exercicios.clear()
        TreinosRepository.buscarAluno(m, onSucesso = { encontrado ->
            TreinosRepository.carregar(encontrado.uid, letra, onSucesso = { lista ->
                aluno = encontrado
                exercicios.addAll(lista)
                carregando = false
            }, onErro = { erro = it; carregando = false })
        }, onErro = { erro = it; carregando = false })
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onVoltar) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
                }
                Text("Treino $letra", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = matricula,
                    onValueChange = { matricula = it; erro = null },
                    label = { Text("Matrícula do aluno") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = campoCores(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { buscar() },
                    modifier = Modifier.size(52.dp).background(AppColors.ButtonDark, RoundedCornerShape(12.dp))
                ) { Icon(Icons.Filled.Search, "Buscar aluno", tint = Color.White) }
            }

            erro?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = AppColors.Error, fontSize = 13.sp)
            }

            if (carregando) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }

            val atual = aluno
            if (atual != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    atual.nome.ifBlank { "Aluno" } + " · matrícula ${atual.matricula}",
                    color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp
                )
                Text(
                    if (exercicios.isEmpty()) "Nenhum exercício neste treino ainda."
                    else "${exercicios.size} exercício(s)",
                    color = TextoSecundario, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(exercicios) { index, ex ->
                        CardExercicio(ex, onRemover = { exercicios.removeAt(index) })
                    }
                }

                Spacer(Modifier.height(12.dp))
                SecondaryButton("Adicionar exercício") { dialogo = true }
                Spacer(Modifier.height(10.dp))
                PrimaryButton(if (salvando) "Salvando..." else "Salvar treino") {
                    if (salvando) return@PrimaryButton
                    salvando = true
                    erro = null
                    TreinosRepository.salvar(atual.uid, letra, exercicios.toList(), onSucesso = {
                        salvando = false
                        Toast.makeText(context, "Treino $letra salvo para ${atual.nome}", Toast.LENGTH_SHORT).show()
                    }, onErro = { erro = it; salvando = false })
                }
                Spacer(Modifier.height(16.dp))
            } else if (!carregando) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Busque o aluno pela matrícula para montar o Treino $letra dele.",
                    color = TextoSecundario, fontSize = 14.sp
                )
            }
        }
    }

    if (dialogo) {
        DialogoNovoExercicio(
            onCancelar = { dialogo = false },
            onAdicionar = { exercicios.add(it); dialogo = false }
        )
    }
}

@Composable
private fun CardExercicio(ex: Exercicio, onRemover: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(Painel, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painterResource(CatalogoExercicios.imagem(context, ex.imagem)),
            contentDescription = null,
            modifier = Modifier.size(52.dp).background(Color.White, RoundedCornerShape(10.dp)).padding(4.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ex.nome, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(ex.resumo, color = TextoSecundario, fontSize = 12.sp)
        }
        IconButton(onClick = onRemover) {
            Icon(Icons.Filled.Delete, "Remover ${ex.nome}", tint = AppColors.Error)
        }
    }
}

@Composable
private fun DialogoNovoExercicio(onCancelar: () -> Unit, onAdicionar: (Exercicio) -> Unit) {
    val context = LocalContext.current
    var escolhido by remember { mutableStateOf<ExercicioCatalogo?>(null) }
    var series by remember { mutableStateOf("4") }
    var repeticoes by remember { mutableStateOf("12") }
    var descanso by remember { mutableStateOf("60") }
    var foco by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = AppColors.Background,
        title = { Text(if (escolhido == null) "Escolha o exercício" else escolhido!!.nome, color = Color.White) },
        text = {
            val atual = escolhido
            if (atual == null) {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(CatalogoExercicios.itens) { _, item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .border(1.dp, AppColors.Stroke, RoundedCornerShape(10.dp))
                                .clickable { escolhido = item; foco = item.focoPadrao }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painterResource(CatalogoExercicios.imagem(context, item.chave)),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).background(Color.White, RoundedCornerShape(8.dp)).padding(3.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(item.nome, color = Color.White, fontSize = 14.sp)
                                Text(item.focoPadrao, color = TextoSecundario, fontSize = 11.sp)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CampoNumero("Séries", series, Modifier.weight(1f)) { series = it }
                        CampoNumero("Repetições", repeticoes, Modifier.weight(1f)) { repeticoes = it }
                    }
                    CampoNumero("Descanso (segundos)", descanso, Modifier.fillMaxWidth()) { descanso = it }
                    OutlinedTextField(
                        value = foco, onValueChange = { foco = it },
                        label = { Text("Foco muscular") }, singleLine = true,
                        colors = campoCores(), modifier = Modifier.fillMaxWidth()
                    )
                    erro?.let { Text(it, color = AppColors.Error, fontSize = 12.sp) }
                }
            }
        },
        confirmButton = {
            val atual = escolhido
            if (atual != null) TextButton(onClick = {
                val s = series.toIntOrNull()
                val r = repeticoes.toIntOrNull()
                val d = descanso.toIntOrNull()
                when {
                    s == null || s !in 1..20 -> erro = "Séries entre 1 e 20."
                    r == null || r !in 1..100 -> erro = "Repetições entre 1 e 100."
                    d == null || d !in 0..600 -> erro = "Descanso entre 0 e 600 segundos."
                    foco.isBlank() -> erro = "Informe o foco muscular."
                    else -> onAdicionar(Exercicio(atual.nome, atual.chave, s, r, d, foco.trim()))
                }
            }) { Text("Adicionar", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = { if (escolhido != null) escolhido = null else onCancelar() }) {
                Text(if (escolhido != null) "Voltar" else "Cancelar", color = TextoSecundario)
            }
        }
    )
}

@Composable
private fun CampoNumero(label: String, valor: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = { novo -> onChange(novo.filter { it.isDigit() }.take(3)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = campoCores(),
        modifier = modifier
    )
}
