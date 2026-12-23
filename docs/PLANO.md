# PianoCoach — Plano do produto

## 1. Visão
Um professor que escuta. O aluno conecta o piano digital ao celular por USB, lê a partitura no próprio livro e toca. O app avalia notas, ritmo, igualdade de toque, legato e sincronia entre as mãos, dá **uma** dica principal e conduz a progressão em fases, como num jogo, mas com interface sóbria. Tudo no aparelho, sem internet.

## 2. Persona
**Matheus** — toca há ~2 anos, autodidata, sem aulas, se considera iniciante. Estuda ~1h/dia, 5–6 dias por semana. Quer dominar fundamentos para tirar músicas de ouvido e fazer arranjos próprios; aceita material clássico (Hanon, Czerny, Bach) como ferramenta. Tem um piano digital que conecta por USB ao celular Android.

## 3. Princípios
1. **Local-first:** sem permissão de internet; dados no aparelho; exportação/importação em JSON.
2. **Sem interface de jogo:** nada de teclado animado, notas caindo ou partitura na tela. O aluno lê do livro.
3. **Uma dica por vez:** o relatório destaca o problema mais importante e diz o que fazer.
4. **Gamificação discreta:** fases, escada de tempo, domínio por exercício, recordes e sequência de dias. Sem pontos chamativos.
5. **Recuar não é perder:** voltar uma fase ou baixar o BPM é apresentado como “consolidar”.
6. **Controle antes de velocidade:** a progressão nunca empurra BPM se notas e ritmo ainda não estão sólidos.

## 4. Glossário
- **Mundo:** um exercício (ex.: Hanon nº 1).
- **Fase:** etapa dentro de um mundo (1 a 6, mais bônus).
- **Execução:** uma tentativa completa de uma fase, avaliada e salva.
- **Sessão:** conjunto de execuções em um mesmo uso do app.
- **Modo espera:** sem metrônomo; o app espera cada nota, no tempo do aluno. Se o aluno erra e segue lendo, o app o acompanha depois de 3 notas certas seguidas (ADR 0004, seção 9); a nota que ficou para trás não conta como certa de primeira.
- **Modo metrônomo:** com metrônomo; o app avalia o tempo de cada nota.
- **Escada de tempo:** aumento de BPM ao acumular execuções aprovadas.
- **Domínio:** quanto do mundo foi conquistado (fase atual e BPM atingido).

## 5. Progressão (valores iniciais; ajustáveis em `progression.json` e revisados pelo professor)

| Fase | Nome | Trecho | Mãos | Figura | Modo | Avalia | Aprovação |
|---|---|---|---|---|---|---|---|
| 1 | Reconhecimento | padrão do 1º grupo (8 notas) × 4 repetições | MD | — | espera | notas | 3 execuções seguidas com ≥ 95% de acertos na primeira tentativa |
| 2 | Espelho | idem | ME | — | espera | notas | idem |
| 3 | Encaixe | idem | juntas | — | espera | notas, sincronia (informativa) | idem |
| 4 | Subida | só a parte ascendente | juntas | semínimas | metrônomo 60 → 80 | notas, ritmo | 3 execuções aprovadas no BPM-alvo da fase |
| 5 | Ida e volta | exercício completo | juntas | colcheias | metrônomo 60 → 80 | notas, ritmo, sincronia | idem |
| 6 | Chefão | exercício completo | juntas | semicolcheias | metrônomo 60 → 108 | tudo (notas, ritmo, igualdade, legato, sincronia, pedal) | 108 BPM com 3 execuções aprovadas = mundo dominado |
| Bônus | Variações | completo | juntas | ritmos pontuados, dinâmicas (forte/piano) | metrônomo | tudo | opcional |

**Execução aprovada (fases 4–6):** notas ≥ 95%, pelo menos 85% das notas com ritmo “bom” e nenhum achado de severidade alta nas métricas que a fase avalia.

**Escada de tempo:** 3 execuções aprovadas seguidas no BPM atual → +4 BPM. O BPM inicial de cada fase pode ser menor que 60 se o nivelamento indicar.

**Recuo sem punição:** 3 execuções reprovadas seguidas → o app sugere (sem impor) baixar 4 BPM ou, se já estiver no mínimo, voltar uma fase. A mensagem fala em “consolidar”.

**Nivelamento (opcional, ao entrar num mundo):** o aluno toca a fase 5 a 60 BPM uma vez. Se aprovar, vai direto para a fase 6; senão, começa na fase 1.

**Transferência entre mundos:** a partir do 2º mundo dominado, as fases 1–3 exigem 1 execução aprovada em vez de 3.

**Treino do dia (iteração futura):** aquecimento, mundo atual e revisão rápida de um mundo antigo, priorizando pontos fracos.

## 6. Exercícios — formato de dados

Os exercícios do Hanon 1–20 seguem um padrão de 8 notas que é transposto grau a grau pela escala de Dó maior na subida e espelhado na descida. As duas mãos tocam as mesmas notas em oitavas diferentes. Por isso cada exercício é descrito por um padrão e expandido por um **gerador** no `:core`.

```json
{
  "id": "hanon-01",
  "titulo": "Hanon nº 1",
  "fonte": "C.-L. Hanon, Le Pianiste virtuose (1873) — domínio público",
  "compasso": "2/4",
  "tonalidade": "C",
  "subida":  { "graus": [0,2,3,4,5,4,3,2], "dedos_md": [1,2,3,4,5,4,3,2], "dedos_me": [5,4,3,2,1,2,3,4],
               "nota_inicial": "C4", "grupos": 14 },
  "descida": { "graus": [0,-2,-3,-4,-5,-4,-3,-2], "dedos_md": [5,4,3,2,1,2,3,4], "dedos_me": [1,2,3,4,5,4,3,2],
               "nota_inicial": "G6", "grupos": 14 },
  "final":   { "nota": "C4", "duracao_tempos": 2 },
  "distancia_maos_semitons": 12,
  "conferido": false
}
```

- **`"conferido": false`** até o Matheus e o agente professor compararem com a partitura (os PDFs do IMSLP que o Matheus vai fornecer). Os valores acima são **provisórios**, em especial `nota_inicial`, `grupos`, `final` e `distancia_maos_semitons`.
- **Oitava tolerante:** na primeira nota de cada mão em cada execução, o app aceita a mesma classe de altura em qualquer oitava, e essa passa a ser a oitava da mão. Se depois a mão tocar a nota esperada em outra oitava, o app aceita e passa a usar a oitava nova (não é erro; fica registrado), desde que a mão esquerda continue abaixo da direita. Se a mão tocar de novo a última nota dela em outra oitava (o “dó de teste” antes de começar, ou a mão que subiu e voltou), ela se reposicionou: também não é erro e fica registrado. Com as mãos juntas, a mesma nota nas duas mãos espera as duas teclas, e a mais grave é da esquerda. Assim, diferença de oitava entre edições ou teclados não invalida a execução (ADR 0004).
- O gerador produz uma lista de `NotaEsperada(tempo_em_batidas, altura_midi, mao, dedo, duracao_batidas, grupo)`. A figura rítmica da fase (semínima, colcheia, semicolcheia) define a duração de cada nota; sem figura (fases 1–3), cada nota vale 1 batida. O `grupo` (o bloco de 8 notas, ou a repetição) serve ao relatório (“no grupo 3”). O formato não traz o dedo da nota final, que fica sem dedo (ADR 0004).
- **Futuro:** músicas importadas em MusicXML (exportadas do MuseScore) são convertidas para a mesma lista de `NotaEsperada`.

## 7. Métricas (valores iniciais; em `progression.json`)

Notação: `d_i` = desvio de tempo da nota *i* = (instante tocado − latência calibrada) − instante esperado na grade do metrônomo. A grade começa no primeiro tempo após o compasso de contagem.

| Métrica | Definição | “Bom” (inicial) | Achado gerado |
|---|---|---|---|
| Notas | % de notas esperadas tocadas com a altura certa; conta erradas, faltando e extras | ≥ 95% | “notas erradas no grupo X” |
| Ritmo por nota | \|d_i\| ≤ max(25 ms, 20% da duração da nota) | ≥ 85% das notas | — |
| Tendência | mediana de d_i | entre −20 e +20 ms | “adiantado” / “atrasado” |
| Consistência | desvio padrão de d_i | ≤ 35 ms | “ritmo irregular” |
| Deriva | inclinação de d_i ao longo da execução | \|incl.\| ≤ 10 ms por compasso | “acelerando” / “desacelerando” |
| Igualdade de força | coef. de variação da velocity por mão | ≤ 0,12 | — |
| Dedo fraco | média de velocity do dedo < 85% da média da mão | — | “4º dedo da MD mais fraco (−22%)” |
| Dedo atrasado | dedo com mediana de d_i > tendência da mão + 20 ms | — | “4º dedo da ME chega atrasado” |
| Legato | sobreposição = fim da nota atual − início da próxima, na mesma mão | entre 0 e 60 ms | < −20 ms “notas soltas”; > 100 ms “notas embolando” |
| Sincronia | \|início MD − início ME\| nas notas simultâneas | ≤ 30 ms | “mãos desencontradas” |
| Pedal | CC64 ≥ 64 durante a execução | sem pedal | “o Hanon é sem pedal” |

No **modo espera** (fases 1–3) não há métricas de tempo: conta-se acerto na primeira tentativa por nota e, como informação, igualdade de força por dedo.

## 8. Feedback
- Cada métrica gera **achados** `(tipo, severidade 0–1, mão, dedo, trecho)`.
- **Prioridade:** notas > ritmo (tendência e deriva) > sincronia > dedo atrasado > igualdade e dedo fraco > legato > pedal. Corrigir o básico primeiro.
- O relatório mostra **1 dica principal** e no máximo **2 secundárias**.
- Os textos ficam em `feedback_pt.json`, com marcadores (`{mao}`, `{dedo}`, `{pct}`, `{grupo}`) e sempre com uma ação concreta.

Exemplo de relatório (fase 6, 72 BPM):

```
Execução reprovada — falta pouco.

Dica principal
O 4º dedo da mão direita está 22% mais fraco que os outros.
Toque só a mão direita a 60 BPM, pensando em deixar o 4º dedo cair
com o peso do braço, sem empurrar.

Também notei
• Você acelera um pouco na descida.
• Notas um pouco soltas na mão esquerda.

Notas 98% · Ritmo bom 81% · Execuções aprovadas neste BPM: 1 de 3
```

## 9. Arquitetura

**Stack:** Kotlin, Jetpack Compose (Material 3, tema sóbrio), Coroutines/Flow, Room, kotlinx.serialization. minSdk 26. Versões estáveis atuais do AGP e do Kotlin.

**Módulos**
- `:core` (Kotlin/JVM puro)
  - `midi` — `MidiEvent`, `LeitorMidi` (bytes → eventos, com o estado entre blocos em `EstadoDoLeitorMidi`), nomes das notas, escolha do aparelho, `MaquinaDeConexao` (estado da conexão e ações para o `:app`), `MonitorDeEventos` (lista da tela Testar o piano) (ADR 0002); blocos brutos: `BlocoMidi`, `ReceptorMidi` (na thread do MIDI: copia o bloco, lê os eventos e devolve o `BlocoRecebido` com a sequência e o estado de antes) e `bytesDoEvento` (ADR 0005)
  - `model` — `NotaEsperada`, `Mao`, `Exercicio`, `Trecho`, `Fase` (lidos dos JSON, com erro claro em `DadosInvalidosException`) (ADR 0004)
  - `gravacao` — os eventos brutos de uma execução (regra 5): `GravadorMidi` (grava os blocos de uma fonte, conta as perdas pela sequência e entrega os eventos do próprio leitor: o que se avalia é o que se grava), `FormatoMidiBruto` (binário versionado em gzip, até 1,5 MiB descomprimido, para que toda gravação volte do banco) e `reproduzir` (ADR 0005)
  - `execucao` — `Execucao` (situação, marca de fase concluída, resumo em JSON versionado, eventos brutos e metadados de versão), `execucaoDoModoEspera` (monta a execução a partir do alinhador e da gravação e decide o veredito), a interface `RepositorioDeExecucoes`, `salvarDoModoEspera` (a única forma de o app salvar; montar ou salvar à mão exige opt-in) e `progressoDoMundo` (ADR 0005)
  - `dados` — leitura comum dos JSON (interna): erros em pt-BR com o arquivo e o campo; o modelo não conhece a biblioteca de JSON
  - `exercicios` — leitura do JSON do exercício e gerador do Hanon
  - `alinhamento` — modo espera (`AlinhadorModoEspera`: incremental, um evento por vez, oitava tolerante, par das mãos juntas, reposicionar a mão, dona da tecla errada pela altura, repetições ignoradas, sincronia informativa só dos passos limpos; ADR 0004) e, na Iteração 3, modo metrônomo (casamento guloso por altura dentro de uma janela de tempo, com tolerância a notas extras ou faltando e oitava tolerante)
  - `metricas` — cálculos da seção 7
  - `feedback` — achados → relatório priorizado
  - `progressao` — máquina de estados de fases, escada de tempo, recuo, nivelamento (por enquanto: leitura do `progression.json`; o veredito da execução, permanente: aprovada, reprovada ou não conta, com eventos perdidos ou o piano desconectado; aprovadas e reprovadas seguidas, sem contar as que não contam; a conclusão da fase, decidida ao salvar a execução que a conclui e nunca tirada; e o progresso do mundo, calculado das execuções: a fase atual é a seguinte à maior concluída. Os números das fases são permanentes: fases novas só no fim; ADR 0005)
  - `teste/PerformanceSynth` (nas fontes de teste) — gera performances sintéticas a partir de `NotaEsperada` com perturbações (por enquanto: notas erradas, notas extras, oitava deslocada, dedo fraco, força diferente em notas escolhidas, mãos desencontradas; atraso constante, aceleração e staccato vêm com o metrônomo)
  - Dados: `hanon-01.json` e `progression.json` em `core/src/main/resources/pianocoach/`, lidos pelo classloader (`Recursos`); a API recebe o texto do JSON
- `:app` (Android)
  - `midi` — `NoteSource` (interface com os `eventos` e os `blocos` brutos) e `FonteComConexao` (e o estado da conexão); `UsbMidiSource` via `MidiManager`, executando as ações da `MaquinaDeConexao`; `FakeNoteSource` só na build debug, também com blocos brutos (ADR 0005)
  - `audio` — metrônomo com `AudioTrack` em modo de baixa latência; cliques agendados por frame e mapeados para `System.nanoTime` com `AudioTrack.getTimestamp`; acento no 1º tempo; compasso de contagem
  - `dados` — Room (KSP e o plugin do Room): a tabela `execucao` (situação, marca de fase concluída e os eventos brutos compactados), esquema exportado e versionado em `app/schemas/`, `RepositorioRoom` e a leitura do `progression.json` em `Dispatchers.IO`. O progresso por mundo é calculado das execuções, sem tabela. `Config` (latência, dispositivo) vem na Iteração 3 (ADR 0005)
  - `ui` — telas da seção 10
  - injeção de dependência manual (sem framework)

**Tempo:** os eventos de `MidiReceiver.onSend` trazem timestamp em nanossegundos no domínio de `System.nanoTime()`. Metrônomo e MIDI usam o mesmo relógio. Nada pesado nas threads de MIDI e de áudio. A execução gravada guarda os instantes a partir do início dela; o relógio de parede só dá a data no histórico.

**Calibração de latência:** o aluno toca uma tecla junto com 12 cliques; a mediana do desvio vira a latência calibrada (salva em `Config`). Recomendado antes da primeira fase com metrônomo, e sempre que trocar de fone ou caixa de som.

**Backup:** exportar e importar todos os dados como JSON via Storage Access Framework.

## 10. Telas (todas sóbrias, praticamente texto)
1. **Início** — status do piano (conectado/desconectado, nome do aparelho); “Hoje”: mundo, fase e BPM atuais, botão **Começar**; lista de mundos (bloqueado / em andamento / dominado).
2. **Preparação** — instrução curta. Ex.: “Fase 1 · Reconhecimento. Mão direita. Toque o padrão do primeiro grupo 4 vezes. Sem metrônomo.” Botão **Começar**.
3. **Tocando** — quase vazia: fase e repetição atual; no modo espera, aviso discreto em texto quando a nota está errada; no modo metrônomo, só o compasso atual. Tela sempre ligada.
4. **Relatório** — aprovada ou não, dica principal, até 2 secundárias, números resumidos, progresso (“1 de 3”), botões **De novo** e **Continuar**; sugestão de consolidar quando aplicável.
5. **Mundo** — fases, BPM máximo, recordes, histórico de execuções.
6. **Configurações** — calibrar latência, dispositivo MIDI (escolha manual, inclusive Bluetooth; até lá, o app usa só aparelhos USB: o conectado há mais tempo, entre os que têm porta de saída), exportar/importar dados. Dá acesso também a **Testar o piano**: o monitor de eventos MIDI (notas com a força, pedal, outros controles), que existe em todas as builds, inclusive a de release, e por enquanto é aberto pelo botão do Início (ADR 0002).
7. **Debug** (só na build debug) — teclado virtual na tela Testar o piano, para testar sem o piano. O monitor de eventos deixou de ser exclusivo da debug e virou a tela Testar o piano (item 6; ADR 0002).

## 11. Build e entrega (sem computador)
- GitHub Actions: em todo push na `main`, roda `:core:test`, gera o APK e cria uma **Release** `build-<n>` com o APK anexado. Em PRs, gera o APK **PianoCoach (PR)** (id terminado em `.pr`, instalado ao lado do app normal) como artifact e como pré-lançamento `pr-<número>`, trocado a cada push e apagado quando o PR fecha (ADR 0003).
- `versionCode` = número da execução do CI, para o APK novo atualizar o antigo.
- **Assinatura fixa:** gerar uma keystore uma única vez e guardá-la como secret do repositório em base64 (ou, num repo privado, versionar `app/ci.keystore`). Sem isso, cada build sai com uma assinatura diferente e o Android recusa a atualização.
- O Matheus baixa o APK da Release no celular e instala.

## 12. Questões em aberto
- Conferir os dados do Hanon nº 1 com a partitura (nota inicial, quantidade de grupos, nota final, distância entre as mãos).
- Calibrar os limiares iniciais com execuções reais do Matheus.
- Nome definitivo do app.
