package com.example.myapplication.ui.progresso

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.R
import com.example.myapplication.navigation.DemoSession
import com.example.myapplication.progresso.MedidaCorporal
import com.example.myapplication.progresso.PerfilMedidas
import com.example.myapplication.progresso.PeriodoProgresso
import com.example.myapplication.progresso.ProgressoRepository
import com.example.myapplication.treinos.CatalogoExercicios
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import com.example.myapplication.ui.components.AppColors

private val AzulClaro = Color(0xFF85B2FF)
private val periodos = PeriodoProgresso.entries

@Composable
fun ProgressoScreen(
    refreshKey: Int = 0,
    onVoltar: () -> Unit = {},
    onInicio: () -> Unit = {},
    onTreinos: () -> Unit = {},
    onPerfil: () -> Unit = {},
    onChat: () -> Unit = {},
    onExercicio: (Exercicio) -> Unit = {}
) {
    val context = LocalContext.current
    var periodoIndex by rememberSaveable { mutableIntStateOf(1) }
    var recarregar by remember { mutableIntStateOf(0) }
    var carregando by remember { mutableStateOf(true) }
    var erroMensagem by remember { mutableStateOf<String?>(null) }

    var perfil by remember { mutableStateOf<PerfilMedidas?>(null) }
    var medidas by remember { mutableStateOf<List<MedidaCorporal>>(emptyList()) }
    var treinos by remember { mutableStateOf<Map<String, List<Exercicio>>>(emptyMap()) }
    var execucoes by remember { mutableStateOf<List<TreinosRepository.Execucao>>(emptyList()) }
    var mostrarDialogMedidas by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey, recarregar) {
        carregando = true
        erroMensagem = null
        val hoje = ProgressoRepository.hoje()
        val desde = ProgressoRepository.deslocarData(hoje, -365)

        ProgressoRepository.carregarPerfilMedidas(
            onSucesso = { p ->
                perfil = p
                if (p != null) {
                    val sessao = DemoSession(context)
                    if (p.peso != null && p.peso > 0.0) sessao.weightDecimal = p.peso
                    if (p.alturaCm != null && p.alturaCm > 0) sessao.height = p.alturaCm
                }
            }
        )
        ProgressoRepository.carregarHistoricoMedidas(
            onSucesso = { lista ->
                medidas = lista
                carregando = false
            },
            onErro = { msg ->
                erroMensagem = msg
                carregando = false
            }
        )
        TreinosRepository.carregarTodosMeus(
            onSucesso = { mapa -> treinos = mapa },
            onErro = {}
        )
        TreinosRepository.carregarExecucoesDesde(
            desde = desde,
            onSucesso = { listaExec -> execucoes = listaExec },
            onErro = {}
        )
    }

    val periodo = periodos[periodoIndex.coerceIn(periodos.indices)]
    val hoje = remember(refreshKey, recarregar) { ProgressoRepository.hoje() }
    val pesoFallback = perfil?.peso ?: DemoSession(context).displayWeightDecimal.takeIf { !ProgressoRepository.usuarioLogado() }
    val resumo = remember(periodo, hoje, medidas, execucoes, treinos, perfil, pesoFallback) {
        ProgressoRepository.calcularResumo(
            periodo = periodo,
            hoje = hoje,
            medidas = medidas,
            execucoes = execucoes,
            treinos = treinos,
            pesoPerfil = pesoFallback,
            massaPerfil = perfil?.massaMuscular,
            gorduraPerfil = perfil?.percentualGordura
        )
    }
    val recentes = remember(execucoes, treinos) {
        ProgressoRepository.exerciciosAnteriores(execucoes, treinos, limite = 5)
    }

    Box(Modifier.fillMaxSize().background(AppColors.Background)) {
        Image(
            painter = painterResource(R.drawable.bg_shapes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 24.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "Voltar",
                        tint = Color.White,
                        modifier = Modifier.clickable { onVoltar() }
                    )
                    Icon(
                        Icons.Default.AccountCircle,
                        "Perfil",
                        tint = Color.LightGray,
                        modifier = Modifier.size(36.dp).clickable { onPerfil() }
                    )
                }
                Text("Meus Resultados", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                Text("Acompanhe seus resultados e veja o quanto você evoluiu.", color = Color.White, fontSize = 12.sp)

                if (erroMensagem != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = erroMensagem.orEmpty(),
                        color = Color(0xFFFFB4AB),
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(20.dp))
                Titulo("Histórico")
                Seletor(periodoIndex) { periodoIndex = it }
                Spacer(Modifier.height(12.dp))

                Row(
                    Modifier.fillMaxWidth().cartao().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Indicador(Icons.Default.FitnessCenter, "Treinos realizados", resumo.treinos, resumo.varTreinos, Modifier.weight(1f))
                    Indicador(
                        Icons.Default.MonitorWeight,
                        "Peso atual",
                        resumo.peso,
                        resumo.varPeso,
                        Modifier.weight(1f).clickable { mostrarDialogMedidas = true }
                    )
                    Indicador(Icons.Default.LocalFireDepartment, "Calorias gastas", resumo.kcal, resumo.varKcal, Modifier.weight(1f))
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Evolução do peso", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(
                        modifier = Modifier
                            .background(AppColors.Primary, RoundedCornerShape(50))
                            .clickable { mostrarDialogMedidas = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Registrar medidas", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))

                Column(Modifier.fillMaxWidth().cartao().padding(12.dp)) {
                    if (resumo.pesosGrafico.isEmpty()) {
                        Text(
                            text = if (carregando) "Carregando evolução..." else "Registre seu peso para acompanhar o gráfico de evolução.",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp)
                        )
                    } else {
                        GraficoPeso(resumo.pesosGrafico)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (resumo.datasGrafico.size == 1) Arrangement.Center else Arrangement.SpaceBetween
                        ) {
                            resumo.datasGrafico.forEach {
                                Text(it, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Metrica(
                        Icons.Default.FitnessCenter,
                        "Massa muscular",
                        resumo.massa,
                        resumo.varMassa,
                        Modifier.weight(1f).clickable { mostrarDialogMedidas = true }
                    )
                    Metrica(
                        Icons.Default.Percent,
                        "Percentual de gordura",
                        resumo.gordura,
                        resumo.varGordura,
                        Modifier.weight(1f).clickable { mostrarDialogMedidas = true }
                    )
                }

                Spacer(Modifier.height(20.dp))
                Titulo("Treinos anteriores")
                if (recentes.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().cartao().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum exercício concluído ainda.",
                            color = Color.LightGray,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    recentes.forEach { ex ->
                        TreinoAnterior(
                            nome = ex.nome,
                            series = ex.series,
                            imagem = CatalogoExercicios.imagem(context, ex.imagem)
                        ) { onExercicio(ex) }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            BarraInferior(onInicio = onInicio, onTreinos = onTreinos, onPerfil = onPerfil, onChat = onChat)
        }
    }

    if (mostrarDialogMedidas) {
        RegistrarMedidasDialog(
            ultimaMedida = resumo.ultimaMedida,
            onDismiss = { mostrarDialogMedidas = false },
            onSalvo = { novoPeso ->
                DemoSession(context).weightDecimal = novoPeso
                mostrarDialogMedidas = false
                recarregar++
                Toast.makeText(context, "Medidas salvas com sucesso!", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun RegistrarMedidasDialog(
    ultimaMedida: MedidaCorporal?,
    onDismiss: () -> Unit,
    onSalvo: (Double) -> Unit
) {
    var pesoTxt by remember { mutableStateOf(ultimaMedida?.peso?.let { ProgressoRepository.formatarDecimal(it) }.orEmpty()) }
    var massaTxt by remember { mutableStateOf(ultimaMedida?.massaMuscular?.let { ProgressoRepository.formatarDecimal(it) }.orEmpty()) }
    var gorduraTxt by remember { mutableStateOf(ultimaMedida?.percentualGordura?.let { ProgressoRepository.formatarDecimal(it) }.orEmpty()) }
    var erro by remember { mutableStateOf<String?>(null) }
    var salvando by remember { mutableStateOf(false) }

    val coresCampo = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = AzulClaro,
        unfocusedBorderColor = AppColors.Primary,
        focusedLabelColor = AzulClaro,
        unfocusedLabelColor = Color.LightGray,
        cursorColor = Color.White
    )

    AlertDialog(
        onDismissRequest = { if (!salvando) onDismiss() },
        containerColor = AppColors.Background,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Registrar medidas", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pesoTxt,
                    onValueChange = { pesoTxt = it; erro = null },
                    label = { Text("Peso atual (kg) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = coresCampo,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = massaTxt,
                    onValueChange = { massaTxt = it; erro = null },
                    label = { Text("Massa muscular (kg) — opcional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = coresCampo,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gorduraTxt,
                    onValueChange = { gorduraTxt = it; erro = null },
                    label = { Text("Percentual de gordura (%) — opcional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = coresCampo,
                    modifier = Modifier.fillMaxWidth()
                )
                if (erro != null) {
                    Text(erro.orEmpty(), color = Color(0xFFFFB4AB), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !salvando,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                onClick = {
                    val peso = parseNumero(pesoTxt)
                    val massa = if (massaTxt.isBlank()) null else parseNumero(massaTxt)
                    val gordura = if (gorduraTxt.isBlank()) null else parseNumero(gorduraTxt)
                    if (massaTxt.isNotBlank() && massa == null) {
                        erro = "Massa muscular inválida."
                        return@Button
                    }
                    if (gorduraTxt.isNotBlank() && gordura == null) {
                        erro = "Percentual de gordura inválido."
                        return@Button
                    }
                    val erroValidacao = ProgressoRepository.validarMedida(peso, massa, gordura)
                    if (erroValidacao != null) {
                        erro = erroValidacao
                        return@Button
                    }
                    salvando = true
                    ProgressoRepository.registrarMedida(
                        peso = peso!!,
                        massaMuscular = massa,
                        percentualGordura = gordura,
                        onSucesso = {
                            salvando = false
                            onSalvo(peso)
                        },
                        onErro = { msg ->
                            salvando = false
                            erro = msg
                        }
                    )
                }
            ) {
                Text(if (salvando) "Salvando..." else "Salvar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(enabled = !salvando, onClick = onDismiss) {
                Text("Cancelar", color = Color.LightGray)
            }
        }
    )
}

private fun parseNumero(texto: String): Double? =
    texto.trim().replace(",", ".").toDoubleOrNull()

private fun Modifier.cartao() = this
    .background(AppColors.Background, RoundedCornerShape(16.dp))
    .border(1.dp, AppColors.Primary, RoundedCornerShape(16.dp))

@Composable
private fun Titulo(texto: String) {
    Text(texto, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Seletor(selecionado: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(AppColors.Background, RoundedCornerShape(50))
            .border(1.dp, AppColors.Primary, RoundedCornerShape(50))
    ) {
        periodos.forEachIndexed { i, p ->
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (i == selecionado) AppColors.Primary else Color.Transparent, RoundedCornerShape(50))
                    .semantics { selected = i == selecionado }
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    p.rotulo,
                    color = if (i == selecionado) Color.White else Color.Gray,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun Indicador(icone: ImageVector, rotulo: String, valor: String, variacao: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icone, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(rotulo, color = Color.White, fontSize = 10.sp, textAlign = TextAlign.Center)
        Text(valor, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(variacao, color = AzulClaro, fontSize = 8.sp, textAlign = TextAlign.Center, lineHeight = 10.sp)
    }
}

@Composable
private fun Metrica(icone: ImageVector, rotulo: String, valor: String, variacao: String, modifier: Modifier) {
    Column(modifier.cartao().padding(12.dp)) {
        Icon(icone, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(rotulo, color = Color.White, fontSize = 10.sp)
        Text(valor, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(variacao, color = AzulClaro, fontSize = 9.sp)
    }
}

@Composable
private fun GraficoPeso(pontos: List<Float>) {
    val min = pontos.min() - 2f
    val max = pontos.max() + 2f
    Row(Modifier.fillMaxWidth().height(150.dp)) {
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Text("%.0f".format(max), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("%.0f".format((max + min) / 2), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("%.0f".format(min), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.fillMaxSize()) {
            fun y(v: Float) = size.height - (v - min) / (max - min) * size.height
            drawLine(Color.White, Offset(0f, 0f), Offset(0f, size.height), 2f)
            drawLine(Color.White, Offset(0f, size.height), Offset(size.width, size.height), 2f)
            if (pontos.size == 1) {
                drawCircle(AppColors.Primary, radius = 8f, center = Offset(size.width / 2f, y(pontos[0])))
            } else {
                val passo = size.width / (pontos.size - 1)
                for (i in 0 until pontos.size - 1) {
                    drawLine(
                        AppColors.Primary,
                        Offset(i * passo, y(pontos[i])),
                        Offset((i + 1) * passo, y(pontos[i + 1])),
                        5f,
                        StrokeCap.Round
                    )
                }
                pontos.forEachIndexed { i, v ->
                    drawCircle(AzulClaro, radius = 5f, center = Offset(i * passo, y(v)))
                }
            }
        }
    }
}

@Composable
private fun TreinoAnterior(nome: String, series: Int, @DrawableRes imagem: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().cartao().clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(imagem),
            contentDescription = nome,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(nome, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "$series sets  >",
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.background(AppColors.Primary, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun BarraInferior(onInicio: () -> Unit, onTreinos: () -> Unit, onPerfil: () -> Unit, onChat: () -> Unit) {
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        factory = { context ->
            android.view.LayoutInflater.from(context).inflate(R.layout.flow_bottom_navigation, null) as android.view.ViewGroup
        },
        update = { bar ->
            com.example.myapplication.navigation.LegacyNavigation.bindBar(
                bar, 1, listOf(onInicio, {}, onChat, onTreinos, onPerfil)
            )
        }
    )
}
