package com.example.myapplication.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.auth.AuthRepository
import com.example.myapplication.auth.PerfilUsuario
import com.example.myapplication.ui.components.AppBackground
import com.example.myapplication.ui.components.AppColors
import com.example.myapplication.ui.components.AppTextField
import com.example.myapplication.ui.components.LogoHeader
import com.example.myapplication.ui.components.PrimaryButton

@Composable
fun LoginScreen(onEntrar: (PerfilUsuario) -> Unit, onEsqueceuSenha: () -> Unit) {
    var identificador by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    var enviado by rememberSaveable { mutableStateOf(false) }
    var carregando by rememberSaveable { mutableStateOf(false) }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }

    val id = identificador.trim()
    val idInvalido = id.isNotEmpty() &&
        (if ('@' in id) !AuthRepository.emailValido(id) else !AuthRepository.matriculaValida(id))

    AppBackground(scroll = true) {
        LogoHeader("Olá, acesse sua conta")

        AppTextField(
            label = "Matrícula ou e-mail",
            value = identificador,
            onValueChange = { identificador = it; erro = null },
            placeholder = "Digite sua matrícula ou e-mail",
            icon = Icons.Default.Person,
            error = enviado && (id.isEmpty() || idInvalido),
            errorMessage = if (id.isEmpty()) "Preencha este campo." else "Digite uma matrícula ou um e-mail válido.",
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(12.dp))

        AppTextField(
            label = "Senha",
            value = senha,
            onValueChange = { senha = it; erro = null },
            placeholder = "Digite sua senha",
            icon = Icons.Default.Lock,
            isPassword = true,
            error = enviado && senha.isBlank()
        )

        TextButton(onClick = onEsqueceuSenha) {
            Text(
                text = "Esqueceu sua senha?",
                color = Color.White,
                fontSize = 12.sp,
                textDecoration = TextDecoration.Underline
            )
        }

        erro?.let {
            Text(
                text = it,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Error, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(16.dp))

        PrimaryButton(if (carregando) "Entrando..." else "Entrar") {
            if (carregando) return@PrimaryButton
            enviado = true
            if (id.isEmpty() || idInvalido || senha.isBlank()) return@PrimaryButton
            carregando = true
            erro = null
            AuthRepository.entrar(
                identificador = id,
                senha = senha,
                onSucesso = { perfil ->
                    carregando = false
                    onEntrar(perfil)
                },
                onErro = { mensagem ->
                    carregando = false
                    erro = mensagem
                }
            )
        }
    }
}
