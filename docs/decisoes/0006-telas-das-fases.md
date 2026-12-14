# 0006 — Telas das fases 1 a 3: tentativa, aviso, relatório e o que se salva

- **Status:** proposta
- **Data:** 2026-12-12 (revista em 2026-12-14, ciclos 2 e 3 da revisão)
- **Iteração:** 2, parte C (US-02 a US-05)

## Contexto
- As partes A e B deixaram prontos, no `:core`, o alinhamento do modo espera (ADR 0004), a gravação
  dos eventos brutos, o veredito e o progresso (ADR 0005). Faltavam as telas Início, Preparação,
  Tocando e Relatório, e as regras que só elas usam: o aviso discreto, o relatório, quando encerrar
  uma execução e o que salvar quando ela é interrompida.
- Os textos que dependem da execução vêm do professor (BACKLOG, US-02 a US-05) e ficam no
  `feedback_pt.json`; os números, no `progression.json` (regra 4).
- Sem Android SDK nas sessões: o `:app` só compila e testa no CI.

## Decisão

### 1. Onde fica cada coisa
- `:core`, pacote `feedback`: `TextosDeFeedback` (lê e confere o `feedback_pt.json`: cada texto que o
  código usa existe e tem exatamente os marcadores que o código preenche), os nomes das notas,
  `AvisoDoTocando`, `Relatorio` e os textos do Início e da Preparação.
- `:core`, pacote `sessao`: `TentativaNoModoEspera` (do Começar ao fim: grava, alinha, avisa, decide
  quando termina) e `Mundo` (o exercício, as fases e os textos; confere ao abrir que cada fase do modo
  espera tem os textos de que precisa).
- `:app`: `FluxoDasFases` (a tela à vista, os coletores do piano, salvar em `Dispatchers.IO`),
  dentro do `FasesViewModel`, e as telas, que só desenham.

### 2. A tentativa
- Termina na última nota; é **interrompida** (não conta) se o piano desconecta ou se a sequência dos
  blocos pula (parte do que foi tocado não chegou), **na hora**, sem esperar o fim: depois de um buraco,
  o alinhamento já não é confiável.
- É **encerrada e descartada**, como no Parar, ao passar de `duracao_maxima_da_execucao_min` desde o
  Começar (conferido a cada segundo e a cada bloco) ou ao passar de 95% do teto de tamanho do formato
  (`FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS`, ADR 0005). Os 95% são uma constante técnica, no
  código: um bloco do piano tem bem menos que os 5% restantes, então a gravação nunca chega ao teto.
  Volta para a Preparação com o motivo no topo. Um teste confere a folga: abaixo do limiar, o maior
  bloco possível, com o maior cabeçalho, ainda cabe no teto.
- A interrompida **depois** da primeira nota certa é salva como "não conta", com os eventos brutos
  (regra 5) e o resumo só das notas tocadas (`AlinhadorModoEspera.resultadoAteAgora`). Antes da
  primeira nota certa, a execução ainda não começou (ADR 0004): nada é salvo, e o texto não fala em
  "não conta" nem na repetição ("O piano desconectou. Quando ele voltar, toque em Começar de
  novo."; nos blocos perdidos, "Parte do que você tocou não chegou ao app (não foi erro seu).
  Quando quiser, toque em Começar de novo.", texto do professor no ciclo 2, aplicado no ciclo 3).
- Texto e salvar usam **o mesmo critério** de "começou" (senior, ciclo 3): há nota para guardar
  (`resultadoAteAgora` não é `null`). Nas mãos juntas, a primeira tecla do primeiro par já conta:
  entra como a nota da mão mais perto dela. Antes, o texto seguia `comecou` e o salvar, o resultado,
  e os dois podiam discordar.
- O pedal: a tentativa nota se o pedal de sustentação (CC64, de 64 a 127) ficou abaixado depois da
  primeira nota certa, ou estava abaixado numa nota certa. Não vai para o resumo salvo (nem o JSON
  nem o esquema mudam): só o relatório logo depois da execução o usa. **Limite:** o pedal abaixado
  antes do Começar e mantido parado até o fim não envia nenhum evento durante a tentativa, então não
  é percebido (o app não pergunta ao piano o estado do pedal).
- A tela Tocando mostra a posição no padrão, "Nota 3 de 8": o passo que o alinhador espera dentro do
  grupo (`AlinhadorModoEspera.posicaoNoGrupo`); nas mãos juntas, o passo das duas mãos. O aluno vê
  que o app parou esperando a nota certa e, quando ele erra e segue, que o app pulou para
  acompanhar (a ressincronia do ADR 0004, seção 9).

### 3. O aviso discreto
- Tecla errada: diz a tecla **tocada**, não a esperada (o aluno confere no livro). Tecla preta:
  meio tom acima da esperada é o sustenido dela, meio tom abaixo é o bemol; as outras pelo nome
  padrão (dó♯, mi♭, fá♯, sol♯, si♭).
- Depois de `mostrar_a_nota_apos_erradas` (2) teclas erradas **na mesma nota esperada**, diz a nota
  e o dedo; com as mãos juntas, também a mão. A contagem é por nota esperada.
- Mãos cruzadas (a mesma nota da esperada, em outra oitava, que só é errada com a esquerda acima da
  direita): o aviso é sempre o das mãos cruzadas, e essas teclas não contam para mostrar a nota
  (professor, ciclo 2). No Hanon, cada passo das mãos juntas é um par da mesma nota, e o par nunca dá
  mãos cruzadas (a mais grave é sempre da esquerda); o aviso só aparece em passos com notas
  diferentes nas duas mãos.
- O aviso de tecla errada fica até a próxima nota certa, na mesma letra da repetição (usuario, ciclo 2).
  A linha reserva três linhas (senior, ciclo 3): o maior aviso, o "não esperou" com o que fazer,
  passa de duas numa tela estreita, e o Parar não pode pular.
- Erra e segue (ciclo 3): enquanto o alinhador não sabe se o aluno seguiu em frente, as teclas
  seguintes não mudam o aviso (ficam `Pendente`) nem contam para mostrar a nota; a ressincronia é
  uma nota certa (o aviso some); se a sequência quebra, as teclas guardadas chegam ao aviso em ordem
  (`Reavaliadas`) e contam como erradas.
- Adiantada: se a mão ainda devia a nota do passo, "pulou" essa nota; se já tinha tocado, "não
  esperou" a outra mão. Num par das mãos juntas (a mesma nota nas duas mãos), entre a primeira e a
  segunda tecla, as duas notas continuam pendentes; o aviso usa o mesmo palpite do alinhador para
  saber qual mão já tocou (`AlinhadorModoEspera.devidas`).

### 4. O relatório
- Dicas por prioridade: notas (só na não aprovada; nas mãos juntas, a dica das duas mãos) > sincronia
  (fase 3, alerta do ADR 0004) > pedal. A principal pode não existir.
- **Volume fora da disputa:** no modo espera, o volume dos dedos não gera achado (nota do
  professor). Ele aparece **só na aprovada** (ciclo 2), como referência, nas fases que informam a
  igualdade de força: cada dedo em % da média dos dedos da mão, arredondado ao múltiplo de
  `arredondar_volume_pct` (5) mais próximo, com a frase do professor. Isso difere do "notas >
  sincronia > força > pedal" dos critérios: o volume nunca seria a dica, só ocuparia o lugar.
- "Não aprovada por uma nota" só quando uma nota a mais aprovaria. Na não aprovada, logo abaixo das
  notas de primeira, "Para aprovar: 31 de 32." (o menor número de acertos que aprova, calculado de
  `acerto_primeira_minimo`: `Fase.acertosParaAprovar`). A Preparação mostra o mesmo critério ("Para
  passar de fase", com o que é uma aprovada e quantas seguidas: "Aprovada: pelo menos 31 das 32
  notas certas de primeira. Para passar de fase: 3 aprovadas seguidas."; nas mãos juntas,
  "somando as duas mãos"), menos na revisão, em que não há fase a passar.
- Ao concluir a última fase, o progresso é só "Fases 1 a 3 concluídas. …" (usuario, ciclo 3): o
  "Fase 3 concluída." antes dele repetia a mesma coisa.
- "Onde errou: em todas as repetições." quando errou em todas (com mais de uma repetição).
- Consolidar: depois de `consolidar_apos_reprovadas_seguidas` (3) reprovadas seguidas, só numa
  reprovada de fase não concluída. É a **dica principal**, no lugar da dica de notas; sincronia e
  pedal vão para "Também". Nas mãos juntas, a mão com menos acerto de primeira (empate: a esquerda,
  professor, ciclo 2).
- A execução que não conta não tem relatório: a tela Tocando mostra o motivo e oferece começar de
  novo.

### 5. Navegação
- A tela à vista fica no ViewModel, sem biblioteca de navegação: girar o celular ou ir para o
  segundo plano não perde a execução, e os blocos têm um coletor só. Se o Android matar o processo,
  o app volta ao Início (a execução em curso se perde, como no Parar).
- Os coletores se inscrevem antes de o Tocando aparecer (`CoroutineStart.UNDISPATCHED`): os blocos não
  têm replay.
- O Job do acompanhamento é criado (e guardado) antes de os coletores rodarem: se um deles trocar
  de tela já na inscrição, é ele que é cancelado. Um teste com uma fonte cujos blocos têm replay
  (fora do contrato) confere que nada desta tentativa continua rodando (senior, ciclo 3).
- Tudo roda na main thread (alinhar uma nota é rápido), menos salvar e ler o banco, em
  `Dispatchers.IO`, uma execução por vez. **Salvar não é cancelado** (`NonCancellable`, que envolve
  também a espera pela vez, o `withLock`): sair da tela no meio não perde uma execução tocada até o
  fim. A falha ao salvar ("não foi possível salvar…,
  então ela não conta") é separada da falha ao montar o relatório depois de salvar ("A execução foi
  salva, mas não foi possível montar o relatório…").
- A tela fica acesa no Tocando, no Salvando, na interrompida e no Relatório (usuario, ciclo 3): o
  aluno está ao piano. O título "Hoje" do Início só aparece com o bloco (senior, ciclo 3).
- Botões (usuario, ciclo 2): no Início, "Abrir a fase N" (e, com todas concluídas, o bloco
  "Revisão" com "Revisar a fase N"), para não haver dois "Começar" seguidos. No Relatório, sai o
  "Continuar", que parecia avançar de fase: quando esta execução concluiu a fase e há uma próxima,
  "Ir para a fase N" (a Preparação dela) e De novo; nos outros casos, De novo e Voltar ao Início.

## Consequências
- O relatório de uma execução antiga, refeito a partir do banco, não sabe do pedal.
- Uma desconexão e reconexão muito rápidas podem passar despercebidas (o `StateFlow` do estado do
  piano guarda só o último valor), e a sequência dos blocos continua entre conexões, sem buraco. O
  risco é pequeno (o cabo teria de voltar em milissegundos) e fica registrado.
- Os textos que o codificador escreveu (não os do professor) estão listados no PR, para revisão.
