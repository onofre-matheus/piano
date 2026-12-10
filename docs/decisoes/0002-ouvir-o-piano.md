# 0002 — Ouvir o piano: tela Testar o piano, escolha do aparelho e MIDI no núcleo

- **Status:** aceita (revista no 2º ciclo de revisão da Iteração 1)
- **Data:** 2026-12-10
- **Iteração:** 1 (US-01, T1.1, T1.2)

## Contexto
- O PLANO §10 previa o monitor de eventos MIDI só na build debug (item 7, "Debug").
- O Matheus instala só o APK de release, pelas Releases do GitHub. Um usuário de teste apontou
  que, sem um monitor na release, não há como saber se o cabo e o piano funcionam com o app.
- A tela Configurações, onde ficaria a escolha do aparelho MIDI, ainda não existe.
- CLAUDE.md, regra 2: toda a lógica fica no `:core`, em Kotlin/JVM puro e com testes; o `:app` só
  adapta. As sessões de desenvolvimento não compilam o `:app` (sem Android SDK); só o CI.

## Decisão

### 1. O monitor vira a tela "Testar o piano", também na release
- O Início ganha o botão **Testar o piano**. A tela mostra, fixos no topo, o título, o status do
  piano e (com o celular em pé) uma instrução curta; embaixo, na única parte que rola, as últimas
  50 linhas de eventos (nota tocada com a força, nota solta, pedais, outros controles e marcos de
  conexão), a mais recente em cima. Existe em todas as builds.
- Com o celular deitado (altura abaixo de 480 dp; o uso real, na estante do piano), o topo fica
  compacto, só título e status (cerca de 1/3 da altura), e a instrução vai para o começo da lista.
  O topo só rola por dentro se, com letra muito grande, passar da metade da altura.
- A tela do celular fica acesa enquanto Testar o piano está aberta (`keepScreenOn` na própria
  vista, desligado ao sair): o aluno toca olhando para as teclas.
- O **teclado virtual** (`FakeNoteSource`) continua **só na build debug**, em `app/src/debug`:
  - `src/main` tem só a interface `ExtrasDeTeste` (eventos extras e um conteúdo para a tela);
  - `criarExtrasDeTeste()` existe em dois arquivos `ExtrasDaVariante.kt`: o de `src/debug`
    devolve o teclado virtual; o de `src/release`, um objeto vazio;
  - na debug, os eventos do teclado e os do piano entram na mesma lista (`merge`).
- `NoteSource` (no `:app`) só expõe os eventos; `FonteComConexao` acrescenta o estado da conexão.
  O `UsbMidiSource` é uma `FonteComConexao`; o `FakeNoteSource`, só uma `NoteSource`, sem estado
  nem nome inventados.
- O CI gera também o `:app:assembleDebug` (para garantir que a debug compila) e confere, nas
  fontes, que `FakeNoteSource` não está em `app/src/main` nem em `app/src/release`, e, nos `.dex`
  dos dois APKs, que ele está no debug (prova de que a busca funciona) e não está no release. Só
  o release é publicado. Se o R8 for ligado, a busca no `.dex` do release precisa do `mapping.txt`.
- O PLANO §10 foi ajustado: o item 6 (Configurações) passa a citar a tela Testar o piano, e o
  item 7 (Debug) fica só com o teclado virtual.

### 2. Escolha do aparelho: só USB
- `escolherDispositivo` (`:core`): só aparelhos **USB** com **porta de saída** (a que envia dados
  ao app); entre eles, vence o de **menor id**. O Android dá ids crescentes a cada conexão, então é
  o conectado há mais tempo. O resultado não depende da ordem da lista que o Android devolve.
- Aparelhos virtuais (de outros apps) e Bluetooth nunca são escolhidos automaticamente: abrir um
  aparelho virtual inicia o serviço de outro app, e o status mostraria "Piano conectado: <app>".
  Bluetooth e escolha manual ficam para a tela Configurações, numa iteração futura.
- O app abre a porta de saída 0 do aparelho escolhido. Com um aparelho aberto, fica com ele até
  ele ser removido; então passa para outro piano USB, se houver.
- Nome exibido: o nome do aparelho; sem ele, "fabricante produto"; sem nada, `null` no `:core`, e
  a interface mostra `aparelho sem nome` (`strings.xml`).

### 3. Conexão: máquina de estados pura no `:core`
- `MaquinaDeConexao` recebe o que o Android avisou (`AparelhosMudaram`, `Removido`, `Abriu`,
  `FalhouAoAbrir`, `NovaTentativa`, `MidiIndisponivel`) e devolve o `EstadoDoPiano` e as ações
  para o `:app` executar (`Abrir(id)`, `Fechar(id)`, `AgendarNovaTentativa`). Os testes cobrem,
  entre outros: removido enquanto abria; dois avisos de "conectado" seguidos; falha ao abrir e
  nova tentativa; resposta atrasada de um aparelho que já não importa (se abriu, é fechado; se
  falhou, é ignorada).
- `EstadoDoPiano`: nenhum piano; conectado(nome); desconectado(nome anterior), que fica até um
  piano voltar; **falha ao abrir**(nome); sem suporte a MIDI, definitivo.
- Falha ao abrir: o `openDevice` e o `openOutputPort` podem lançar exceção (aparelho que saiu da
  lista entre listar e abrir; na API 33+, aparelho aberto como MIDI 2.0 por outro app). O
  `UsbMidiSource` os envolve em `try/catch`, e a falha vira `FalhaAoAbrir`, com o texto
  `Não foi possível abrir o piano: <nome>. Desconecte e conecte o cabo USB de novo.` O app tenta
  de novo sozinho **uma vez**, 1 segundo depois (`ATRASO_DA_NOVA_TENTATIVA_MS`), e de novo a cada
  aviso de aparelho conectado.
- O `UsbMidiSource` só traduz os avisos do Android em entradas da máquina e executa as ações, numa
  `HandlerThread` própria. `iniciar()` só pode ser chamado uma vez.
- `eProblema()` (desconectado, falha ao abrir, sem suporte: cor de erro do tema; "nenhum piano"
  fica na cor normal) e `precisaDeAjudaComOCabo()` (nenhum piano, desconectado, falha ao abrir)
  também ficam no `:core`. Com a ajuda, o Início mostra "Se o piano não aparecer:" (porta USB to
  Host, cabo de dados, adaptador OTG); Testar o piano mostra só uma dica curta no começo da lista,
  para não esconder os eventos.

### 4. Leitura dos bytes e lista de eventos, no `:core` (pacote `core.midi`)
- `MidiEvent` selado (nota ligada, nota desligada, controle), com canal de 0 a 15 e instante em ns.
  Na nota desligada, velocidade 0 quer dizer "não informada" (é o que vem quando o piano solta a
  tecla com "nota ligada, velocidade 0"); métricas e feedback não devem usá-la.
- `LeitorMidi`, um por porta: running status; nota ligada com velocidade 0 como nota desligada;
  várias mensagens por trecho; mensagens divididas entre trechos; bytes de tempo real (`0xF8`–`0xFF`,
  como o *active sensing*, inclusive os indefinidos `0xF9` e `0xFD`) ignorados mesmo no meio de uma
  mensagem; SysEx e mensagens comuns do sistema (inclusive `0xF4`, `0xF5` e um `0xF7` solto)
  ignorados sem desalinhar o resto e cancelando o running status; dados sem status descartados.
- `nomeDaNota` (`C4 (dó)`, `F#3 (fá#)`; MIDI 60 = C4).
- `linhaDoMonitor` e `MonitorDeEventos`: a lista imutável da tela Testar o piano.
  - **Regra de exibição dos pedais, não pedagógica:** na lista, um pedal está pressionado com
    qualquer valor acima de 0 e solto só com 0. Assim até um toque leve aparece, e o aluno vê que
    o pedal funciona. Os eventos brutos guardam o valor exato; quando a avaliação usar o pedal, o
    critério dela ficará no `progression.json` (o PLANO §7 fala em CC64 ≥ 64).
  - Pedais com nome: CC64 `Pedal de sustentação (o da direita)`, CC66 `Pedal tonal (o do meio)`,
    CC67 `Pedal suave (o da esquerda)`. Cada um só aparece quando muda de lado: pianos com
    meio-pedal mandam dezenas de valores a cada pisada. Os outros controles ficam numa linha
    genérica, com número e valor.
  - Marcos de conexão (`comEstado`): `— Piano desconectado —`, `— Piano conectado de novo —` e
    `— Piano conectado —` quando a conexão muda com a tela aberta. O primeiro estado só é
    guardado, porque o status no topo já o mostra.
- O `:app` só adapta: `UsbMidiSource` (MidiManager e threads) e as telas.

### 5. Tempo real e threads
- No `MidiReceiver.onSend`, só a leitura dos bytes e o `tryEmit` num `MutableSharedFlow` com
  `extraBufferCapacity = 1024` e `DROP_OLDEST`: nunca bloqueia; nada de UI nem de disco.
- O instante é o `timestamp` recebido (domínio de `System.nanoTime()`); se vier 0, vale
  `System.nanoTime()`. Uma mensagem dividida entre dois trechos leva o instante do primeiro.
- Avisos de aparelhos, aberturas e a nova tentativa rodam numa `HandlerThread` própria, em ordem; a
  máquina e as conexões abertas só são usadas nela. API 33+: `registerDeviceCallback(
  TRANSPORT_MIDI_BYTE_STREAM, executor, callback)` e `getDevicesForTransport`; API 26–32: as
  versões antigas, depreciadas.

### 6. Uma instância por processo; a lista num ViewModel
- `PianoCoachApp` (a `Application`, registrada no manifest) monta o `UsbMidiSource` e os extras de
  teste, com injeção manual. O app passa a procurar o piano quando o processo começa, não quando a
  tela abre: o nome aparece logo, e a conexão sobrevive a girar o celular.
- A lista de Testar o piano fica num `ViewModel` (`TestarPianoViewModel`), que sobrevive ao giro do
  celular; a coleta dos eventos e do estado só roda com a tela à vista (`repeatOnLifecycle`), e a
  lista recomeça vazia ao entrar de novo pelo Início. É o modelo para a futura tela Tocando.

### 7. Manifest e dependências
- `<uses-feature android:name="android.software.midi" android:required="true"/>`; nenhuma permissão
  nova (o MIDI do Android não pede permissão). A verificação sem INTERNET continua valendo.
- `androidx.lifecycle:lifecycle-runtime-compose` e `lifecycle-viewmodel-compose` 2.11.1
  (`collectAsStateWithLifecycle`, `repeatOnLifecycle`, `viewModel { }`) e
  `kotlinx-coroutines-android` 1.11.0, declarados explicitamente.

## Consequências
- A release mostra os eventos MIDI ao aluno. O teclado virtual nunca vai para o APK publicado, e o CI
  falha se for.
- `uses-feature` obrigatório esconderia o app de celulares sem MIDI numa loja, mas a instalação
  pelo APK ignora isso. Por isso o estado "sem suporte a MIDI" existe e tem texto próprio.
- A porta do piano fica aberta enquanto o processo viver, mesmo com o app em segundo plano. Custa
  pouco, e o Android encerra o processo quando precisa.
- Um piano ligado por Bluetooth, ou por um app intermediário, não é reconhecido até existir a
  escolha manual em Configurações.
- A lista de Testar o piano para de receber eventos quando a tela sai de cena ou o app vai para
  segundo plano; o que for tocado nesse tempo não aparece.
- O `:app` só compila no CI. `UsbMidiSource`, `FakeNoteSource` e a lógica do
  `TestarPianoViewModel` foram compilados localmente contra o `android-all` do Robolectric (API 36,
  do Maven Central) e um `ViewModel` de mentira, para conferir as assinaturas; as partes em Compose
  só o CI confere.
- A versão de teste (debug) tem o id terminado em `.debug` e o nome "PianoCoach (teste)", e fica
  ao lado do app normal (ADR 0003).
