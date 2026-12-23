# 0008 — Metrônomo de baixa latência e calibração do atraso

- **Status:** aceita (senior, professor e usuario aprovaram no ciclo 3 do PR #7; o Matheus confirma no piano real)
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
- Uma thread própria (`PianoCoach-metronomo`), com `THREAD_PRIORITY_URGENT_AUDIO` (pedida dentro
  do `try`; se o Android recusar, fica só um aviso no log e o metrônomo toca assim mesmo: o instante
  de cada clique é medido, e não suposto). O laço: o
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
- A saída do som vem de `AudioTrack.getRoutedDevice()`, lida duas vezes: quando o primeiro clique
  ganha instante e no fim da sessão: alto-falante do celular, fone com fio, Bluetooth, USB (pode ser
  o próprio piano, se ele também for uma placa de som USB), outra ou desconhecida. Se as duas são
  conhecidas e diferentes, a saída mudou no meio, e a calibração recusa (§5). Se o `AudioTrack` não
  disser a saída no fim, vale a do começo e, sem ela, a de agora pelo `AudioManager` (§6). Não pede
  permissão. Esta é a segunda proteção: durante os cliques, a saída de agora pelo `AudioManager`
  também é acompanhada, e uma troca para o som na hora (§5).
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
  do volume máximo; o acento (1º tempo do compasso), 1500 Hz a 65% (pedido do professor: destaca o
  tempo forte sem assustar). O começo do clique cai no frame exato do tempo.
- **Contagem:** compassos antes do primeiro tempo avaliado, com o mesmo som (acento no 1º tempo). Na
  calibração, em 2/4: 2 compassos, 4 cliques de contagem, e 12 para tocar junto.
- **Nada pisca no ritmo:** a tela da calibração muda de texto só duas vezes. A linha grande começa em
  "Contagem: ainda sem tocar, conte “um e dois e”." e passa a "Depois da contagem, uma tecla a cada
  clique, até o último." no **último clique da contagem** (um tempo antes do primeiro para tocar,
  para dar tempo de ler), e não no primeiro clique para tocar; depois, só no fim. Sem contagem, a
  troca seria no primeiro clique. Abaixo dela, o tempo todo, a instrução principal: "Toque no pulso,
  junto com o clique: não espere ouvi-lo para então tocar." O único som é o clique.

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
- **O motor recusa o par com frame ainda não escrito** (`frame > próximo frame a escrever`): o som não
  pode estar tocando o que ainda não existe. Isso tira o primeiro par absurdo (um frame milhões à
  frente) antes de ele entrar na janela.
- **Cada clique ganha o seu instante quando soa:** quando o relógio aceita um par com frame igual ou
  depois do frame do clique, com a janela daquele momento, e **só com pelo menos 2 pares concordantes
  na janela**: o primeiro par sozinho nunca dá instante a clique nenhum (ele pode estar errado, e não
  há com que comparar). Nunca com o modelo do fim da execução: com deriva, ele erraria dezenas de ms
  nos cliques de 10 minutos antes.
- **Num salto adotado,** os cliques ainda sem instante que soaram antes do primeiro par do salto (entre
  o último par bom e o primeiro par suspeito) ficam **sem instante**: não se sabe de que lado do salto
  eles soaram, e o modelo novo erraria pelo tamanho do salto. Os que soaram depois do primeiro par do
  salto ganham o modelo novo (é o deles).
- **Limite:** com um par a cada 50 ms, um salto deixa sem instante normalmente os cliques que soaram
  nos 50 ms antes do primeiro par suspeito: na prática, um clique, e só quando o salto vem logo depois
  dele. O intervalo cresce se o `getTimestamp` devolver `false` ou repetir o par (o par não entra, e
  o último bom fica mais para trás). Na calibração, um clique a menos não muda nada (são 12, e bastam 9); a parte B decide o que
  fazer numa execução. Também fica sem instante um clique que só o primeiro par (depois descartado
  por um salto) cobria.
- **Instantes impossíveis** (cliques que não avançam) não fecham o app: a tentativa confere antes de
  montar a medição e trata como "o celular não informou quando os cliques tocaram". A troca de saída
  é conferida antes disso, para manter a ordem do §5.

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
3. Exige pelo menos 9 dos 12 cliques com tecla (`minimo_de_cliques_casados`). Se o aluno entrou no
   segundo clique, tudo bem.
4. Atraso = mediana dos desvios que ficaram; dispersão = desvio absoluto mediano.
5. Recusa se o atraso, arredondado em ms do jeito que aparece no texto, ficar fora de −80 a 150 ms: 150,4 ms ("150") passa e 150,6 ms ("151") não; −80,4 ms ("80 antes") passa e −80,6 ms ("81 antes") não. Assim o mesmo número nunca aparece aceito numa tentativa e recusado em outra.
6. Recusa se a dispersão, arredondada em ms do jeito que aparece no texto, passar de 30 ms: 30,4 ms
   ("30") passa; 30,6 ms ("31") não. Assim a tela nunca diz "variaram 30, e o app aceita até 30".

Antes de tudo isso, recusa, com motivo próprio: (a) se a saída do som mudou no meio (§1: as duas
leituras conhecidas e diferentes); (b) se o celular não informou o instante de cliques suficientes
(sem timestamps).

**A saída que muda durante os cliques para o som na hora.** A tentativa recebe a saída de agora pelo
`AudioManager` (`SomDoCelular`), sempre pela mesma fonte, do Começar ao fim: a primeira conhecida é a
do começo, e uma leitura desconhecida não é troca. Se vier outra conhecida, a calibração para na hora
e mostra "a saída do som mudou", como na desconexão do piano: o aluno não toca uns 10 s à toa. A
comparação do `AudioTrack` (começo × fim) fica como segunda proteção.

A ordem completa: saída mudou, sem horário do som, poucas teclas, atraso grande demais, adiantado demais, espalhado. O atraso fora da faixa vem antes do espalhado porque trata a causa: quem espera ouvir o clique para tocar, ou corre na frente dele, costuma também espalhar os toques. Só depois de o aluno tocar no pulso vale cuidar da regularidade.

**O teto de 150 ms é um só para todas as saídas** (decisão do professor, no ciclo 2). O de 400 ms
aceitava quem espera ouvir o clique para então tocar: o tempo de reação a um som fica por volta de 200
a 250 ms, e esse "atraso" seria descontado das fases como se fosse do celular. Com 150 ms, uma reação
ao clique é recusada com um texto que explica isso.

Com fone ou caixa Bluetooth, o que sobra depois do `getTimestamp` depende do aparelho e da versão do Android. Muitas vezes passa de 150 ms e a calibração recusa; quando fica abaixo, aceita (a medida vale para aquela conexão, e a tela pede para calibrar de novo a cada troca). Com a saída Bluetooth, a recusa por atraso fora da faixa, para qualquer lado, usa um texto próprio (`atraso_grande_demais_bluetooth`), que não sugere que o aluno esperou o clique e indica o alto-falante ou um fone com fio. No lado adiantado, a razão é que, a 60 BPM, um atraso acima de 500 ms faz cada tecla cair mais perto do clique seguinte.

**O limite de baixo diverge da recomendação (0 ms).** Com o alto-falante do celular, o `getTimestamp`
pode já contar quase todo o atraso, e quem toca junto com um metrônomo costuma antecipar 20 a 50 ms.
Um valor um pouco negativo é um resultado de verdade, não um erro: recusá-lo travaria a calibração
justo de quem toca no tempo. −80 ms (valor do professor) só recusa quem claramente correu na frente
dos cliques.

**Os números** ficam no `progression.json`, num bloco `calibracao`: `bpm` 60, `tempos_por_compasso` 2,
`compassos_de_contagem` 2, `cliques` 12, `minimo_de_cliques_casados` 9, `dispersao_maxima_ms` 30,
`atraso_minimo_ms` −80, `atraso_maximo_ms` 150 e `volume_minimo_pct` 50 (o aviso de volume, abaixo).
A leitura recusa combinações sem sentido, por exemplo meio intervalo (500 ms a 60 BPM) menor que o
maior atraso aceito: a tecla de um clique cairia na janela do seguinte.

**Duração:** 0,5 s + 16 cliques (o último 15 s depois do primeiro) + meio intervalo: 16 s. O texto da
tela calcula esse número da regra (`duracaoS`), e não o tem escrito.

**O volume de mídia.** Antes de começar, a tela lê o volume de mídia
(`AudioManager.getStreamVolume(STREAM_MUSIC)`, sem permissão) e, abaixo de `volume_minimo_pct` % do
máximo, mostra um aviso acima do Começar (e do Calibrar de novo, depois de uma recusa). O aviso não
impede de começar. Com a tela à vista, o volume é conferido a cada 500 ms (constante técnica): o aviso
some quando o aluno aumenta o volume pelos botões do celular. Quem decide se está baixo é o `:core`
(`RegraDeCalibracao.volumeBaixo`).

**Quando calibrar de novo:** ao trocar de fone, caixa ou Bluetooth (PLANO §9). A tela diz isso antes e
depois de medir. Cada saída do som guarda a sua calibração (§6).

**Os textos** (instruções, resultado, recusas, a linha do Início) ficam no `feedback_pt.json`, nas
seções `calibracao` e `inicio`; os botões, no `strings.xml`. A tentativa (`TentativaDeCalibracao`,
`:core`) recebe as teclas, a desconexão do piano, a saída do som de agora e o fim do metrônomo, e
devolve o estado da tela e o que salvar; o `:app` só liga.

**Nenhum número aparece com sinal** (o professor retirou, no ciclo 3, o sinal de menos do ciclo 2): o
sentido vem em palavras, "antes do clique" ou "depois do clique". `{ms}` é sempre o valor absoluto,
arredondado (meio para longe do zero); as chaves `_antes` valem quando o valor **arredondado** é
negativo, e o zero usa a versão "depois" (−0,4 ms é "0 ms depois do clique"). O resultado explica o
número ("Em média, suas teclas chegaram ao app 42 milésimos de segundo depois de cada clique…") e
diz que não é uma nota. A variação dos toques saiu da tela: continua guardada (`dispersao_ns`, e
recalculável do `medicao_json`).

### 6. Onde guardar: Room, tabela `calibracao`, banco na versão 2
- Cada calibração aceita é uma linha (o histórico fica): `id`, `inicio_epoch_ms` (relógio de parede,
  só para a data), `atraso_ns`, `dispersao_ns`, `cliques_casados`, `cliques`, `saida_de_audio`
  (código: `alto_falante`, `fone_com_fio`, `bluetooth`, `usb`, `outra`, `desconhecida`),
  `versao_do_app`, `versao_das_regras` (da calibração, hoje 2: as regras do ciclo 2) e
  `medicao_json`: os instantes dos cliques e das teclas, relativos ao primeiro clique, em JSON com
  versão. É a regra 5 aplicada à calibração: dá para recalcular se o algoritmo melhorar.
- **`medicao_json` na versão 2**, com o diagnóstico do som: `saltos_do_relogio`,
  `cliques_com_instante` (só para quem lê o JSON: a leitura o tira de `cliques_ns` e ignora o gravado,
  mesmo que não bata) e `saida_no_inicio` / `saida_no_fim`. A leitura aceita a versão 1 (das versões
  de teste), com o diagnóstico como desconhecido.
- **Vale a última de cada saída do som** (maior `id` daquela `saida_de_audio`), escolhida no `:core`
  (`calibracaoQueVale`): quem calibrou o alto-falante e depois o Bluetooth volta a ter o atraso do
  alto-falante ao desconectar o Bluetooth. Sem saber a saída de agora, vale a mais nova de todas. Uma
  saída sem calibração não herda a de outra: o Início diz "Atraso ainda não calibrado para a saída do
  som de agora (…)…" (no Bluetooth, sugere o alto-falante ou um fone com fio). Uma calibração recusada
  não é salva e não apaga a anterior. O esquema não muda: a consulta é
  `WHERE id IN (SELECT MAX(id) … GROUP BY saida_de_audio)`.
- **Só valem as calibrações das regras de hoje** (`versao_das_regras` igual à atual,
  `valeNasRegrasDeHoje`): uma da versão 1, que aceitava até 400 ms (quem reagia ao clique), fica
  guardada, mas não vale, e a saída dela aparece como não calibrada.
- **Uma linha que não pode ser lida não derruba a lista:** o repositório Room a pula, com um aviso no
  log, e segue com as outras. Como a consulta traz só a última de cada saída, uma última corrompida
  deixa aquela saída como não calibrada (não volta à anterior); com o app gravando o próprio JSON,
  isso não deve acontecer.
- **A saída de agora** vem do `AudioManager` (`SomDoCelular`, no `:app`): no Android 13 em diante,
  `getAudioDevicesForAttributes` com os atributos do metrônomo (o aparelho que o Android escolheria;
  se ele não diz nenhum, a saída fica desconhecida, sem palpite);
  antes, a mais provável entre as conectadas (`SaidaDeAudio.provavel`, no `:core`: Bluetooth, fone com
  fio, USB, alto-falante; o SCO das ligações é ignorado). Um `AudioDeviceCallback` acompanha as
  trocas, e relê de novo 700 ms depois (o aviso pode chegar antes de o som mudar de caminho). Nenhuma
  permissão. Durante os cliques, essa saída vai para a tentativa, que para o som se ela mudar (§5).
- **O Início acompanha** as calibrações (um `Flow` do Room) e a saída de agora: uma calibração que
  termina de ser guardada depois de o aluno voltar ao Início, ou um fone que conecta, mudam a linha
  sozinhos.
- **Por que Room, e não SharedPreferences ou DataStore:** o backup em JSON da Iteração 4 exporta um
  banco só; o histórico cabe sem esforço; e o caminho de migração, que a parte B vai precisar de
  qualquer jeito (a execução com metrônomo guarda o BPM e o atraso usado), fica testado já. DataStore
  seria uma dependência nova; SharedPreferences, um segundo lugar para exportar.
- **Migração 1 → 2:** só `CREATE TABLE calibracao`; as execuções não mudam. Teste (Robolectric): cria
  o banco da versão 1 a partir do `1.json` versionado, com execuções, abre com o Room da versão 2 e a
  migração (o próprio Room confere o esquema depois de migrar), e lê as execuções e uma calibração
  nova. O esquema 2 é exportado e versionado (`app/schemas/.../2.json`).
- `RepositorioDeCalibracoes` (interface no `:core`: `salvar` e `ultimasPorSaida`) e a implementação
  Room no `:app`, que também a oferece como `Flow` (`CalibracoesObservaveis`: o `:core` não usa
  coroutines).

### 7. Telas
- **Início:** abaixo de "Testar o piano", a linha do atraso da saída do som de agora ("Atraso
  calibrado: 42 ms depois do clique (alto-falante do celular).", "… 12 ms antes do clique (…).",
  "Atraso do som ainda não calibrado. Ele só vai ser usado a partir da fase 4, …", "Atraso ainda não
  calibrado para a saída do som de agora (…). …" ou, no Bluetooth sem calibração, a sugestão do
  alto-falante ou de um fone com fio) e o botão "Calibrar o atraso". Nenhum número com sinal.
- **Calibrar o atraso**, na ordem do `ux/telas.md`:
  - antes de começar: o pulso, em letra maior, no topo (a instrução decisiva, que no ciclo 2 ficava
    escondida no meio do "como"); o aviso de interrupção, quando for o caso; como fazer; para que
    serve; o lembrete do volume; o do Bluetooth; a linha do atraso **só se a saída de agora tem
    calibração** (sem calibração, a tela não repete o convite do Início, e a duração aparece uma vez
    só); o piano; o aviso de volume baixo, quando for o caso; o Começar, ativo só com o piano
    conectado; o Voltar;
  - ouvindo: o piano, a linha da contagem que troca uma vez, o pulso e o Parar;
  - medido: o atraso (antes ou depois do clique), a saída, a explicação do número, o "guardado", o
    piano, o Voltar e o Calibrar de novo;
  - não medido: o motivo, o atraso que continua valendo nesta saída (sem número; não com o texto do
    Bluetooth, que já pede outra saída e outra calibração), o piano, o aviso de volume baixo, o
    Calibrar de novo e o Voltar.

  A tela fica acesa enquanto o metrônomo toca. O metrônomo para ao sair da tela, quando o app vai
  para o segundo plano ou quando a saída do som muda, mas não ao girar o celular. Se as calibrações
  não puderem ser lidas, a tela abre sem a linha do atraso, e dá para calibrar.

## Testes
- `:core`: a grade (contagem, acentos, frames sem deriva em 10 min a 108 BPM), o clique (começa no
  frame certo, acento mais forte, sem saturar), o misturador (blocos de qualquer tamanho dão o mesmo
  som, sem alocar; pulado, e não aprovado, numa JVM que não mede alocação), o relógio (pares exatos,
  com ruído, absurdos, deriva, salto real), o motor do metrônomo contra um `AudioTrack` simulado (o
  instante de cada clique a menos de 1 ms do real; a troca de texto no último clique da contagem; o
  par com frame não escrito; um par só não confirma; timestamps só depois de 0,6 s com o primeiro par
  1,5 s errado; um tropeço 5 ms depois de um clique, conferindo que nenhum par caiu entre o clique e
  o tropeço) e a calibração (bons, aluno atrasado constante, teclas a mais, faltando, espalhado, a
  dispersão na borda (30,3 aceita, 30,6 recusada com "31"), o atraso na borda (150,4 aceito, 150,6
  recusado com "151"; −80,4 aceito, −80,6 recusado com "81"), quem reage ao clique, adiantado, a
  ordem das recusas (230 ms e −120 ms espalhados recusam pelo atraso), o texto do Bluetooth (230 ms e
  −400 ms, sem o que continua valendo) e o do alto-falante, sem horário do som, saída que mudou no fim
  e durante os cliques, a troca antes dos instantes impossíveis, volume, a escolha por saída, as
  regras antigas, a medição v1 e v2, e o sentido em palavras, sem sinal).
- `:app` (Robolectric): a migração do banco, a última de cada saída (também pelo `Flow`, com uma nova
  emissão depois de guardar), uma linha corrompida que não derruba a boa, o `SomDoCelularAndroid`
  contra o `ShadowAudioManager` (a saída escolhida pelo Android, nenhuma escolhida dando desconhecida,
  o aviso de troca, a releitura e o volume), o fluxo da tela com um metrônomo falso, um som do celular
  falso e o `FakeNoteSource` (o som que para quando a saída muda, e o texto do Bluetooth sem o que
  continua valendo), o Início acompanhando as calibrações e a saída, e a tela (o "Leva cerca de" uma
  vez só).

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
- **Piano USB que também é placa de som, desconectando no meio:** com o som saindo pelo piano, o cabo
  que solta tira de uma vez o MIDI e a saída do som. A desconexão do piano e a troca da saída chegam
  quase juntas, e vale a que chegar primeiro: a tela pode dizer "a saída do som mudou" em vez de "o
  piano desconectou". Nos dois casos nada é guardado e o texto pede para calibrar de novo; o código
  não muda por isso.
- **O som real só se confere no celular:** volume, timbre do clique, se o Começar soa logo, e se o
  atraso medido é estável entre calibrações seguidas (o PR lista o que testar).
- **A saída de agora antes do Android 13 é uma estimativa:** com um fone com fio e um Bluetooth
  conectados juntos, o Android pode tocar pelo último conectado, e o app achar que é o Bluetooth. A
  calibração em si usa a saída que o `AudioTrack` informa; só a escolha de qual calibração mostrar no
  Início pode errar nesse caso raro, e a troca durante os cliques pode não ser vista na hora (a
  segunda proteção, do `AudioTrack`, recusa no fim).
- **`getRoutedDevice()` no laço do áudio:** é lido uma vez durante os cliques, quando o primeiro
  ganha instante (normalmente na contagem), além do fim. É uma chamada ao sistema, que aloca, no laço
  que não deveria alocar; uma vez só, o risco de um tropeço é baixo e fica registrado.
- **Para a parte B:** a calibração a aplicar numa execução deve ser escolhida pela `getRoutedDevice()`
  da sessão do metrônomo, a mesma fonte com que ela foi salva. A estimativa do `AudioManager` abaixo do
  Android 13 fica só para a linha do Início e para parar a calibração quando a saída muda.
