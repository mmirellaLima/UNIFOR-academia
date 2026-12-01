# Chat MoemIA Fit (RF13)

## Como funciona

- O chat **MoemIA Fit** (`ChatActivity`, `ChatRepository` e `MoemIaService`) salva o histórico por usuário no Firestore em `users/{uid}/chat/{id}` e carrega o contexto real do aluno (nome, medidas, objetivos, alertas do Questionário 1, treinos A–D e aulas disponíveis).
- Quando a chave `GEMINI_API_KEY` está configurada em `local.properties`, o app envia a conversa para a **Gemini Interactions API v1** (`POST https://generativelanguage.googleapis.com/v1/interactions`) usando o modelo `gemini-4-hydrogen`.
- Caso `GEMINI_API_KEY` esteja vazia ou ocorra falha de rede/API, o app responde automaticamente com o **assistente local inteligente** usando os mesmos dados reais do aluno, sem travar nem exigir configuração obrigatória para testes.

## Como ativar a Gemini API no seu computador (opcional)

1. Gere uma chave gratuita no Google AI Studio: https://aistudio.google.com/apikey
2. Abra o arquivo `local.properties` na raiz do projeto (este arquivo não vai para o GitHub) e adicione:

```properties
GEMINI_API_KEY=SUA_CHAVE_AQUI
```

3. Recompile o app pelo Android Studio (`Sync Project` + `Run`).
