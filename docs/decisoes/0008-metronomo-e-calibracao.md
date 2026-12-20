# 0008 — Metrônomo de baixa latência e calibração do atraso

- **Status:** proposta
- **Data:** 2026-12-20
- **Iteração:** 3, parte A (T3.1 e US-06)

## Contexto
- PLANO §7: o desvio de cada nota é `d_i = (instante tocado − latência calibrada) − instante esperado
  na grade do metrônomo`, e a grade começa no primeiro tempo depois do compasso de contagem.
- PLANO §9: metrônomo com `AudioTrack` em baixa latência, cliques agendados por frame e ligados ao
  `System.nanoTime()` pelo `AudioTrack.getTimestamp`; acento no 1º tempo; compasso de contagem.
  A latência calibrada e o aparelho ficam em `Config`, prometida para esta iteração (ADR 0005).
- Os eventos MIDI já trazem o instante do `onSend`, em ns no domínio de `System.nanoTime()`
  (ADR 0002, §5). O metrônomo tem de falar o mesmo relógio.
- O projeto não usa NDK. As sessões de desenvolvimento não têm Android SDK: o `:app` só compila e
  testa no CI, e o som real só se confere no celular do Matheus.
- Esta parte não avalia ritmo em fase nenhuma: isso é a parte B (T3.2). Aqui ficam o metrônomo, a
  calibração e o lugar onde ela é guardada.

## Decisão

### 1. O som: `AudioTrack` de baixa latência, em streaming, com cada clique num frame exato
- `AudioTrack.Builder` (API 26, o nosso minSdk): `PERFORMANCE_MODE_LOW_LATENCY`, `MODE_STREAM`,
  PCM de 16 bits, mono, na taxa nativa da saída (`AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE`; sem ela,
  48 000 Hz). Blocos de `PROPERTY_OUTPUT_FRAMES_PER_BUFFER` frames (sem ela, 256). Uso
  `USAGE_MEDIA` com `CONTENT_TYPE_SONIFICATION`: o volume é o de mídia, que o aluno já conhece.
- O buffer é o maior entre o mínimo do Android e 4 blocos, e não é encolhido até o mínimo: o atraso
  do som não precisa ser o menor possível, porque o instante do clique é **medido** (§3), e não
  suposto. Um buffer com folga falha menos num celular ocupado.
- Uma thread própria (`PianoCoach-metronomo`), com `THREAD_PRIORITY_URGENT_AUDIO`. O laço: o
  misturador do `:core` preenche o bloco (silêncio e os cliques nos frames certos), `write`
  bloqueante, e de tempos em tempos `getTimestamp`. Nada é alocado no laço: o bloco, o
  `AudioTimestamp` e as janelas do relógio são criados antes (um teste do `:core` mede a alocação).
- O frame 0 é o primeiro frame escrito. O primeiro bloco é escrito antes do `play()`, para o
  `getTimestamp` contar a partir dele. Antes do primeiro clique há 0,5 s de silêncio, para o
  `getTimestamp` começar a responder (constante técnica, no código).
- `getTimestamp` a cada bloco até o relógio ter dois pares, depois a cada 50 ms (constante técnica).
  A documentação do Android diz que diferenças curtas entre dois timestamps "não são
  significativas": por isso o relógio é robusto (§3), e não usa só o último par.
- O fim: depois do último clique, mais meio intervalo de silêncio, para a tecla do último clique
  chegar. A sessão termina quando o relógio confirma que esse frame soou (ou, se os timestamps não
  vierem, 2 s depois de escrito). `pause`, `flush` e `release` na própria thread. `parar()` só
  levanta uma bandeira: a thread sai em no máximo um bloco e libera o `AudioTrack`.
- Falha ao criar ou tocar o `AudioTrack` vira o estado "falhou", com texto próprio na tela.
- A saída do som vem de `AudioTrack.getRoutedDevice()` no fim da sessão: alto-falante do celular,
  fone com fio, Bluetooth, USB (pode ser o próprio piano, se ele também for uma placa de som USB),
  outra ou desconhecida. Não pede permissão.
- Sem foco de áudio por enquanto: uma música tocando em outro app não é pausada.
- Nenhuma permissão nova; nenhuma biblioteca nova.

**Comparação com Oboe e AAudio**
- **Oboe** (biblioteca C++ do Google): callback de tempo real e o menor atraso, mas exige NDK, CMake e
  JNI no build, que o projeto não tem, e uma dependência nova. O ganho de atraso não muda nada aqui,
  porque o instante do clique é medido.
- **AAudio** (API do NDK, 26+, estável a partir da 27): os mesmos timestamps
  (`AAudioStream_getTimestamp`), também só por JNI, e com defeitos conhecidos na API 26.
- **AudioTrack**: Kotlin puro, no minSdk, com `getTimestamp` no mesmo relógio do MIDI. Se o teste no
  celular mostrar falhas no som ou timestamps ruins, o Oboe é o próximo passo, e o `:core` não muda:
  o misturador, o relógio e a calibração são os mesmos.

### 2. O clique e a contagem
- Gerado em código, sem arquivo de som (`SomDoClique`, no `:core`): uma rajada curta de 25 ms, um
  seno com ataque de 0,5 ms e queda exponencial (constante de 5 ms). O tempo comum tem 1000 Hz a 50%
  do volume máximo; o acento (1º tempo do compasso), 1500 Hz a 80%. O começo do clique cai no frame
  exato do tempo.
- **Contagem:** um compasso antes do primeiro tempo avaliado, com o mesmo som (acento no 1º tempo).
  Na calibração, em 2/4: 2 cliques de contagem e 8 para tocar junto.
- **Nada pisca no ritmo:** a tela da calibração muda de texto só duas vezes (quando acaba a contagem
  e no fim). O único som é o clique.

### 3. Do frame ao `nanoTime`: `RelogioDoAudio` (`:core`)
- Modelo: `instante = deslocamento + frame × (10⁹ / taxa)`. A inclinação é a taxa nominal; o
  deslocamento é a **mediana** de `t − frame × ns por frame` nos últimos 8 pares aceitos.
- A diferença entre o relógio do áudio e o do sistema (dezenas de ppm) é acompanhada porque a janela é
  recente (8 pares, cerca de 0,4 s). Uma deriva de 100 ppm em 10 minutos (60 ms no total) fica abaixo
  de 1 ms de erro (testado).
- Recusados de cara: frame ou instante que não avança (o `getTimestamp` voltou atrás ou repetiu) e
  valores negativos.
- **Fora da curva:** um par a mais de 5 ms do modelo não entra na janela. Se 3 seguidos concordam entre
  si (dentro de 5 ms), é um salto de verdade (o som falhou por um instante, a saída mudou): a janela
  recomeça com eles e o salto é contado (`saltos`). Assim um par absurdo nunca muda o modelo, e um
  salto real é adotado em 3 pares.
- **Cada clique ganha o seu instante quando soa:** quando o relógio aceita um par com frame igual ou
  depois do frame do clique, com a janela daquele momento. Nunca com o modelo do fim da execução: com
  deriva, ele erraria dezenas de ms nos cliques de 10 minutos antes.
- **Limite:** os cliques entre um salto real e a adoção dele (no máximo 3 pares, cerca de 150 ms)
  podem ganhar o instante pelo modelo antigo. Na calibração, a mediana e a dispersão absorvem um
  clique assim; a parte B decide o que fazer numa execução.

### 4. A grade (`GradeDoMetronomo`, `:core`)
- BPM inteiro, tempos por compasso (2 no Hanon, 2/4), compassos de contagem e tempos avaliados. O
  tempo `k` (0 = primeiro clique da contagem) é acentuado se `k` é múltiplo dos tempos por compasso, e
  é de contagem se vem antes do primeiro tempo avaliado.
- O frame do tempo `k` é `k × 60 × taxa / BPM`, arredondado, calculado do índice (em `Long`), e
  nunca somando intervalos. Por isso não há deriva acumulada: em 10 minutos a 108 BPM, cada clique fica
  a menos de meio frame do instante exato (testado a 44 100 e 48 000 Hz). O instante em ns, relativo
  ao primeiro clique, sai do mesmo jeito.

### 5. A calibração (`calibrar`, `:core`)
**O que ela mede.** `atraso = instante da tecla − instante do clique` (este, pelo `getTimestamp`).
Isso inclui tudo o que o `getTimestamp` não conta: o atraso de saída que o Android não informa
(processamento do som, Bluetooth), o atraso do MIDI de entrada (piano → USB → `onSend`) e o jeito do
aluno de tocar junto (reagir um pouco depois ou antecipar). Na parte B, `d_i` desconta exatamente
essa soma: quem toca "junto com o clique" como tocou na calibração tem `d_i` perto de zero.

**Os passos.**
1. Cada tecla (nota ligada; soltar a tecla e os pedais não contam) é ligada ao clique mais perto,
   inclusive os da contagem, se estiver a menos de meio intervalo dele. Teclas ligadas a cliques da
   contagem, ou longe de todos, são ignoradas.
2. Estimativa: a mediana de todos esses desvios. Para cada clique, fica a tecla mais perto da
   estimativa: uma tecla a mais, um acorde ou um repique não mudam o resultado.
3. Exige pelo menos 6 dos 8 cliques com tecla (`minimo_de_cliques_casados`). Se o aluno entrou no
   segundo clique, tudo bem.
4. Atraso = mediana dos desvios que ficaram; dispersão = desvio absoluto mediano. Recusa se a
   dispersão passar de 30 ms.
5. Recusa se o atraso ficar fora de −100 a 400 ms.
6. Se o celular não informou o instante de cliques suficientes (sem timestamps), recusa com um motivo
   próprio, antes dos outros.

**O limite de baixo diverge da recomendação (0 a 400 ms).** Com o alto-falante do celular, o
`getTimestamp` pode já contar quase todo o atraso, e quem toca junto com um metrônomo costuma
antecipar 20 a 50 ms. Um valor um pouco negativo é um resultado de verdade, não um erro: recusá-lo
travaria a calibração justo de quem toca no tempo. −100 ms só recusa quem claramente não seguiu os
cliques. O valor está no `progression.json` e fica para o professor.

**Os números** ficam no `progression.json`, num bloco `calibracao`: `bpm` 60, `tempos_por_compasso` 2,
`compassos_de_contagem` 1, `cliques` 8, `minimo_de_cliques_casados` 6, `dispersao_maxima_ms` 30,
`atraso_minimo_ms` −100, `atraso_maximo_ms` 400. A leitura recusa combinações sem sentido, por
exemplo meio intervalo (500 ms a 60 BPM) menor que o maior atraso aceito: a tecla de um clique cairia
na janela do seguinte.

**Duração:** 0,5 s + 10 cliques de 1 s + meio intervalo, cerca de 11 s; com a leitura da tela, bem
menos de 30 s.

**Quando calibrar de novo:** ao trocar de fone, caixa ou Bluetooth (PLANO §9). A tela diz isso antes e
depois de medir. A saída do som fica guardada com o atraso, para a parte B poder avisar quando a saída
de agora não for a calibrada.

**Os textos** (instruções, resultado, recusas, a linha do Início) ficam no `feedback_pt.json`, na seção
`calibracao`; os botões, no `strings.xml`. A tentativa (`TentativaDeCalibracao`, `:core`) recebe as
teclas, a desconexão do piano e o fim do metrônomo, e devolve o estado da tela e o que salvar; o
`:app` só liga.

### 6. Onde guardar: Room, tabela `calibracao`, banco na versão 2
- Cada calibração aceita é uma linha (o histórico fica): `id`, `inicio_epoch_ms` (relógio de parede,
  só para a data), `atraso_ns`, `dispersao_ns`, `cliques_casados`, `cliques`, `saida_de_audio`
  (código: `alto_falante`, `fone_com_fio`, `bluetooth`, `usb`, `outra`, `desconhecida`),
  `versao_do_app`, `versao_das_regras` (da calibração, hoje 1) e `medicao_json`: os instantes dos
  cliques e das teclas, relativos ao primeiro clique, em JSON com versão. É a regra 5 aplicada à
  calibração: dá para recalcular se o algoritmo melhorar.
- A que vale é a **última** (maior `id`). Uma calibração recusada não é salva e não apaga a anterior.
- **Por que Room, e não SharedPreferences ou DataStore:** o backup em JSON da Iteração 4 exporta um
  banco só; o histórico cabe sem esforço; e o caminho de migração, que a parte B vai precisar de
  qualquer jeito (a execução com metrônomo guarda o BPM e o atraso usado), fica testado já. DataStore
  seria uma dependência nova; SharedPreferences, um segundo lugar para exportar.
- **Migração 1 → 2:** só `CREATE TABLE calibracao`; as execuções não mudam. Teste (Robolectric): cria
  o banco da versão 1 a partir do `1.json` versionado, com execuções, abre com o Room da versão 2 e a
  migração (o próprio Room confere o esquema depois de migrar), e lê as execuções e uma calibração
  nova. O esquema 2 é exportado e versionado (`app/schemas/.../2.json`).
- `RepositorioDeCalibracoes` (interface no `:core`: `salvar` e `ultima`) e a implementação Room no `:app`.

### 7. Telas
- **Início:** abaixo de "Testar o piano", a linha do atraso ("Atraso calibrado: 42 ms, com o
  alto-falante do celular." ou "Atraso ainda não calibrado.") e o botão "Calibrar o atraso".
- **Calibrar o atraso:** antes de começar (para que serve, como fazer, o lembrete do Bluetooth, o
  atraso atual, o piano e o Começar, ativo só com o piano conectado), ouvindo (contagem, depois
  "toque junto"), medido (o atraso, a saída, a variação dos toques) e não medido (o motivo). A tela
  fica acesa. O metrônomo para ao sair da tela ou quando o app vai para o segundo plano, mas não ao
  girar o celular.

## Testes
- `:core`: a grade (contagem, acentos, frames sem deriva em 10 min a 108 BPM), o clique (começa no
  frame certo, acento mais forte, sem saturar), o misturador (blocos de qualquer tamanho dão o mesmo
  som, sem alocar), o relógio (pares exatos, com ruído, absurdos, deriva, salto real), o motor do
  metrônomo contra um `AudioTrack` simulado (o instante de cada clique a menos de 1 ms do real) e a
  calibração (bons, aluno atrasado constante, teclas a mais, faltando, espalhado, Bluetooth com
  250 ms, adiantado, fora da faixa, sem horário do som).
- `:app` (Robolectric): a migração do banco, o repositório das calibrações, o fluxo da tela com um
  metrônomo falso e o `FakeNoteSource`, e a tela.

## Consequências
- O `:app` ganha o pacote `audio`; o banco passa à versão 2, com a primeira migração do projeto.
- O resultado da calibração mistura o celular e o aluno. É isso que a parte B precisa descontar; mas
  um aluno que sempre antecipa terá a antecipação descontada também, e a "tendência" (PLANO §7) não a
  verá.

## Riscos
- **Timestamps ruins** em alguns celulares ou saídas (Bluetooth): o relógio descarta pares absurdos e
  adota saltos; se o celular não informar timestamp nenhum, a calibração recusa com texto próprio.
  Uma alternativa com `getPlaybackHeadPosition` (mais tosca, mas consistente) fica para quando um
  celular precisar.
- **Falhas no som** (underrun) atrasam os cliques seguintes; o relógio mede isso, e o aluno ouve um
  tropeço. Na calibração, a mediana absorve um clique ruim.
- **O piano como saída de som:** se o piano também for uma placa de som USB, o Android pode tocar o
  clique nos alto-falantes do piano. A calibração mede esse caminho como qualquer outro.
- **O som real só se confere no celular:** volume, timbre do clique, se o Começar soa logo, e se o
  atraso medido é estável entre calibrações seguidas (o PR lista o que testar).
