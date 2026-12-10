# 0002 — Ouvir o piano: tela Testar o piano, escolha do aparelho e MIDI no núcleo

- **Status:** aceita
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
- O Início ganha o botão **Testar o piano**. A tela mostra o status do piano, uma instrução curta e
  as últimas 50 linhas de eventos (nota tocada com a força, nota solta, pedal de sustentação,
  outros controles), a mais recente em cima. Existe em todas as builds.
- O **teclado virtual** (`FakeNoteSource`) continua **só na build debug**, em `app/src/debug`:
  - `src/main` tem só a interface `ExtrasDeTeste` (eventos extras e um conteúdo para a tela);
  - `criarExtrasDeTeste(contexto)` existe em dois arquivos `ExtrasDaVariante.kt`: o de
    `src/debug` devolve o teclado virtual; o de `src/release`, um objeto vazio;
  - na debug, os eventos do teclado e os do piano entram na mesma lista (`merge`).
- O CI gera também o `:app:assembleDebug` (para garantir que a debug compila) e procura
  `FakeNoteSource` nos `.dex` dos dois APKs: tem de estar no debug, o que prova que a busca funciona,
  e não pode estar no release. Só o release é publicado.
- O PLANO §10 foi ajustado: o item 6 (Configurações) passa a citar a tela Testar o piano, e o
  item 7 (Debug) fica só com o teclado virtual.

### 2. Escolha do aparelho
- `escolherDispositivo` (`:core`): entre os aparelhos com **porta de saída** (a que envia dados ao
  app), os USB têm preferência; entre os do mesmo tipo, vence o de **menor id**. O Android dá ids
  crescentes a cada conexão, então é o conectado há mais tempo. O resultado não depende da ordem
  da lista que o Android devolve.
- O app abre a porta de saída 0 do aparelho escolhido.
- Com um aparelho aberto, o app fica com ele. Se aparecer um preferido (por exemplo, um piano USB
  quando o app ouvia um aparelho virtual), abre o novo e só então fecha o antigo: se a abertura
  falhar, continua ouvindo o que já tinha.
- A escolha manual fica para a tela Configurações, numa iteração futura.
- Nome exibido: o nome do aparelho; sem ele, "fabricante produto"; sem nada, `aparelho sem nome`
  (texto em `strings.xml`, passado ao `:core`).

### 3. Lógica pura no `:core` (pacote `core.midi`)
- `MidiEvent` selado (nota ligada, nota desligada, controle), com canal de 0 a 15 e instante em ns.
- `LeitorMidi`, um por porta: running status; nota ligada com velocidade 0 como nota desligada;
  várias mensagens por trecho; mensagens divididas entre trechos; bytes de tempo real (`0xF8`–`0xFF`,
  como o *active sensing*) ignorados mesmo no meio de uma mensagem; SysEx e mensagens comuns do
  sistema ignorados sem desalinhar o resto; dados sem status descartados.
- `nomeDaNota` (`C4 (dó)`, `F#3 (fá#)`; MIDI 60 = C4), `escolherDispositivo`, `nomeExibido`.
- `EstadoDoPiano` e `proximoEstado`: nenhum piano; conectado(nome); desconectado(nome anterior),
  que fica até um piano voltar; sem suporte a MIDI, definitivo.
- `linhaDoMonitor` e `MonitorDeEventos`: a lista imutável da tela Testar o piano. O pedal de
  sustentação (CC64) está pressionado com valor ≥ 64, regra do padrão MIDI (não é um limiar
  pedagógico, por isso não vai para o `progression.json`). Na lista, o pedal só aparece quando muda
  de lado: pianos com meio-pedal mandam dezenas de valores a cada pisada.
- O `:app` só adapta: `UsbMidiSource` (MidiManager e threads) e as telas.

### 4. Tempo real e threads
- No `MidiReceiver.onSend`, só a leitura dos bytes e o `tryEmit` num `MutableSharedFlow` com
  `extraBufferCapacity = 1024` e `DROP_OLDEST`: nunca bloqueia; nada de UI nem de disco.
- O instante é o `timestamp` recebido (domínio de `System.nanoTime()`); se vier 0, vale
  `System.nanoTime()`. Uma mensagem dividida entre dois trechos leva o instante do primeiro.
- Avisos de aparelhos e aberturas rodam numa `HandlerThread` própria, em ordem; o estado mutável do
  adaptador só é usado nela. API 33+: `registerDeviceCallback(TRANSPORT_MIDI_BYTE_STREAM, executor,
  callback)` e `getDevicesForTransport`; API 26–32: as versões antigas, depreciadas.

### 5. Uma instância por processo
- `PianoCoachApp` (a `Application`, registrada no manifest) monta o `UsbMidiSource` e os extras de
  teste, com injeção manual. O app passa a procurar o piano quando o processo começa, não quando a
  tela abre: o nome aparece logo, e a conexão sobrevive a girar o celular.

### 6. Manifest e dependências
- `<uses-feature android:name="android.software.midi" android:required="true"/>`; nenhuma permissão
  nova (o MIDI do Android não pede permissão). A verificação sem INTERNET continua valendo.
- `androidx.lifecycle:lifecycle-runtime-compose` 2.11.1 (`collectAsStateWithLifecycle`,
  `repeatOnLifecycle`) e `kotlinx-coroutines-android` 1.11.0, declarados explicitamente.

## Consequências
- A release mostra os eventos MIDI ao aluno. O teclado virtual nunca vai para o APK publicado, e o CI
  falha se for.
- `uses-feature` obrigatório esconderia o app de celulares sem MIDI numa loja, mas a instalação
  pelo APK ignora isso. Por isso o estado "sem suporte a MIDI" existe e tem texto próprio.
- A porta do piano fica aberta enquanto o processo viver, mesmo com o app em segundo plano. Custa
  pouco, e o Android encerra o processo quando precisa.
- Se o Android não conseguir abrir o aparelho, o app registra no Logcat e tenta de novo no próximo
  aviso de aparelho conectado; até lá, o status não muda.
- A lista de Testar o piano para de receber eventos quando a tela sai de cena ou o app vai para
  segundo plano. Ela recomeça vazia ao voltar do Início e ao girar o celular (estado em `remember`).
- O `:app` só compila no CI. Nesta iteração, `UsbMidiSource` e `FakeNoteSource` foram compilados
  localmente contra o `android-all` do Robolectric (API 36, do Maven Central) para conferir as
  assinaturas das APIs de MIDI; as partes em Compose só o CI confere.
- Os APKs debug e release têm o mesmo `applicationId` e chaves diferentes: o debug não instala por
  cima do release. A T2.0 (sufixo `.pr`) trata de instalar versões de teste lado a lado.
