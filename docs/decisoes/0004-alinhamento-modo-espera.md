# 0004 — Núcleo do Hanon: dados, gerador e alinhamento em modo espera

- **Status:** aceita (senior e professor, ciclo 2 do PR)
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
- Na revisão do ciclo 1, o professor pediu regras novas para o alinhamento (A a E, o começo da
  execução e a sincronia da fase 3), e o senior, ajustes na leitura dos dados e no CI.

## Decisão

### 1. Onde ficam os dados
- `hanon-01.json` e `progression.json` são recursos do `:core`, em
  `core/src/main/resources/pianocoach/`. Os testes leem os arquivos reais; o app vai lê-los pelo
  classloader (`Recursos.lerTexto(Recursos.HANON_01)`), sem nada do Android. Recursos Java de uma
  dependência JVM entram no APK.
- A API recebe o **texto** do JSON (`lerExercicio(json)`, `lerProgressao(json)`); ler o recurso é à
  parte. `Recursos.lerTexto` faz IO: no app, chame fora da main thread e guarde o resultado.
- O CI confere, com `unzip -l` no APK de release, que `pianocoach/hanon-01.json` e
  `pianocoach/progression.json` estão dentro dele.
- Leitura com `kotlinx-serialization-json` 1.13.0 (plugin `org.jetbrains.kotlin.plugin.serialization`
  na versão do Kotlin), como `implementation` do `:core`: a API pública não expõe tipos dela. Só o
  pacote `dados` (`lerDados`, `noCampo`, internos) e os leitores usam a biblioteca; o modelo não a
  importa.
- O que a leitura recusa: campo faltando, campo desconhecido e texto no lugar de número. Número e
  booleano entre aspas (`"14"`, `"false"`) são aceitos, porque a biblioteca os lê assim; os valores
  são conferidos pelo modelo. Os JSON viram classes privadas de leitura e depois o modelo (`model`).
  Qualquer problema vira `DadosInvalidosException` (um `IllegalArgumentException`) com o arquivo, o
  campo e o motivo em pt-BR, por exemplo `Exercício inválido: subida: dedos_md tem 7 dedos, mas
  graus tem 8 notas`.

### 2. Formato dos dados
- **`hanon-01.json`:** exatamente o exemplo do PLANO §6, com `"conferido": false`. Nomes de nota em
  notação científica (`C4` = 60; `notaDoNomeCientifico`, o inverso de `nomeCientifico`). Por
  enquanto só a tonalidade `C`; a nota inicial de cada metade e a nota final têm de ser da escala de
  Dó maior. Na leitura, o exercício completo é gerado uma vez nas duas mãos, para recusar logo uma
  nota fora do MIDI; o erro diz a metade, o grupo e, para a ME, o campo (`Exercício inválido:
  descida, grupo 9: com distancia_maos_semitons = 12, a mão esquerda sai do MIDI (0..127): -1`).
- **`progression.json`:** `{"fases": [...]}`, cada fase com `numero`, `nome`, `trecho`
  (`{"tipo": "primeiro_grupo", "repeticoes": 4}`, `{"tipo": "subida"}` ou `{"tipo": "completo"}`),
  `maos` (`direita`, `esquerda`, `juntas`), `modo` (só `espera` por enquanto), `avalia` e `informa`
  (`notas`, `sincronia`, `igualdade_de_forca`) e `aprovacao`
  (`{"execucoes_seguidas": 3, "acerto_primeira_minimo": 0.95}`, uma fração). A fase que informa a
  sincronia tem também `limites_informativos.sincronia` (seção 6), que não conta para a aprovação.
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
Regras revistas pelo professor e pelo senior no ciclo 2 do PR (letras A a E, como na revisão).

- **Incremental:** `receber(evento)` responde na hora `NotaCerta(passoConcluido, terminou,
  mudouDeOitava)`, `NotaErrada(nota, mao, adiantada)` ou `Ignorado`; `resultado()` só depois de
  `terminou` (antes, é erro). Sem relógio: o instante é o `instanteNs` do evento. Uma instância por
  execução, numa thread só.
- **Passos:** as notas com o mesmo `tempoEmBatidas`; com as mãos juntas, a da MD e a da ME. O passo
  termina quando todas foram tocadas, em qualquer ordem. Por enquanto, no máximo uma nota de cada mão
  por passo (acordes numa mão ficam para as músicas).
- **Eventos:** só `NotaLigada` conta. `NotaDesligada` e `Controle` (pedal) são ignorados, o que já
  resolve as notas e os pedais sem par depois de o cabo cair.
- **Começo da execução:** a execução começa na primeira nota certa. Teclas erradas antes dela são
  ignoradas e contadas à parte (`teclasAntesDeComecar`).
  - Por quê: o aluno costuma testar o som ou procurar a posição antes de começar; isso não é erro de
    leitura, e com 32 notas um erro já custa 3 pontos percentuais.
- **Primeira nota de cada mão:** vale a mesma classe de altura em qualquer oitava (a oitava
  tolerante do §6), e ela diz onde a mão está (o deslocamento, múltiplo de 12).
- **Primeiro passo das mãos juntas (a mesma nota nas duas mãos):** a primeira tecla serve às duas
  mãos, então a decisão espera a segunda, que tem de ser outra tecla. Com as duas, a mais grave vai
  para a ME e a mais aguda para a MD.
  - Por quê: decidir só pela primeira tecla troca as mãos quando as duas estão deslocadas. Com as duas
    mãos uma oitava acima (MD C5, ME C4) e a ME chegando primeiro, o C4 está mais perto do C4
    esperado da MD. A troca não muda as notas certas, mas põe a força de uma mão na outra (dedo fraco
    na mão errada). O Hanon original pode estar numa oitava diferente da do arquivo provisório, e a
    ordem em que as mãos chegam num passo simultâneo é sorte.
  - Uma tecla errada entre as duas conta logo no total, mas quem perde o acerto só se decide com a
    segunda tecla, pela regra A (com as duas teclas no lugar das notas esperadas). A resposta da hora
    leva um palpite de mão: a primeira tecla é da mão cuja nota escrita está mais perto, e a outra mão
    está no mesmo deslocamento.
- **Nota certa:** a tecla da nota pendente de uma mão, na oitava em que a mão está.
- **A. Dona da tecla errada:** a mão cuja nota esperada no passo atual (já tocada ou pendente, na
  oitava da mão; na escrita, se a mão ainda não tocou) está mais perto em altura. Com uma mão no
  passo, é dela.
  - Se a dona ainda deve a nota do passo, essa nota perde o acerto na primeira tentativa.
  - Se a dona já tocou no passo, a tecla conta como errada e tira o acerto da **próxima** nota dela.
  - Se a tecla é a próxima nota da dona (a primeira dela depois do passo atual), a resposta diz
    `adiantada = true`. Continua sendo erro.
  - Por quê: antes, a nota pendente mais próxima perdia, e a MD que adiantava a nota seguinte tirava o
    acerto da ME, que não tinha errado. Quem erra é a mão que tocou, e a tecla dela está perto de onde
    ela está.
- **B. Mudança de oitava:** uma tecla da dona (regra A) com a mesma classe de altura da nota
  pendente dela, em outra oitava, é aceita como certa, e a mão passa a estar nessa oitava. Não é erro:
  o resultado registra `MudancaDeOitava(mao, grupo, oitavas)` e a resposta, `mudouDeOitava = true`.
  - Com as duas mãos no exercício, só vale se a esquerda continuar abaixo da direita; senão é nota
    errada. A referência da outra mão é a tecla dela no passo (tocada, ou esperada na oitava dela)
    ou, se ela não está no passo, a última tecla aceita dela. Com as duas mãos no passo, a regra A
    já dá a tecla à mão do lado certo; a conferência pesa nos passos de uma mão só e na primeira nota
    de uma mão.
  - Por quê: com o deslocamento fixo para a execução inteira, uma primeira nota na oitava errada (o
    "dó de teste") travava a execução: toda nota seguinte virava erro. Mudar de oitava no meio do
    exercício também não é erro de leitura.
- **C. Repetição:** a última tecla aceita de uma mão, tocada de novo antes de essa mão tocar a nota
  seguinte, é ignorada em todas as fases e contada à parte (`repeticoesIgnoradas`).
  - Exceção: se a nota pendente da mão no passo atual é a mesma tecla (nota repetida na partitura),
    ela conta como essa nota. Se a mão já tocou no passo e a próxima nota dela é a mesma tecla, a
    repetição é ignorada: no modo espera, uma nota só conta no passo dela.
  - Por quê: tecla que "volta" sozinha, ou o aluno que reforça a nota, não é erro de leitura.
- **D. Empate na distância:** fica com a mão cuja última tecla (certa ou errada) está mais perto da
  tecla errada, ou seja, onde a mão está; persistindo, a direita. Uma tecla nunca tira o acerto de mais
  de uma nota.
  - Por quê: antes, no empate, as duas notas perdiam: um erro contava duas vezes.
- **Acerto na primeira tentativa (por nota):** a nota foi tocada sem que nenhuma tecla errada tivesse
  tirado o acerto dela antes. Só isso conta para a aprovação.

### 5. Resultado (`ResultadoModoEspera`)
- Por nota esperada, `NotaAvaliada(esperada, acertouNaPrimeira, teclaTocada, forca, instanteNs)`, com
  a força e o instante do toque certo; tecla de 0 a 127 e força de 1 a 127 (conferidas).
- Acerto na primeira tentativa geral (o que a aprovação usa), por mão e por grupo; total de notas
  erradas depois do começo; teclas antes de começar; repetições ignoradas; mudanças de oitava; as
  diferenças entre as mãos (sincronia, abaixo).
- **E. Força:** a força média por dedo e o coeficiente de variação por mão (desvio padrão
  populacional ÷ média) usam só as notas acertadas na primeira tentativa e com dedo. A nota final, sem
  dedo, fica de fora também da força da mão. Um dedo (ou uma mão) sem nenhuma dessas notas fica fora
  do mapa; o coeficiente exige pelo menos duas notas na mão.
  - Por quê: a nota corrigida sai com outra força (o aluno hesita ou reforça), e a nota final é longa
    e de outro caráter; as duas distorcem a comparação entre os dedos.

### 6. Sincronia da fase 3 (só informa)
- Em cada passo com as duas mãos, o alinhador guarda |instante MD − instante ME|, mas só se não houve
  tecla errada entre os dois toques do passo. Uma tecla errada antes do primeiro toque do passo não
  tira o passo da conta.
- `ResultadoModoEspera.sincronia(limites)` dá `ResumoDaSincronia(passosMedidos, medianaMs,
  fracaoJuntos, alerta)`, ou `null` sem nenhum passo medido (uma mão só).
- Os limites ficam no `progression.json`, na fase 3:
  `"limites_informativos": {"sincronia": {"juntos_ate_ms": 50, "alerta_se_mediana_acima_de_ms": 150}}`.
  "Junto" é diferença de até 50 ms; o alerta é mediana acima de 150 ms.
- **Não conta para a aprovação.** A aprovação vem só de `aprovacao` (acerto na primeira tentativa). O
  nome do bloco diz isso, e o modelo só aceita `limites_informativos.sincronia` numa fase que tem
  `sincronia` em `informa`, com as mãos juntas (e exige o bloco nessa fase).
- Os 30 ms do PLANO §7 são das fases com metrônomo. No modo espera o aluno lê e procura cada nota,
  então o professor escolheu limites mais largos, só para informar.

### 7. Progressão (núcleo da US-05)
- `Fase.aprova(acertoPrimeira)`: `acertoPrimeira >= acerto_primeira_minimo`.
- `Fase.situacao(historico)`, com o histórico de aprovadas e reprovadas da mais antiga para a mais
  recente: aprovadas seguidas no fim (o "1 de 3"), quantas a fase exige (`execucoes_seguidas`) e se
  ela foi concluída. Concluída = houve em algum momento N aprovadas seguidas; continua concluída se o
  aluno voltar a ela e for reprovado.
- `Progressao.proxima(fase)`: a fase seguinte, ou `null` depois da última que existe (hoje, a 3).
- Fora daqui: recuo, escada de tempo, nivelamento e transferência entre mundos.

### 8. `PerformanceSynth`
- Nas fontes de teste do `:core`, pacote `teste` (PLANO §9). Gera os `MidiEvent` (ligada e
  desligada, com `instanteNs`) a partir das `NotaEsperada` e de um andamento, sem nada aleatório.
- Só as perturbações que os testes desta história usam: notas erradas (tecla errada e, um quarto de
  batida depois, a certa, como no modo espera), notas extras, oitava deslocada por mão, dedo fraco,
  força diferente em notas escolhidas, a ME antes da MD e mãos desencontradas (a segunda mão N ms
  depois, nos passos escolhidos). As de tempo (atraso, aceleração, staccato) ficam para a
  Iteração 3.

## Consequências
- As fases 1 a 3 podem ser jogadas assim que houver tela e persistência; trocar um limiar ou uma fase
  é editar o `progression.json`.
- Uma execução interrompida (piano desconectado, aluno desistiu) não tem resultado: `resultado()`
  exige o fim. Pausar ou descartar fica para a US-03.
- O relatório (futuro `feedback`) tem o que mostrar além do acerto: teclas antes de começar,
  repetições, mudanças de oitava, notas adiantadas (na resposta da hora) e a sincronia da fase 3.
- O agente professor procura exercícios em `exercises/*.json` (`.claude/agents/professor.md`); os
  arquivos estão em `core/src/main/resources/pianocoach/`.
- O `:app` não muda nesta história. A biblioteca de JSON entra no APK pelo `:core`; os
  `META-INF/versions/9/module-info.class` dela já existem também no `kotlin-stdlib` e nas corrotinas,
  que o app empacota hoje. O CI confirma o APK.

## Riscos
- **Oitava (regra B):** qualquer oitava da nota pendente é aceita para a dona da tecla. Um esbarrão
  numa tecla da mesma classe, uma ou mais oitavas longe, conta como certo e muda a oitava da mão; a
  nota seguinte, na oitava antiga, aí vira uma nova mudança. O risco é deixar passar um esbarrão como
  certo, nunca o contrário; é pequeno (a tecla tem de ser da mão pela regra A e manter a esquerda
  abaixo da direita) e fica registrado em `mudancasDeOitava`: se o relatório mostrar muitas mudanças,
  vale rever a regra.
- **"Dó de teste" antes de começar na oitava certa:** o primeiro dó, em qualquer oitava, começa a
  execução. Tocar o C1 e depois começar no C4 custa um erro (o C4 vira tecla errada e a nota seguinte
  perde o acerto) e não trava mais a execução. Uma regra de "reposicionar" sem custo (repetir a
  primeira nota em outra oitava antes da segunda) fica como pergunta ao Matheus.
- **Sincronia com correção:** se uma mão erra antes do primeiro toque do passo e corrige depois de a
  outra tocar, o passo entra na conta com o atraso da correção.
- **Mão de cada tecla:** o app não sabe que mão tocou a tecla; adivinha pela altura. Com as mãos
  cruzadas (a esquerda acima da direita), as teclas vão para a mão errada.
