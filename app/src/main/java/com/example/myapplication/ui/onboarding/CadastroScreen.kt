package com.example.myapplication.ui.onboarding

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.auth.AuthRepository
import com.example.myapplication.ui.components.AppBackground
import com.example.myapplication.ui.components.AppColors
import com.example.myapplication.ui.components.AppTextField
import com.example.myapplication.ui.components.LogoHeader
import com.example.myapplication.ui.components.PrimaryButton

@Composable
fun CadastroScreen(vm: OnboardingViewModel, onConcluir: () -> Unit) {
    var nome by rememberSaveable { mutableStateOf(vm.nome) }
    var email by rememberSaveable { mutableStateOf("") }
    var matricula by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    var enviado by rememberSaveable { mutableStateOf(false) }
    var carregando by rememberSaveable { mutableStateOf(false) }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }

    val emailOk = AuthRepository.emailValido(email)
    val matriculaOk = AuthRepository.matriculaValida(matricula.trim())
    val senhaOk = senha.length >= AuthRepository.SENHA_MINIMA

    AppBackground(scroll = true) {
        LogoHeader("Olá, cadastre-se aqui")

        AppTextField(
            label = "Nome Completo",
            value = nome,
            onValueChange = { nome = it; erro = null },
            placeholder = "Digite seu nome",
            icon = Icons.Default.Person,
            error = enviado && nome.isBlank()
        )
        Spacer(Modifier.height(12.dp))

        AppTextField(
            label = "E-mail",
            value = email,
            onValueChange = { email = it; erro = null },
            placeholder = "Digite seu e-mail",
            icon = Icons.Default.Email,
            error = enviado && !emailOk,
            errorMessage = if (email.isBlank()) "Preencha este campo." else "Digite um e-mail válido.",
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(12.dp))

        AppTextField(
            label = "Matrícula",
            value = matricula,
            onValueChange = { matricula = it; erro = null },
            placeholder = "Digite sua matrícula",
            icon = Icons.Default.Person,
            error = enviado && !matriculaOk,
            errorMessage = if (matricula.isBlank()) "Preencha este campo." else "A matrícula deve conter apenas números.",
            keyboardType = KeyboardType.Number
        )
        Spacer(Modifier.height(12.dp))

        AppTextField(
            label = "Senha",
            value = senha,
            onValueChange = { senha = it; erro = null },
            placeholder = "Digite sua senha",
            icon = Icons.Default.Lock,
            isPassword = true,
            error = enviado && !senhaOk,
            errorMessage = if (senha.isEmpty()) "Preencha este campo."
                else "A senha precisa ter pelo menos ${AuthRepository.SENHA_MINIMA} caracteres."
        )
        Spacer(Modifier.height(16.dp))

        erro?.let {
            Text(it, color = AppColors.Error, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(8.dp))

        PrimaryButton(if (carregando) "Cadastrando..." else "Cadastrar") {
            if (carregando) return@PrimaryButton
            enviado = true
            if (nome.isBlank() || !emailOk || !matriculaOk || !senhaOk) return@PrimaryButton
            carregando = true
            erro = null
            AuthRepository.cadastrar(
                nome = nome.trim(),
                email = email.trim(),
                matricula = matricula.trim(),
                senha = senha,
                onSucesso = { perfil ->
                    carregando = false
                    vm.register(perfil.nome, perfil.matricula)
                    onConcluir()
                },
                onErro = { mensagem ->
                    carregando = false
                    erro = mensagem
                }
            )
        }
    }
}
