# 0004 — Núcleo do Hanon: dados, gerador e alinhamento em modo espera

- **Status:** proposta (aguarda o senior e o professor)
- **Data:** 2026-12-11
- **Iteração:** 2 (T2.1, T2.2, T2.3 e o núcleo puro da US-05)

## Contexto
- As fases 1 a 3 do Hanon nº 1 são em modo espera (PLANO §5): sem metrônomo, o app espera a nota
  certa antes de seguir e conta o acerto na primeira tentativa; a força por dedo só informa (§7).
- A futura tela Tocando precisa de um aviso discreto de "nota errada" na hora (§10), então o
  alinhamento tem de ser incremental, um evento por vez.
- CLAUDE.md: lógica no `:core`, puro e testado (regra 2); limiares e textos em arquivos de dados
  (regra 4). Os dados do Hanon são provisórios até a conferência com a partitura (§6, §12).
- Quando o cabo cai e volta, chegam notas e pedais "sem par" (uma tecla tocada sem a nota solta, um
  pedal solto sem ter sido pressionado; pendência da Iteração 1 no BACKLOG).
- Esta história é só o núcleo: a persistência (Room) e as telas vêm em PRs seguintes.

## Decisão

### 1. Onde ficam os dados
- `hanon-01.json` e `progression.json` são recursos do `:core`, em
  `core/src/main/resources/pianocoach/`. Os testes leem os arquivos reais; o app vai lê-los pelo
  classloader (`Recursos.lerTexto(Recursos.HANON_01)`), sem nada do Android. Recursos Java de uma
  dependência JVM entram no APK.
- A API recebe o **texto** do JSON (`lerExercicio(json)`, `lerProgressao(json)`); ler o recurso é à
  parte.
- Leitura com `kotlinx-serialization-json` 1.13.0 (plugin `org.jetbrains.kotlin.plugin.serialization`
  na versão do Kotlin), como `implementation` do `:core`: a API pública não expõe tipos dela. A
  leitura é estrita: campo faltando, campo desconhecido ou tipo errado dão erro. Os JSON viram
  classes privadas de leitura e depois o modelo (`model`), que confere os valores. Qualquer problema
  vira `DadosInvalidosException` (um `IllegalArgumentException`) com o arquivo, o campo e o motivo em
  pt-BR, por exemplo `Exercício inválido: subida: dedos_md tem 7 dedos, mas graus tem 8 notas`.

### 2. Formato dos dados
- **`hanon-01.json`:** exatamente o exemplo do PLANO §6, com `"conferido": false`. Nomes de nota em
  notação científica (`C4` = 60; `notaDoNomeCientifico`, o inverso de `nomeCientifico`). Por
  enquanto só a tonalidade `C`; a nota inicial de cada metade tem de ser da escala de Dó maior.
  Na leitura, o exercício completo é gerado uma vez nas duas mãos, para recusar logo uma nota fora
  do MIDI.
- **`progression.json`:** `{"fases": [...]}`, cada fase com `numero`, `nome`, `trecho`
  (`{"tipo": "primeiro_grupo", "repeticoes": 4}`, `{"tipo": "subida"}` ou `{"tipo": "completo"}`),
  `maos` (`direita`, `esquerda`, `juntas`), `modo` (só `espera` por enquanto), `avalia` e `informa`
  (`notas`, `sincronia`, `igualdade_de_forca`) e `aprovacao`
  (`{"execucoes_seguidas": 3, "acerto_primeira_minimo": 0.95}`, uma fração).
  - Só as fases 1 a 3. As fases 4 a 6 vão acrescentar `modo: "metronomo"`, a figura, o BPM e outra
    regra de aprovação; o formato aceita campos novos sem mudar os atuais.
  - No modo espera, `avalia` tem de ser só `notas` (é o que a regra de aprovação mede). A
    igualdade de força (§7) e a sincronia da fase 3 (§5, "informativa") vão em `informa`.
  - Os valores são os iniciais do PLANO §5 e passam pelo professor.

### 3. Modelo e gerador
- `NotaEsperada(tempoEmBatidas, alturaMidi, mao, dedo, duracaoBatidas, grupo)`:
  - `tempoEmBatidas` e `duracaoBatidas` são `Double`. Nas fases sem figura (1 a 3), cada nota do
    padrão vale 1 batida e a posição só dá a ordem e a simultaneidade.
  - `grupo` (a partir de 1) foi acrescentado ao formato do §6 para os agregados por grupo e para o
    futuro "notas erradas no grupo X". No trecho "primeiro grupo × N", é a repetição. A nota final
    do exercício completo forma um grupo só dela (o 29º no Hanon nº 1).
  - `dedo` é `null` na nota final: o formato do §6 não traz o dedo dela, e o código não inventa um.
- `gerarNotas(exercicio, trecho, maos)`: graus diatônicos de Dó maior a partir da primeira nota de
  cada grupo; cada grupo começa um grau acima na subida e abaixo na descida; ME = MD −
  `distancia_maos_semitons`, com os dedos da ME; o completo termina com a nota final, de duração
  `duracao_tempos`. "Só a subida" não tem a nota final. A lista sai em ordem de tempo, MD antes da
  ME no mesmo tempo.

### 4. Alinhamento em modo espera (`AlinhadorModoEspera`)
- **Incremental:** `receber(evento)` responde na hora `NotaCerta(passoConcluido, terminou)`,
  `NotaErrada(nota)` ou `Ignorado`; `resultado()` só depois de `terminou` (antes, é erro). Sem
  relógio: o instante é o `instanteNs` do evento. Uma instância por execução, numa thread só.
- **Passos:** as notas com o mesmo `tempoEmBatidas`; com as mãos juntas, a da MD e a da ME. O passo
  termina quando todas foram tocadas, em qualquer ordem. Por enquanto, no máximo uma nota de cada mão
  por passo (acordes numa mão ficam para as músicas).
- **Eventos:** só `NotaLigada` conta. `NotaDesligada` e `Controle` (pedal) são ignorados, o que já
  resolve as notas e os pedais sem par depois de o cabo cair. Repetir uma tecla já aceita no passo
  atual é ignorado, não é erro.
- **Nota errada:** qualquer outra `NotaLigada` com o passo pendente, inclusive uma nota do passo
  seguinte tocada antes de terminar o atual. A nota esperada pendente mais próxima em altura perde o
  acerto na primeira tentativa; num empate, as duas perdem. A distância usa a tecla esperada com o
  deslocamento de oitava da mão, ou 0 (a oitava escrita) enquanto ele não é conhecido. O total de
  notas erradas conta cada tecla errada.
- **Acerto na primeira tentativa (por nota):** a nota foi tocada sem que nenhuma nota errada
  tivesse sido atribuída a ela antes.
- **Oitava tolerante (§6):** até a primeira nota certa de uma mão, vale a mesma classe de altura em
  qualquer oitava; o deslocamento (múltiplo de 12) fica fixo para a mão até o fim da execução. Uma
  mão com a oitava já fixa tem preferência sobre uma sem oitava para a mesma tecla.
- **Primeiro passo das mãos juntas (a mesma nota nas duas mãos):** a primeira tecla serve às duas
  mãos, então a decisão espera a segunda, que tem de ser outra tecla. Com as duas, a mais grave vai
  para a nota esperada mais grave (a ME) e a mais aguda para a MD. Isso generaliza o "vai para a mão
  cuja nota esperada estiver mais perto" para o par: é a atribuição de menor distância total.
  - Por quê: decidir só pela primeira tecla troca as mãos quando as duas estão deslocadas. Com as duas
    mãos uma oitava acima (MD C5, ME C4) e a ME chegando primeiro, o C4 está mais perto do C4
    esperado da MD; com as duas uma oitava abaixo e a MD primeiro, o C3 está mais perto do C3 da ME.
    A troca não muda as notas certas, mas põe a força de uma mão na outra (dedo fraco na mão
    errada). O Hanon original pode estar numa oitava diferente da do arquivo provisório, e a ordem
    em que as mãos chegam num passo simultâneo é sorte.
  - Uma nota errada entre a primeira e a segunda tecla conta para a nota que ficar com a segunda
    (a da mão que ainda não tinha tocado). Antes da primeira tecla, vale a regra geral, na oitava
    escrita.
- **Resultado (`ResultadoModoEspera`):** por nota esperada, `NotaAvaliada(esperada,
  acertouNaPrimeira, teclaTocada, forca, instanteNs)`, com a força e o instante do toque certo.
  Agregados, em frações de 0 a 1: acerto na primeira tentativa geral (o que a aprovação usa), por mão
  e por grupo; total de notas erradas; força média por dedo, por mão (a nota final, sem dedo, fica de
  fora); coeficiente de variação da força por mão (desvio padrão populacional ÷ média, todas as notas
  da mão), só informativo. A força usa o toque certo de cada nota, mesmo das que não saíram na
  primeira.

### 5. Progressão (núcleo da US-05)
- `Fase.aprova(acertoPrimeira)`: `acertoPrimeira >= acerto_primeira_minimo`.
- `Fase.situacao(historico)`, com o histórico de aprovadas e reprovadas da mais antiga para a mais
  recente: aprovadas seguidas no fim (o "1 de 3"), quantas a fase exige (`execucoes_seguidas`) e se
  ela foi concluída. Concluída = houve em algum momento N aprovadas seguidas; continua concluída se o
  aluno voltar a ela e for reprovado.
- `Progressao.proxima(fase)`: a fase seguinte, ou `null` depois da última que existe (hoje, a 3).
- Fora daqui: recuo, escada de tempo, nivelamento e transferência entre mundos.

### 6. `PerformanceSynth`
- Nas fontes de teste do `:core`, pacote `teste` (PLANO §9). Gera os `MidiEvent` (ligada e
  desligada, com `instanteNs`) a partir das `NotaEsperada` e de um andamento, sem nada aleatório.
- Só as perturbações que os testes desta história usam: notas erradas (tecla errada e, um quarto de
  batida depois, a certa, como no modo espera), notas extras, oitava deslocada por mão, dedo fraco e
  a ME antes da MD. As de tempo (atraso, aceleração, staccato) ficam para a Iteração 3.

## Consequências
- As fases 1 a 3 podem ser jogadas assim que houver tela e persistência; trocar um limiar ou uma fase
  é editar o `progression.json`.
- Uma execução interrompida (piano desconectado, aluno desistiu) não tem resultado: `resultado()`
  exige o fim. Pausar ou descartar fica para a US-03.
- A sincronia da fase 3 está declarada em `informa`, mas ainda não é calculada; os instantes de cada
  nota já ficam no resultado para isso.
- O agente professor procura exercícios em `exercises/*.json` (`.claude/agents/professor.md`); os
  arquivos estão em `core/src/main/resources/pianocoach/`.
- O `:app` não muda nesta história. A biblioteca de JSON entra no APK pelo `:core`; os
  `META-INF/versions/9/module-info.class` dela já existem também no `kotlin-stdlib` e nas corrotinas,
  que o app empacota hoje. O CI confirma o APK.
