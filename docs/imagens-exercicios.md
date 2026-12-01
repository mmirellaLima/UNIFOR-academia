# Imagens dos exercícios (catálogo de treinos)

O admin monta os treinos escolhendo exercícios de um catálogo (`treinos/Exercicio.kt`,
`CatalogoExercicios`). A foto de cada exercício é o arquivo `app/src/main/res/drawable/ex_<chave>.png`.
**Não precisa mudar código:** basta salvar o PNG com o nome certo e compilar de novo.
Enquanto o arquivo não existir, o app mostra um ícone genérico de halter.

## Como gerar no Gemini

1. Abra o Gemini e cole o **prompt base** + a linha do exercício.
2. Baixe a imagem, recorte quadrada, reduza para **256×256 px** e salve como PNG com o nome da tabela.
3. Coloque em `app/src/main/res/drawable/` e rode o app.

**Prompt base** (mesmo estilo das fotos que já existem: supino, rosca e ombros):

> Ilustração simples e limpa de uma pessoa fazendo o exercício abaixo numa academia, vista de lado,
> roupa de treino preta e branca, traço de ilustração vetorial com sombreamento leve, fundo totalmente
> branco, sem texto, sem logotipo, enquadramento quadrado com a pessoa e o aparelho centralizados.
> Exercício:

| Arquivo | Exercício (completar o prompt com) | Já existe? |
|---|---|---|
| `ex_supino_maquina.png` | supino na máquina sentado | ✅ |
| `ex_rosca_biceps.png` | rosca bíceps com halteres, em pé | ✅ |
| `ex_desenvolvimento_ombros.png` | desenvolvimento de ombros com halteres, sentado | ✅ |
| `ex_agachamento.png` | agachamento livre com barra nas costas | ❌ |
| `ex_leg_press.png` | leg press 45 graus | ❌ |
| `ex_cadeira_extensora.png` | cadeira extensora | ❌ |
| `ex_mesa_flexora.png` | mesa flexora, deitado de bruços | ❌ |
| `ex_stiff.png` | stiff com barra, pernas quase estendidas | ❌ |
| `ex_panturrilha.png` | elevação de panturrilha em pé na máquina | ❌ |
| `ex_puxada_frontal.png` | puxada frontal na polia alta, sentado | ❌ |
| `ex_remada_baixa.png` | remada baixa sentada no cabo | ❌ |
| `ex_triceps_polia.png` | tríceps na polia com corda, em pé | ❌ |
| `ex_elevacao_lateral.png` | elevação lateral com halteres, em pé | ❌ |
| `ex_abdominal.png` | abdominal crunch deitado no colchonete | ❌ |

Para incluir um exercício novo no catálogo, adicione uma linha em `CatalogoExercicios.itens`
(chave, nome, foco muscular padrão) e a imagem `ex_<chave>.png`.
