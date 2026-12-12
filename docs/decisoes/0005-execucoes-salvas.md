# 0005 — Execuções salvas: o que é "evento bruto", o formato e o Room

- **Status:** proposta
- **Data:** 2026-12-12
- **Iteração:** 2, parte B (T2.4 e a regra 5 do CLAUDE.md)

## Contexto
- Regra 5 do CLAUDE.md: "cada execução salva os eventos MIDI originais, para recalcular métricas quando
  o algoritmo melhorar".
- Hoje o `LeitorMidi` (ADR 0002) descarta pitch bend, aftertouch, troca de timbre, SysEx e tempo real.
  Guardar só os `MidiEvent` lidos perderia isso, e um erro do próprio leitor ficaria gravado.
- O `LeitorMidi` tem estado: *running status* (um `0x90` e depois só pares de dados, por minutos),
  mensagem dividida entre dois blocos, SysEx em andamento. Quem começa a ler no meio do fluxo, sem esse
  estado, perde as notas até o próximo byte de status.
- No `onSend`, nada pode bloquear (ADR 0002, §5). O fluxo de eventos tem buffer de 1024 com
  `DROP_OLDEST`, que perde em silêncio se o coletor ficar para trás.
- A parte C (telas Preparação, Tocando e Relatório) vai salvar cada execução e precisa saber em que
  fase o aluno está. Esta parte não muda nenhuma tela.
- Sessões de desenvolvimento sem Android SDK e sem o Maven do Google: o `:app` só compila no CI.

## Decisão

### 1. Evento bruto = o bloco de bytes como chegou no `onSend`
- O bruto é cada **bloco** que o Android entrega no `onSend` (`BlocoMidi`: os bytes copiados e o
  instante), sem interpretação: inclusive o que o leitor descarta e os bytes de *active sensing*.
- Por que blocos, e não as mensagens já separadas pelo leitor: se o leitor tiver um erro (de
  enquadramento, de running status), os blocos permitem ler de novo com o leitor corrigido. Mensagens
  já separadas gravariam o erro.
- Para um leitor que começa no meio do fluxo, o estado do leitor vira dado: `EstadoDoLeitorMidi`
  (status em vigor, mensagem começada com o instante e o primeiro dado, dados de mensagem do sistema a
  descartar, dentro de SysEx), com as combinações conferidas. `LeitorMidi(estadoInicial)` continua
  exatamente de onde outro leitor estava, e `LeitorMidi.estado()` não aloca no caso comum (só o running
  status): os estados prontos são indexados por um `Int` com sentinela, sem encaixotar os status acima
  de 127 (um teste mede a alocação). Um teste começa a leitura em cada bloco de uma execução com
  running status, mensagens divididas, SysEx, pitch bend e *active sensing* no meio de uma mensagem, e
  confere que os eventos são os mesmos.

### 2. Onde se lê: na porta, e de novo na gravação
- **`NoteSource` ganha `blocos: SharedFlow<BlocoRecebido>` ao lado de `eventos`.** Não "tudo vira bruto
  com a leitura no coletor".
- Na thread do MIDI, o `ReceptorMidi` (no `:core`) faz, por bloco: guarda o estado do leitor, copia os
  bytes, lê os eventos (publicados em `eventos`, para Testar o piano) e devolve o `BlocoRecebido`
  (sequência, bloco, estado de antes), publicado em `blocos`. A cópia é de dezenas de bytes; o `tryEmit`
  nunca espera.
- Por que a leitura fica na porta: o estado do leitor depende de **todos** os bytes desde que a porta
  abriu. Um coletor que começa no meio (a tela Tocando, uma gravação) não tem como reconstruí-lo; o
  leitor da porta tem. O estado de antes, em cada bloco, é o que deixa a gravação começar a qualquer
  momento.
- **Precisão de tempo:** igual nos dois caminhos. O instante é o do `onSend` (domínio de
  `System.nanoTime()`), guardado no bloco; o evento leva o instante do bloco em que a mensagem
  começou, como antes.
- **O que se avalia é o que se grava.** O `GravadorMidi` (no `:core`) cria o leitor dele com o estado
  de antes do primeiro bloco e devolve, a cada bloco, os eventos que **ele** leu; a parte C passa esses
  eventos ao alinhador. Reproduzir a gravação usa o mesmo leitor sobre os mesmos bytes, então dá os
  mesmos eventos e o mesmo resultado (testado com o alinhador numa execução da fase 3 com erros e mãos
  desencontradas). Com dois fluxos independentes, uma perda em um e não no outro faria o relatório
  diferir do recálculo.
- `eventos` continua para Testar o piano, sem mudança naquela tela.
- O teclado virtual (`FakeNoteSource`) gera os bytes de cada toque (`bytesDoEvento`, o inverso do
  leitor) e passa pelo mesmo `ReceptorMidi`.

### 3. Perdas contadas, nunca em silêncio
- Cada fonte numera os blocos (`AtomicLong`, um contador para todas as conexões). O buffer de `blocos`
  continua com 1024 e `DROP_OLDEST` (a thread do MIDI nunca espera), mas o `GravadorMidi` conta os
  buracos na sequência: `blocosPerdidos` vai na gravação e nos metadados da execução.
- Um bloco com sequência que não avança (fora de ordem, entre duas conexões) é gravado e não conta
  como perda.
- **Uma execução com blocos perdidos não conta** (§6): o que se avaliou pode não ser o que o aluno
  tocou.
- Dimensão: um piano manda de poucos a algumas centenas de blocos por segundo (notas, meio-pedal,
  *active sensing* a cada 300 ms). 1024 blocos cobrem alguns segundos de um coletor parado. A posição
  da perda não é guardada, só o total.

### 4. Formato binário (`FormatoMidiBruto`, versão 1)
Tudo em gzip; por dentro:

| Campo | Tamanho |
|---|---|
| assinatura `PCMB` | 4 bytes |
| versão (1) | 1 byte |
| estado inicial do leitor: status em vigor (0 = nenhum), sinais (mensagem começada, tem primeiro dado, dentro de SysEx), primeiro dado, dados a descartar e, com mensagem começada, o instante dela | 4 bytes + varint com sinal |
| blocos perdidos | varint |
| quantidade de blocos | varint |
| cada bloco: delta do instante desde o bloco anterior (o primeiro, desde o início), tamanho (1 a 65536) e os bytes | varint com sinal + varint + bytes |

- Varint LEB128 de até 64 bits; "com sinal" é *zigzag*. Instantes em nanossegundos, **a partir do
  início da execução** (o `System.nanoTime()` absoluto não vale depois de reiniciar o celular); um bloco
  que chegou antes do início, ou fora de ordem, tem delta negativo.
- A leitura recusa, com o motivo em pt-BR (`GravacaoInvalidaException`): gzip corrompido, assinatura
  ou versão desconhecida, estado impossível, bloco vazio ou grande demais, varint de mais de 64 bits,
  bytes faltando ou sobrando.
- Tamanho: uma execução sintética da fase 3 (64 notas, *active sensing*) ocupa cerca de 250 bytes; o
  Hanon completo, cerca de 700. Execuções reais (forças e tempos irregulares) devem ficar em poucos KB.
- **Teto: toda gravação aceita tem de voltar do banco.** O Android lê cada linha numa `CursorWindow` de
  cerca de 2 MB; um BLOB maior é salvo, mas não volta (`SQLiteBlobTooBigException`), e a gravação se
  perderia sem aviso. Por isso:
  - a gravação descomprimida tem no máximo **1,5 MiB** (`MAXIMO_DE_BYTES_DESCOMPRIMIDOS`): `codificar`
    recusa o que passar disso, e `decodificar` para de descomprimir ali (um gzip corrompido não esgota
    a memória). Comprimida, mesmo incomprimível, ela fica abaixo de 1,8 MB (testado com bytes
    aleatórios);
  - `RepositorioRoom.salvar` recusa, com o motivo, eventos brutos acima de **1,8 MB**
    (`MAXIMO_DE_BYTES_DOS_EVENTOS_BRUTOS`): a segunda barreira, no lugar em que o limite existe. Um
    teste com o Room salva e lê de volta um BLOB de exatamente 1,8 MB.
- **Quanto cabe, no pior caso medido:** 300 blocos por segundo com intervalos irregulares, quase todos
  de meio-pedal com valores aleatórios, mais notas e *active sensing*: cerca de 138 KB por minuto
  descomprimido (99 KB comprimido). **Cabem cerca de 11 minutos:** 10 minutos ocupam cerca de 1,4 MB
  dos 1,57 MB, e 12 não cabem (os dois testados). Com 100 blocos por segundo, cabem cerca de 30
  minutos.
- **A parte C põe um teto de duração de 10 minutos** numa execução (acima do Hanon completo no modo
  espera) e a encerra ao atingi-lo, antes de salvar. O histórico nunca lê o BLOB; só
  `eventosBrutos(id)` lê, um por vez.
- Versão nova do formato = número novo; o app continua lendo as antigas.

### 5. Metadados de cada execução
`MetadadosDaExecucao`: versão do app (`build-<n>`), nome do piano (`null` sem nome), versão do formato,
**versão das regras do alinhador** (`AlinhadorModoEspera.VERSAO_DAS_REGRAS`, hoje 1: suba sempre que
os mesmos eventos passarem a dar outro resultado) e blocos perdidos. Com eles, uma versão futura sabe
quais execuções recalcular.

### 6. O que se guarda de cada execução
- `Execucao`: exercício (`hanon-01`), fase, `inicioEpochMs` (relógio de parede, **só para a data no
  histórico**; medir continua com o `instanteNs` dos eventos), **situação**, a marca **concluiu a
  fase** (§7), resumo, eventos brutos e metadados. O acerto na primeira tentativa sai do resumo (não
  há coluna para ele).
- **Situação** (`SituacaoDaExecucao`): aprovada, reprovada ou **não conta**, com o motivo: eventos
  perdidos (`blocosPerdidos > 0`) ou piano desconectado no meio (a parte C informa). Se as duas coisas
  aconteceram, o motivo guardado é a desconexão. Quem decide é o `:core`, ao montar a execução
  (`execucaoDoModoEspera`); a que não conta tem os eventos brutos guardados como as outras (regra 5).
- **O veredito é permanente.** É o que o aluno viu, pela regra da fase naquele momento. Se o
  `progression.json` mudar depois, as execuções antigas não mudam de situação, nem a marca de fase
  concluída (§7).
- `ResumoDoModoEspera`, em JSON com `"versao": 1` e `"modo": "espera"`: notas, acertadas na primeira, por
  mão e por grupo, teclas erradas, teclas antes de começar, repetições, mudanças de oitava, força média
  por dedo, coeficiente de variação por mão e a sincronia (só na fase que a informa, ou `null`). O que é
  de cada nota (tecla, força, instante) fica de fora: recalcula-se dos eventos brutos.
- `execucaoDoModoEspera(...)` monta tudo isso no `:core`; o `:app` só informa a versão do app, o nome do
  piano, o relógio de parede e se o piano desconectou.

### 7. Progresso por mundo: calculado, sem tabela, com a conclusão congelada
- **Concluir a fase é decidido ao salvar.** Quando uma execução conclui a fase pela regra em vigor
  naquele momento (a fase ainda não estava concluída e, com ela, há `execucoes_seguidas` aprovadas
  seguidas), ela é gravada com a marca **concluiu a fase** (`Fase.concluiCom`). Só uma aprovada leva a
  marca, e só a primeira que conclui.
- **Fase concluída = existe uma execução dela com a marca.** Mudar `execucoes_seguidas` depois não tira
  a fase de quem a concluiu (de 3 para 4) nem a dá retroativamente (de 3 para 2: as duas aprovadas
  salvas antes não concluem; a próxima aprovada conclui). Assim "recuar não é perder" (PLANO §3) vale
  também para mudanças nos dados.
- **A contagem "N de 3"** (aprovadas seguidas) continua pela regra em vigor, e só interessa para a
  fase ainda não concluída. Com a regra baixada, a contagem pode chegar a "2 de 2" numa fase ainda não
  concluída (falta a próxima aprovada); a parte C precisa tratar esse caso no texto.
- **"Não conta" não entra em nenhuma contagem**: não soma nem zera as aprovadas seguidas, nem as
  reprovadas seguidas (as 3 reprovadas que trazem a sugestão de consolidar, PLANO §5).
  `SituacaoDaFase` informa as duas contagens.
- **Fase atual = a seguinte à maior fase concluída** (a 1 sem nenhuma; a última, se ela foi
  concluída). Como a conclusão é permanente, a fase atual nunca volta. Recuo (tocar uma fase anterior
  para consolidar) e nivelamento (começar mais adiante) vão precisar de um registro próprio: esta regra
  não diz que os suporta.
- **Os números das fases são permanentes:** as execuções guardam o número. Fases novas só entram no
  fim; nunca se renumera nem se tira uma fase do meio. Números que não existem no `progression.json`
  são ignorados, só como defesa.
- O histórico de cada fase vem das execuções salvas, **na ordem em que foram salvas** (o id), não pelo
  relógio de parede, que o aluno pode mudar.
- **Recalcular vereditos:** não se faz. O único recálculo admissível seria para corrigir um erro do
  app, e só para dar uma fase, nunca para tirar, com aviso ao aluno; fica para quando for preciso. Os
  eventos brutos e as versões (§5) permitem fazê-lo.
- Por que não uma tabela `ProgressoMundo`: o progresso é função das execuções; uma tabela seria um
  segundo lugar para manter em dia, com risco de divergir, e precisaria de migração a cada regra nova.
  A consulta é pequena (fase, situação e marca de algumas centenas de linhas). Se surgir um estado que
  não sai das execuções (recuo, nivelamento, o aluno escolher a fase à mão), cria-se a tabela com uma
  migração.

### 8. Repositório: interface no `:core`, Room fino no `:app`
- `RepositorioDeExecucoes` (`suspend`): `salvar`, `historico(exercicio, fase)` (sem os eventos brutos),
  `eventosBrutos(id)` e `registrosPorFase(exercicio)` (situação e marca de cada execução). Duas
  extensões no `:core` sobre a interface, que a implementação não pode sobrescrever:
  `progressoDoMundo(exercicio, progressao)` e `salvarDoModoEspera(...)`, que lê o histórico da fase,
  monta a execução (veredito e marca) e salva. Supõe uma execução salva por vez.
- **O app salva só por `salvarDoModoEspera`.** `execucaoDoModoEspera` (que recebe o histórico da fase
  à mão) e `RepositorioDeExecucoes.salvar` (que aceita uma execução já montada) exigem
  `@OptIn(MontagemManualDaExecucao::class)`, um `@RequiresOptIn` de nível ERROR: com um histórico
  errado, a marca de fase concluída sairia errada sem aviso, e ela é permanente. Só os testes, os
  repositórios e o próprio `salvarDoModoEspera` fazem o opt-in.
- Testes do `:core` com um repositório em memória; as funções `suspend` rodam sem a biblioteca de
  corrotinas (um `rodar { }` de teste).
- No `:app`: Room 2.8.5, uma tabela `execucao` (colunas com nome fixo; índice em `exercicio, fase`;
  eventos brutos em BLOB; o histórico não carrega o BLOB). A situação vai como texto
  (`SituacaoDaExecucao.codigo`: `aprovada`, `reprovada`, `nao_conta_eventos_perdidos`,
  `nao_conta_piano_desconectado`); um código desconhecido é recusado na leitura. `RepositorioRoom` faz
  tudo em `Dispatchers.IO`, inclusive o JSON do resumo. `DadosDoNucleo` lê o `progression.json` uma
  vez, também em `Dispatchers.IO`. Os dois ficam no `PianoCoachApp`, criados sob demanda; montar o
  banco não faz IO.
- Sem `Config` (latência): é da Iteração 3.

### 9. Build: KSP com o Kotlin embutido do AGP 9
- O AGP 9 compila Kotlin sem o plugin `kotlin-android`. O KSP suporta esse modo desde a 2.3.1 (com uma
  correção na 2.3.10); usamos a **2.3.15**, que exige KGP 2.2.10+ e Gradle 8.13+. O AGP 9.0–9.5 só
  restringe o KSP a pelo menos 2.2.10-2.0.2.
- Como o AGP (ADR 0001), o KSP entra no `buildscript` da raiz **só quando o `:app` está no build**
  (`symbol-processing-gradle-plugin`, do Maven Central), e o `:app` aplica `id("com.google.devtools.ksp")`
  sem versão. Assim um build sem SDK não precisa resolvê-lo, e ele fica no mesmo classpath do AGP e do
  Kotlin, como a documentação do AGP 9 recomenda para escolher a versão do KSP.
- O esquema é exportado pelo **plugin do Room** (`androidx.room`, `room-gradle-plugin` 2.8.5), também no
  `buildscript` da raiz só com o `:app`: `room { schemaDirectory(app/schemas) }`, com
  `exportSchema = true`. O plugin configura o KSP (no lugar do argumento `room.schemaLocation`). O
  esquema de cada versão do banco é versionado no git, e um passo do CI falha se o esquema gerado não
  for o versionado (mostra o arquivo gerado no log). Nunca `fallbackToDestructiveMigration`.
- O esquema da versão 1 mudou antes de qualquer banco existir (nenhum caminho do app abre o banco até
  a parte C): sem migração. Daqui em diante, mudar o esquema exige subir a versão.

### 10. Teste do Room de verdade
- `RepositorioRoomTest` (Robolectric 4.18.1, JUnit 4, banco em memória) em `:app:testDebugUnitTest`, um
  passo novo do CI. Confere ida e volta de todos os campos e de cada situação, a ordem do histórico, os
  eventos brutos que reproduzem a execução e a fase atual vinda do banco, com a marca de fase
  concluída.
- `src/test/resources/robolectric.properties`, para todos os testes do `:app`: `sdk=35` (no
  Robolectric, as APIs 36 e 37 exigem Java 21, e o CI usa o JDK 17) e
  `application=android.app.Application` (o `PianoCoachApp` abriria o MIDI ao iniciar).
- O Robolectric baixa o `android-all` do Maven Central na primeira execução do CI.

## O que diverge da recomendação inicial
- **A leitura não sai da porta.** A recomendação deixava em aberto "blocos ao lado de eventos" ou
  "tudo bruto, leitura no coletor". Ficou "ao lado", mas com o estado do leitor em cada bloco e com a
  execução avaliada pelos eventos do leitor da gravação, não pelo fluxo `eventos`.
- **Estado inicial do leitor no formato.** Não estava na recomendação; sem ele, uma gravação que
  começa em running status perde todas as notas ao ser reproduzida.
- **Blocos perdidos também no formato**, não só nos metadados: a gravação se descreve sozinha.
- **Delta com sinal** (*zigzag*): o primeiro bloco pode chegar antes do início, e os instantes de
  blocos seguidos podem voltar (o instante 0 do `onSend` vira o `System.nanoTime()` da hora).
- **Depois das revisões (professor e senior):** a situação "não conta" no lugar do booleano
  `aprovada`; a conclusão da fase congelada na execução que a concluiu; sem a coluna
  `acerto_primeira`; tetos de tamanho que garantem que toda gravação aceita volte do banco; o opt-in
  que deixa o app salvar só por `salvarDoModoEspera`; o plugin do Room; o Robolectric configurado por
  arquivo.

## Consequências
- A parte C grava assim: no início, `GravadorMidi(System.nanoTime())` e coleta de `blocos`; cada bloco
  vai ao gravador, e os eventos que ele devolve vão ao alinhador; no fim (ou no teto de 10 minutos),
  `repositorio.salvarDoModoEspera(...)` fora da main thread (comprime), dizendo se o piano desconectou
  no meio. O relatório mostra a situação devolvida; a que não conta precisa de um texto próprio no
  `feedback_pt.json`.
- Na versão de teste, o teclado virtual e o piano têm sequências separadas: uma execução deve gravar
  de uma fonte só. Juntar as duas num `merge` faria o gravador contar perdas falsas (o salto de uma
  sequência para a outra).
- O `:app` só compila no CI; o Room, o KSP e o teste com Robolectric foram conferidos lá.

## Riscos
- **KSP e Kotlin novos:** o KSP 2.3.15 com o Kotlin 2.5.0 e o Kotlin embutido do AGP 9.5 é uma
  combinação recente; uma versão nova de um deles pode quebrar o build. O CI mostra.
- **Perda no meio da execução:** com perdas, o que foi avaliado ao vivo é o que se gravou (a mesma
  leitura), mas faltam blocos dos dois; a execução não conta. Se as perdas forem frequentes num
  celular lento, o aluno veria muitas execuções que não contam; o teste no piano real vai dizer se o
  buffer de 1024 basta.
- **Desconexão no meio da execução:** uma conexão nova recomeça o leitor da porta, mas a gravação
  continua com o leitor dela; a mensagem cortada é abandonada no primeiro status da conexão nova
  (testado). Pelo USB, as mensagens chegam completas e com o status (o USB-MIDI 1.0 manda cada mensagem
  num pacote), então na prática não muda nada. A execução não conta; a US-03 decide se pausa ou
  descarta.
- **Veredito e conclusão permanentes:** se o `progression.json` mudar, as execuções antigas e as fases
  concluídas continuam como estavam (§7). Um erro do app que tenha reprovado execuções boas só se
  corrige com um recálculo a favor do aluno, com aviso, ainda não implementado.
- **Fase concluída sem execução na fase atual:** a regra só olha a maior fase concluída. Enquanto não
  houver recuo nem nivelamento, não há como chegar a isso; com eles, o registro próprio (§7) decide.
- **Esquema exportado:** um esquema mudado sem subir a versão do banco quebraria a abertura do banco
  instalado; o passo do CI pega a diferença, mas a migração e o teste dela continuam sendo trabalho de
  quem mudar a entidade.
- **Tamanho do BLOB:** sem o teto de duração da parte C, uma execução esquecida aberta por muito tempo
  passaria de 1,5 MiB e não seria salva (`codificar` recusa). Nunca é salva uma gravação que não volte
  do banco, mas ela se perde: o teto de 10 minutos e um aviso ao aluno são da parte C.
