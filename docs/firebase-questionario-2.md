# Questionário 2 no Firebase

## Onde ficam os dados

A segunda parte do questionário usa o usuário autenticado pelo Firebase Authentication.
Cada etapa é salva em `users/{uid}`, no mapa `questionario2.respostas`.
O UID vem da sessão de autenticação, nunca de um nome, matrícula ou valor digitado no formulário.

Exemplo de estrutura:

```text
users/{uid}
  nome, email, matricula, papel, objetivos ... (campos existentes, preservados)
  questionario2
    versao: 1
    concluido: false ou true
    atualizadoEm: timestamp do servidor
    concluidoEm: timestamp do servidor, somente depois de concluir
    respostas
      origem: { opcoes: [instagram, outro], outro: Evento }
      motivo: { opcoes: [preco], outro: '' }
      frequencia: { diasPorSemana: 3 }
      inatividade: { tempoSemExercicios: Dois meses }
      experiencia: { jaPraticou: false }
      lesao: { resposta: true, detalhes: ... }
      dor: { resposta: false, detalhes: '' }
      habitos: { fuma: false, ingereAlcool: false }
      cirurgia: { resposta: false, detalhes: '' }
```

## Fluxo

- Ao abrir uma etapa, o app carrega as respostas do aluno no Firestore.
- Um rascunho local ainda não enviado tem prioridade sobre a resposta remota nessa mesma conta.
- Próximo valida a resposta, salva somente a etapa atual usando merge e avança após a confirmação do Firebase.
- Sem login, o questionário solicita a entrada na conta; não usa uma conta anônima ou compartilhada.
- Erros de conexão ou permissão mostram Tentar novamente e não exibem sucesso falso.
- Um envio sem confirmação após 15 segundos mantém o rascunho e permite tentar novamente.
  O SDK pode ter enfileirado esse envio; repetir atualiza o mesmo documento, sem criar cópias de respostas.
- Na conclusão, uma transação verifica as nove etapas e marca concluido antes de abrir o Perfil.
- Editar uma resposta invalida a conclusão anterior até concluir novamente.
- Dados antigos de detalhes não são enviados quando a resposta é Não.
- Rascunhos são separados por UID e etapa. Os rascunhos globais antigos não são importados para outra conta.

Essa integração não altera o questionário 1, as telas dos colegas, o login nem a navegação geral de retomada do cadastro.

## Regras e console

O arquivo `firestore.rules` existente já contém as regras propostas para `users/{uid}`:
o próprio usuário autenticado pode ler/atualizar seu documento, sem alterar o papel.
É necessário conferir que essas regras foram publicadas no console antes de usar respostas reais de saúde.
A integração e os testes não publicam regras nem alteram o projeto Firebase real.

Para conferir manualmente, use uma conta de teste sua, preencha as telas e abra:
Firestore Database → Dados → users → UID do aluno → questionario2 → respostas.
Confira que nome, matrícula e objetivos continuam presentes. Entre novamente na mesma conta e reabra as etapas.

## Testes locais sem dados reais

`RespostaQuestionario2Test` testa os formatos e validações dos nove tipos de resposta.
`Questionario2RepositoryEmulatorTest` usa FirebaseApp nomeado, projeto `demo-questionario-unifor`
e somente emuladores locais de Auth/Firestore. Testa merge, leitura, conclusão, foto e bloqueio entre contas.
As regras usadas pelo emulador são o `firestore.rules` do repositório.

Iniciar serviços locais:

```text
npx firebase-tools emulators:start --only auth,firestore --project demo-questionario-unifor --config firebase.emulators.json
```

Executar os testes com um emulador Android aberto:

```text
gradlew testDebugUnitTest
gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.myapplication.questionario2.Questionario2RepositoryEmulatorTest
```

As portas locais são 9098 (Auth) e 8088 (Firestore). O código de produção não aponta para esses emuladores.
