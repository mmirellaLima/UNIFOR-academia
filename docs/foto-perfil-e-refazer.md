# Foto de perfil no Spark e revisão do questionário

## Comportamento

- A foto é escolhida pelo seletor de imagens do Android. Cancelar mantém a foto atual.
- O app corrige orientação, reduz a imagem para até 512 pixels e comprime como JPEG com limite de 100 KiB, removendo metadados. A preparação ocorre fora da thread da tela.
- A foto fica no documento separado `users/{uid}/perfil/foto`, como Blob no campo `imagem`, com `tipo` e `atualizadoEm`. Não aumenta o documento principal nem as leituras do restante do perfil.
- A mesma conta pode recuperar a foto ao abrir o perfil em outro aparelho. Trocar a foto substitui o documento anterior; erros mantêm a foto exibida. O envio sobrevive à rotação da tela.
- O indicador termina em até 60 segundos; operações já enfileiradas no Firestore podem concluir depois de um aviso de tempo esgotado. Reabrir o perfil permite conferir o resultado.
- Configurações > Refazer questionário solicita confirmação e abre saúde > termos > questionário 2 > conclusão > Configurações. As respostas anteriores do questionário 2 aparecem para edição e são atualizadas conforme o aluno avança. Sair no meio não desfaz as etapas já salvas.
- O modo de revisão não altera o progresso do primeiro cadastro. As respostas de saúde (questionário 1) mantêm a implementação anterior, cuja gravação no Firebase pertence ao responsável por essas telas.
- Corrigida uma falha no rascunho do questionário 2: filhos internos do TextInputLayout têm IDs gerados e agora são ignorados ao procurar nomes de recursos.

## Por que não usa Storage

O grupo decidiu manter o plano Spark. O Firebase Storage exige Blaze; por isso usamos um avatar pequeno no Firestore. Isso atende à função de foto de perfil, mas difere do item “Storage” da divisão original e deve ser explicado ao professor. Não foi criado serviço externo nem alterado o plano.

A alternativa é adequada a avatares pequenos de um trabalho acadêmico, não a um repositório de fotos grandes. O Firestore tem limites de documento e cotas de armazenamento, leituras e escritas no Spark; a foto consome essas cotas. Uma mudança de foto faz uma escrita e abrir o perfil faz uma leitura da foto.

Referências: https://firebase.google.com/docs/firestore/quotas e https://firebase.google.com/docs/storage/android/start

## Ativação e teste real

1. Revisar as regras compartilhadas em `firestore.rules` e publicar a versão conciliada com o grupo. A regra adicionada em `/users/{uid}/perfil/foto` permite apenas ao dono da conta ler/gravar sua foto, valida campos, tipo binário, tamanho e timestamp.
2. Não substituir regras de outros recursos isoladamente nem manter a liberação pública do modo de teste ao usar dados pessoais reais. Esta implementação não publica regras automaticamente.
3. Entrar no app com uma conta fictícia e escolher a foto no perfil. No console, abrir `users > UID > perfil > foto`; o campo `imagem` aparece como bytes, não como uma miniatura no console.
4. Reabrir o perfil e entrar na mesma conta em outro aparelho. Trocar a foto e confirmar que nome, matrícula, objetivos e questionários permanecem presentes.
5. Usar Refazer questionário, alterar uma resposta do questionário 2, concluir e verificar `questionario2.concluido` e a resposta no mesmo usuário.

Não precisa habilitar o Storage, informar cartão ou mudar de plano. Em projetos maiores, recomenda-se isentar o campo binário `imagem` de indexação; ele não é usado em buscas.

## Testes locais

Usam exclusivamente `demo-questionario-unifor`, com Auth na porta 9098 e Firestore na 8088. O teste visual substitui o FirebaseApp padrão por um projeto demo antes de abrir as telas. Não escreve no Firebase real.

```powershell
firebase emulators:start --only auth,firestore --project demo-questionario-unifor --config firebase.emulators.json
./gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.example.myapplication.questionario2
```
