package com.example.myapplication.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthRepositoryTest {

    @Test
    fun mascaraEmailsDeTamanhosDiferentes() {
        assertEquals("luca*******@gmail.com", AuthRepository.mascararEmail("lucas.silva@gmail.com"))
        assertEquals("an***@unifor.br", AuthRepository.mascararEmail("ana12@unifor.br"))
        assertEquals("a**@unifor.br", AuthRepository.mascararEmail("abc@unifor.br"))
        assertEquals("*@unifor.br", AuthRepository.mascararEmail("a@unifor.br"))
        assertEquals("semarroba", AuthRepository.mascararEmail("semarroba"))
    }
}
