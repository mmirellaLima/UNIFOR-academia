package com.example.myapplication.ui.progresso

import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.myapplication.onboarding.AlturaActivity
import com.example.myapplication.perfil.FotoPerfilRepository
import com.example.myapplication.progresso.MedidaCorporal
import com.example.myapplication.progresso.PerfilMedidas
import com.example.myapplication.progresso.PeriodoProgresso
import com.example.myapplication.progresso.ProgressoRepository
import com.example.myapplication.progresso.SentidoVariacao
import com.example.myapplication.treinos.CatalogoExercicios
import com.example.myapplication.treinos.Exercicio
import com.example.myapplication.treinos.TreinosRepository
import com.example.myapplication.ui.components.AppColors
import com.google.firebase.auth.FirebaseAuth
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val AzulClaro = Color(0xFF85B2FF)
private val GradeSutil = Color(0x33FFFFFF)
private val VerdePositivo = Color(0xFF90FF63)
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

    var avatarBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var perfil by remember { mutableStateOf<PerfilMedidas?>(null) }
    var perfilCarregado by remember { mutableStateOf(false) }
    var medidasCarregadas by remember { mutableStateOf(false) }
    var medidaInicialSemeada by remember { mutableStateOf(false) }
    var medidas by remember { mutableStateOf<List<MedidaCorporal>>(emptyList()) }
    var treinos by remember { mutableStateOf<Map<String, List<Exercicio>>>(emptyMap()) }
    var execucoes by remember { mutableStateOf<List<TreinosRepository.Execucao>>(emptyList()) }

    var medidaEmEdicao by remember { mutableStateOf<MedidaCorporal?>(null) }
    var mostrarDialogMedidas by remember { mutableStateOf(false) }
    var medidaParaExcluir by remember { mutableStateOf<MedidaCorporal?>(null) }
    var historicoExpandido by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(refreshKey, recarregar) {
        carregando = true
        erroMensagem = null
        perfilCarregado = false
        medidasCarregadas = false
        val hoje = ProgressoRepository.hoje()
        val desde = ProgressoRepository.deslocarData(hoje, -365)

        FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
            FotoPerfilRepository().carregar(uid).addOnSuccessListener { bytes ->
                avatarBitmap = bytes?.let {
                    BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap()
                }
            }
        }

        ProgressoRepository.carregarPerfilMedidas(
            onSucesso = { p ->
                perfil = p
                perfilCarregado = true
                if (p != null) {
                    val sessao = DemoSession(context)
                    if (p.peso != null && p.peso > 0.0) sessao.weightDecimal = p.peso
                    if (p.alturaCm != null && p.alturaCm > 0) sessao.height = p.alturaCm
                }
            },
            onErro = { perfilCarregado = true }
        )
        ProgressoRepository.carregarHistoricoMedidas(
            onSucesso = { lista ->
                medidas = lista
                medidasCarregadas = true
                carregando = false
            },
            onErro = { msg ->
                erroMensagem = msg
                medidasCarregadas = true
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

    val sessaoLocal = remember(context, refreshKey, recarregar) { DemoSession(context) }
    val pesoCadastro = perfil?.pesoDoCadastro ?: sessaoLocal.displayWeightDecimal.takeIf { it > 0.0 }
    val alturaCadastro = perfil?.alturaCm ?: sessaoLocal.displayHeight.takeIf { it > 0 }

    // Garante que o peso inicial do cadastro exista como ponto "inicial" no histórico
    LaunchedEffect(perfilCarregado, medidasCarregadas, medidas, pesoCadastro) {
        if (perfilCarregado && medidasCarregadas && medidas.none { it.inicial } && !medidaInicialSemeada && pesoCadastro != null) {
            medidaInicialSemeada = true
            ProgressoRepository.garantirMedidaInicial(
                pesoInicial = pesoCadastro,
                dataCadastro = perfil?.dataCadastro,
                onCriada = { criada ->
                    medidas = ProgressoRepository.ordenarMedidas(medidas + criada)
                }
            )
        }
    }

    val periodo = periodos[periodoIndex.coerceIn(periodos.indices)]
    val hoje = remember(refreshKey, recarregar) { ProgressoRepository.hoje() }
    val pesoFallback = perfil?.peso ?: pesoCadastro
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
    var pontoSelecionado by remember(periodo, resumo.pontosGrafico) {
        mutableIntStateOf((resumo.pontosGrafico.lastIndex).coerceAtLeast(0))
    }
    val recentes = remember(execucoes, treinos) {
        ProgressoRepository.exerciciosAnteriores(execucoes, treinos, limite = 5)
    }

    fun abrirRegistro(medida: MedidaCorporal? = null) {
        medidaEmEdicao = medida
        mostrarDialogMedidas = true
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
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap!!,
                            contentDescription = "Perfil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .border(1.dp, AppColors.Primary, CircleShape)
                                .clickable { onPerfil() }
                        )
                    } else {
                        Icon(
                            Icons.Default.AccountCircle,
                            "Perfil",
                            tint = Color.LightGray,
                            modifier = Modifier.size(36.dp).clickable { onPerfil() }
                        )
                    }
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
                    Indicador(
                        Icons.Default.FitnessCenter,
                        "Treinos realizados",
                        resumo.treinos,
                        resumo.varTreinos,
                        resumo.sentidoTreinos,
                        Modifier.weight(1f)
                    )
                    Indicador(
                        Icons.Default.MonitorWeight,
                        "Peso atual",
                        resumo.peso,
                        resumo.varPeso,
                        resumo.sentidoPeso,
                        Modifier.weight(1f).clickable { abrirRegistro(null) }
                    )
                    Indicador(
                        Icons.Default.LocalFireDepartment,
                        "Calorias gastas",
                        resumo.kcal,
                        resumo.varKcal,
                        resumo.sentidoKcal,
                        Modifier.weight(1f)
                    )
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
                            .clickable { abrirRegistro(null) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Registrar", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))

                Column(Modifier.fillMaxWidth().cartao().padding(12.dp)) {
                    if (resumo.pontosGrafico.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (carregando) "Carregando evolução..."
                                else "Registre seu peso para acompanhar o gráfico de evolução.",
                                color = Color.LightGray,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            if (!carregando) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { abrirRegistro(null) },
                                    border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Primary)
                                ) {
                                    Text("Registrar primeira medida", color = AzulClaro, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        val ativo = resumo.pontosGrafico.getOrNull(pontoSelecionado.coerceIn(resumo.pontosGrafico.indices))
                        if (ativo != null) {
                            DetalhePontoGrafico(
                                medida = ativo,
                                onEditar = { abrirRegistro(ativo) }
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        GraficoPeso(
                            pontos = resumo.pontosGrafico,
                            selecionado = pontoSelecionado.coerceIn(resumo.pontosGrafico.indices),
                            onSelecionar = { pontoSelecionado = it }
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth().padding(start = 34.dp),
                            horizontalArrangement = if (resumo.datasGrafico.size == 1) Arrangement.Center else Arrangement.SpaceBetween
                        ) {
                            resumo.datasGrafico.forEach {
                                Text(it, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (resumo.pontosGrafico.size == 1) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Adicione registros em outras datas para ver a curva de evolução.",
                                color = Color.LightGray,
                                fontSize = 10.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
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
                        resumo.sentidoMassa,
                        Modifier.weight(1f).clickable { abrirRegistro(null) }
                    )
                    Metrica(
                        Icons.Default.Percent,
                        "Percentual de gordura",
                        resumo.gordura,
                        resumo.varGordura,
                        resumo.sentidoGordura,
                        Modifier.weight(1f).clickable { abrirRegistro(null) }
                    )
                }

                if (medidas.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Column(Modifier.fillMaxWidth().cartao().padding(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { historicoExpandido = !historicoExpandido },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Registros salvos (${medidas.size})",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Icon(
                                imageVector = if (historicoExpandido) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (historicoExpandido) "Recolher histórico" else "Expandir histórico",
                                tint = AzulClaro
                            )
                        }
                        if (historicoExpandido) {
                            Spacer(Modifier.height(8.dp))
                            ProgressoRepository.ordenarMedidas(medidas).reversed().forEachIndexed { idx, item ->
                                if (idx > 0) HorizontalDivider(color = GradeSutil, modifier = Modifier.padding(vertical = 6.dp))
                                LinhaHistoricoMedida(
                                    medida = item,
                                    onEditar = { abrirRegistro(item) },
                                    onExcluir = { medidaParaExcluir = item }
                                )
                            }
                        }
                    }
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
            medidaInicial = medidaEmEdicao,
            ultimaMedida = resumo.ultimaMedida,
            pesoInicialCadastro = pesoCadastro,
            alturaInicialCadastro = alturaCadastro,
            medidasExistentes = medidas,
            onDismiss = { mostrarDialogMedidas = false },
            onSalvo = { pesoMaisRecente ->
                if (pesoMaisRecente > 0.0) DemoSession(context).weightDecimal = pesoMaisRecente
                mostrarDialogMedidas = false
                recarregar++
                Toast.makeText(context, "Medidas salvas com sucesso!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    medidaParaExcluir?.let { alvo ->
        AlertDialog(
            onDismissRequest = { medidaParaExcluir = null },
            containerColor = AppColors.Background,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = { Text("Excluir registro?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remover a medida de ${ProgressoRepository.formatarDataBr(alvo.data)} (${ProgressoRepository.formatarDecimal(alvo.peso)} kg)?")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error),
                    onClick = {
                        medidaParaExcluir = null
                        ProgressoRepository.excluirMedida(
                            documentoId = alvo.id,
                            onSucesso = { novoPeso ->
                                if (novoPeso != null) DemoSession(context).weightDecimal = novoPeso
                                recarregar++
                                Toast.makeText(context, "Registro removido.", Toast.LENGTH_SHORT).show()
                            },
                            onErro = { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                ) { Text("Excluir", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { medidaParaExcluir = null }) {
                    Text("Cancelar", color = Color.LightGray)
                }
            }
        )
    }
}

@Composable
private fun DetalhePontoGrafico(medida: MedidaCorporal, onEditar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x260047FF), RoundedCornerShape(10.dp))
            .clickable { onEditar() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            val tituloData = if (medida.inicial) {
                "Início (${ProgressoRepository.formatarDataBr(medida.data)})"
            } else {
                ProgressoRepository.formatarDataBr(medida.data)
            }
            Text(
                text = "$tituloData · ${ProgressoRepository.formatarDecimal(medida.peso)} kg",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            val extras = buildList {
                medida.massaMuscular?.let { add("Massa: ${ProgressoRepository.formatarDecimal(it)} kg") }
                medida.percentualGordura?.let { add("Gordura: ${ProgressoRepository.formatarDecimal(it)}%") }
            }
            if (extras.isNotEmpty()) {
                Text(extras.joinToString(" · "), color = AzulClaro, fontSize = 10.sp)
            }
        }
        Icon(Icons.Default.Edit, contentDescription = "Editar medida", tint = AzulClaro, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun LinhaHistoricoMedida(
    medida: MedidaCorporal,
    onEditar: () -> Unit,
    onExcluir: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onEditar() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            val tituloData = if (medida.inicial) {
                "Início (${ProgressoRepository.formatarDataBr(medida.data)})"
            } else {
                ProgressoRepository.formatarDataBr(medida.data)
            }
            Text(
                text = "$tituloData — ${ProgressoRepository.formatarDecimal(medida.peso)} kg",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
            val detalhes = buildList {
                medida.massaMuscular?.let { add("Massa: ${ProgressoRepository.formatarDecimal(it)} kg") }
                medida.percentualGordura?.let { add("Gordura: ${ProgressoRepository.formatarDecimal(it)}%") }
            }
            if (detalhes.isNotEmpty()) {
                Text(detalhes.joinToString(" · "), color = AzulClaro, fontSize = 10.sp)
            }
        }
        IconButton(onClick = onEditar, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Edit, contentDescription = "Editar", tint = AzulClaro, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onExcluir, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Excluir", tint = Color(0xFFFFB4AB), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun RegistrarMedidasDialog(
    medidaInicial: MedidaCorporal?,
    ultimaMedida: MedidaCorporal?,
    pesoInicialCadastro: Double?,
    alturaInicialCadastro: Int?,
    medidasExistentes: List<MedidaCorporal>,
    onDismiss: () -> Unit,
    onSalvo: (Double) -> Unit
) {
    val context = LocalContext.current
    val base = medidaInicial ?: ultimaMedida
    val pesoInicial = medidaInicial?.peso
        ?: if (medidasExistentes.isEmpty()) pesoInicialCadastro else base?.peso ?: pesoInicialCadastro
    var dataIso by remember { mutableStateOf(medidaInicial?.data ?: ProgressoRepository.hoje()) }
    var pesoTxt by remember { mutableStateOf(pesoInicial?.let { ProgressoRepository.formatarDecimal(it) }.orEmpty()) }
    var massaTxt by remember { mutableStateOf(base?.massaMuscular?.let { ProgressoRepository.formatarDecimal(it) }.orEmpty()) }
    var gorduraTxt by remember { mutableStateOf(base?.percentualGordura?.let { ProgressoRepository.formatarDecimal(it) }.orEmpty()) }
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

    fun abrirSeletorData() {
        val atual = runCatching { LocalDate.parse(dataIso, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrElse { LocalDate.now() }
        DatePickerDialog(
            context,
            { _, ano, mes, dia ->
                val escolhida = LocalDate.of(ano, mes + 1, dia).format(DateTimeFormatter.ISO_LOCAL_DATE)
                dataIso = escolhida
                erro = null
            },
            atual.year,
            atual.monthValue - 1,
            atual.dayOfMonth
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
            show()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!salvando) onDismiss() },
        containerColor = AppColors.Background,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Text(if (medidaInicial != null) "Editar medida" else "Registrar medidas", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val infoCadastro = buildList {
                    pesoInicialCadastro?.let { add("Peso: ${ProgressoRepository.formatarDecimal(it)} kg") }
                    alturaInicialCadastro?.let { add("Altura: ${AlturaActivity.formatHeight(it)} m") }
                }
                if (infoCadastro.isNotEmpty()) {
                    Text(
                        text = "Medidas iniciais do cadastro — ${infoCadastro.joinToString(" · ")}",
                        color = AzulClaro,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x260047FF), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AppColors.Primary, RoundedCornerShape(8.dp))
                        .clickable(enabled = !salvando) { abrirSeletorData() }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Data do registro", color = Color.LightGray, fontSize = 11.sp)
                        Text(ProgressoRepository.formatarDataBr(dataIso), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Icon(Icons.Default.DateRange, contentDescription = "Escolher data", tint = AzulClaro)
                }
                OutlinedTextField(
                    value = pesoTxt,
                    onValueChange = { pesoTxt = it; erro = null },
                    label = { Text("Peso (kg) *") },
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
                    val erroData = ProgressoRepository.validarData(dataIso)
                    if (erroData != null) {
                        erro = erroData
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
                        data = dataIso,
                        documentoId = medidaInicial?.id,
                        onSucesso = { pesoAtualizado ->
                            salvando = false
                            onSalvo(pesoAtualizado)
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

private fun prefixoSentido(sentido: SentidoVariacao): String = when (sentido) {
    SentidoVariacao.SUBIU -> "↑ "
    SentidoVariacao.DESCEU -> "↓ "
    SentidoVariacao.ESTAVEL -> ""
}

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
private fun Indicador(
    icone: ImageVector,
    rotulo: String,
    valor: String,
    variacao: String,
    sentido: SentidoVariacao,
    modifier: Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icone, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(rotulo, color = Color.White, fontSize = 10.sp, textAlign = TextAlign.Center)
        Text(valor, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
            text = prefixoSentido(sentido) + variacao,
            color = if (sentido == SentidoVariacao.SUBIU) VerdePositivo else AzulClaro,
            fontSize = 8.sp,
            textAlign = TextAlign.Center,
            lineHeight = 10.sp
        )
    }
}

@Composable
private fun Metrica(
    icone: ImageVector,
    rotulo: String,
    valor: String,
    variacao: String,
    sentido: SentidoVariacao,
    modifier: Modifier
) {
    Column(modifier.cartao().padding(12.dp)) {
        Icon(icone, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(rotulo, color = Color.White, fontSize = 10.sp)
        Text(valor, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            text = prefixoSentido(sentido) + variacao,
            color = if (sentido == SentidoVariacao.SUBIU) VerdePositivo else AzulClaro,
            fontSize = 9.sp
        )
    }
}

@Composable
private fun GraficoPeso(
    pontos: List<MedidaCorporal>,
    selecionado: Int,
    onSelecionar: (Int) -> Unit
) {
    val valores = pontos.map { it.peso.toFloat() }
    val minValor = valores.min()
    val maxValor = valores.max()
    val margem = ((maxValor - minValor) * 0.2f).coerceAtLeast(1.5f)
    val min = (minValor - margem).coerceAtLeast(0f)
    val max = maxValor + margem
    val meio = (max + min) / 2f
    val usarDecimal = (max - min) < 6f
    fun rotuloY(v: Float) = if (usarDecimal) ProgressoRepository.formatarDecimal(v.toDouble()) else "%.0f".format(v)

    Row(Modifier.fillMaxWidth().height(160.dp)) {
        Column(
            Modifier.width(30.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Text(rotuloY(max), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(rotuloY(meio), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(rotuloY(min), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(pontos) {
                    detectTapGestures { toque ->
                        if (pontos.size <= 1) {
                            onSelecionar(0)
                            return@detectTapGestures
                        }
                        val padH = 10.dp.toPx()
                        val larguraUtil = (size.width - padH * 2).coerceAtLeast(1f)
                        val passo = larguraUtil / (pontos.size - 1)
                        val maisProximo = pontos.indices.minByOrNull { i ->
                            abs((padH + i * passo) - toque.x)
                        } ?: 0
                        onSelecionar(maisProximo)
                    }
                }
        ) {
            val padH = 10.dp.toPx()
            val padV = 10.dp.toPx()
            val larguraUtil = (size.width - padH * 2).coerceAtLeast(1f)
            val alturaUtil = (size.height - padV * 2).coerceAtLeast(1f)
            fun y(v: Float) = padV + alturaUtil - ((v - min) / (max - min)) * alturaUtil
            fun x(i: Int) = if (pontos.size == 1) size.width / 2f else padH + (i.toFloat() / (pontos.size - 1)) * larguraUtil

            // Linhas de grade horizontais sutis
            drawLine(GradeSutil, Offset(0f, padV), Offset(size.width, padV), 1f)
            drawLine(GradeSutil, Offset(0f, padV + alturaUtil / 2f), Offset(size.width, padV + alturaUtil / 2f), 1f)
            // Eixos X e Y
            drawLine(Color.White, Offset(0f, 0f), Offset(0f, size.height), 2f)
            drawLine(Color.White, Offset(0f, size.height), Offset(size.width, size.height), 2f)

            val coordenadas = valores.mapIndexed { i, v -> Offset(x(i), y(v)) }

            if (coordenadas.size >= 2) {
                val linhaPath = Path().apply {
                    moveTo(coordenadas.first().x, coordenadas.first().y)
                    for (i in 1 until coordenadas.size) lineTo(coordenadas[i].x, coordenadas[i].y)
                }
                val areaPath = Path().apply {
                    addPath(linhaPath)
                    lineTo(coordenadas.last().x, size.height)
                    lineTo(coordenadas.first().x, size.height)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(AppColors.Primary.copy(alpha = 0.32f), Color.Transparent),
                        startY = padV,
                        endY = size.height
                    )
                )
                drawPath(
                    path = linhaPath,
                    color = AppColors.Primary,
                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Guia vertical do ponto selecionado
            val idxAtivo = selecionado.coerceIn(coordenadas.indices)
            val pontoAtivo = coordenadas[idxAtivo]
            drawLine(
                color = AzulClaro.copy(alpha = 0.45f),
                start = Offset(pontoAtivo.x, padV),
                end = Offset(pontoAtivo.x, size.height),
                strokeWidth = 2f
            )

            // Pontos da curva
            coordenadas.forEachIndexed { i, c ->
                if (i == idxAtivo) {
                    drawCircle(AppColors.Primary.copy(alpha = 0.35f), radius = 14f, center = c)
                    drawCircle(AppColors.Primary, radius = 8f, center = c)
                    drawCircle(Color.White, radius = 4f, center = c)
                } else {
                    drawCircle(AppColors.Primary, radius = 6f, center = c)
                    drawCircle(AzulClaro, radius = 3.5f, center = c)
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
