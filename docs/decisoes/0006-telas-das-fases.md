# 0006 — Telas das fases 1 a 3: tentativa, aviso, relatório e o que se salva

- **Status:** proposta
- **Data:** 2026-12-12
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
  Volta para a Preparação com o motivo no topo.
- A interrompida **depois** da primeira nota certa é salva como "não conta", com os eventos brutos
  (regra 5) e o resumo só das notas tocadas (`AlinhadorModoEspera.resultadoAteAgora`). Antes da
  primeira nota certa, a execução ainda não começou (ADR 0004): nada é salvo.
- O pedal: a tentativa nota se o pedal de sustentação (CC64, de 64 a 127) ficou abaixado depois da
  primeira nota certa, ou estava abaixado nela. Não vai para o resumo salvo (nem o JSON nem o esquema
  mudam): só o relatório logo depois da execução o usa.

### 3. O aviso discreto
- Tecla errada: diz a tecla **tocada**, não a esperada (o aluno confere no livro). Tecla preta:
  meio tom acima da esperada é o sustenido dela, meio tom abaixo é o bemol; as outras pelo nome
  padrão (dó♯, mi♭, fá♯, sol♯, si♭).
- Depois de `mostrar_a_nota_apos_erradas` (2) teclas erradas **na mesma nota esperada**, diz a nota
  e o dedo; com as mãos juntas, também a mão. A contagem é por nota esperada.
- Adiantada: se a mão ainda devia a nota do passo, "pulou" essa nota; se já tinha tocado, "não
  esperou" a outra mão. Num par das mãos juntas (a mesma nota nas duas mãos), entre a primeira e a
  segunda tecla, as duas notas continuam pendentes; o aviso usa o mesmo palpite do alinhador para
  saber qual mão já tocou (`AlinhadorModoEspera.devidas`).

### 4. O relatório
- Dicas por prioridade: notas (só na não aprovada) > sincronia (fase 3, alerta do ADR 0004) > pedal.
  A principal pode não existir. **Força fora da disputa:** no modo espera, a força não gera achado
  (nota do professor), então ela aparece sempre, como referência, nas fases que informam a igualdade
  de força: cada dedo em % da média dos dedos da mão, com a frase do professor. Isso difere do
  "notas > sincronia > força > pedal" dos critérios: a força nunca seria a dica, só ocuparia o lugar.
- "Não aprovada: faltou uma nota" só quando uma nota a mais aprovaria.
- Consolidar: depois de `consolidar_apos_reprovadas_seguidas` (3) reprovadas seguidas, só numa
  reprovada de fase não concluída. Nas mãos juntas, a mão com menos acerto de primeira (empate: a
  direita).
- A execução que não conta não tem relatório: a tela Tocando mostra o motivo e oferece começar de
  novo.

### 5. Navegação
- A tela à vista fica no ViewModel, sem biblioteca de navegação: girar o celular ou ir para o
  segundo plano não perde a execução, e os blocos têm um coletor só. Se o Android matar o processo,
  o app volta ao Início (a execução em curso se perde, como no Parar).
- Os coletores se inscrevem antes de o Tocando aparecer (`CoroutineStart.UNDISPATCHED`): os blocos não
  têm replay.
- Tudo roda na main thread (alinhar uma nota é rápido), menos salvar e ler o banco, em
  `Dispatchers.IO`, uma execução por vez.
- Continuar: a Preparação da fase atual (a seguinte, se esta execução concluiu a fase); com todas as
  fases concluídas, o Início.

## Consequências
- O relatório de uma execução antiga, refeito a partir do banco, não sabe do pedal.
- Uma desconexão e reconexão muito rápidas podem passar despercebidas (o `StateFlow` do estado do
  piano guarda só o último valor), e a sequência dos blocos continua entre conexões, sem buraco. O
  risco é pequeno (o cabo teria de voltar em milissegundos) e fica registrado.
- Os textos que o codificador escreveu (não os do professor) estão listados no PR, para revisão.
