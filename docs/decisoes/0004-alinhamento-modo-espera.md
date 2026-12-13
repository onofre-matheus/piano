# 0004 — Núcleo do Hanon: dados, gerador e alinhamento em modo espera

- **Status:** aceita (senior e professor aprovaram no ciclo 3 do PR #4)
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
- Na revisão do ciclo 2, o senior achou execuções que travavam com as mãos juntas: no Hanon, as
  duas notas de cada passo são a mesma nota em oitavas diferentes, e a regra A dava a tecla certa à
  outra mão. O professor pediu que a mão pudesse se reposicionar sem custo (o "dó de teste") e que a
  sincronia viesse só dos passos limpos.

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
Regras revistas pelo professor e pelo senior nos ciclos 2 e 3 do PR (letras A a E, como na revisão).

- **Incremental:** `receber(evento)` responde na hora `NotaCerta(passoConcluido, terminou,
  mudouDeOitava)`, `NotaErrada(nota, mao, adiantada)` ou `Ignorado`; `resultado()` só depois de
  `terminou` (antes, é erro). Sem relógio: o instante é o `instanteNs` do evento. Uma instância por
  execução, numa thread só.
- **Passos:** as notas com o mesmo `tempoEmBatidas`; com as mãos juntas, a da MD e a da ME, e a da
  ME tem de estar abaixo da da MD (conferido ao criar o alinhador). O passo termina quando todas
  foram tocadas, em qualquer ordem. Por enquanto, no máximo uma nota de cada mão por passo (acordes
  numa mão ficam para as músicas).
- **Eventos:** só `NotaLigada` conta. `NotaDesligada` e `Controle` (pedal) são ignorados, o que já
  resolve as notas e os pedais sem par depois de o cabo cair.
- **Começo da execução:** a execução começa na primeira nota certa. Teclas erradas antes dela são
  ignoradas e contadas à parte (`teclasAntesDeComecar`).
  - Por quê: o aluno costuma testar o som ou procurar a posição antes de começar; isso não é erro de
    leitura, e com 32 notas um erro já custa 3 pontos percentuais.
- **Ordem:** cada tecla passa pelas regras abaixo nesta ordem, e a primeira que serve decide: par,
  nota certa, B, C, reposicionar, antes de começar, A e D.
- **Par (passo das duas mãos com a mesma classe de altura nas duas notas pendentes):** em qualquer
  passo, não só no primeiro, uma tecla dessa classe espera a segunda, que tem de ser outra tecla (a
  mesma é repetição, ignorada). Com as duas, a mais grave vai para a ME e a mais aguda para a MD, em
  qualquer oitava, e as mãos passam a estar nessas oitavas. A resposta à primeira tecla é só "certa";
  a mudança de oitava, se houver, vem na resposta à segunda.
  - Por quê: a primeira tecla serve às duas mãos, e qualquer escolha antes da segunda pode estar
    errada. Com a escolha errada, a nota que faltava à outra mão só podia ser tocada com a esquerda
    acima da direita, e a execução travava: toda tecla seguinte era erro. As seis sequências do
    senior (`C1 C4 C3 E4 E3 E3…`, `C2 C3 C4 E4 E3 E3…`, `C6 C3 C4 E3 E4 E4…`,
    `C1 C4 C3 E3 E4 E3 E3`, `C5 C4 E4 E3 E3…` e `C4 C3 E4 E1 F4 F3 F3…`) viraram testes, e um
    teste de invariante confere 172 começos tortos (dó de teste em cada oitava, escorregões de ±1 e
    ±2 oitavas em cada mão em passos do meio, as duas mãos deslocadas; a direita ou a esquerda
    primeiro): todos terminam sem erro.
  - Uma tecla errada entre as duas conta logo no total, mas quem perde o acerto só se decide com a
    segunda tecla, pela regra A (com as duas teclas no lugar das notas esperadas): se é a mão da
    primeira tecla, ela já tinha tocado, e a próxima nota dela perde; senão, a nota da segunda tecla
    perde. A resposta da hora leva um palpite de mão.
  - Também por quê: decidir só pela primeira tecla troca as mãos quando as duas estão deslocadas, e a
    troca põe a força de uma mão na outra (dedo fraco na mão errada).
- **Nota certa:** a tecla exata da nota pendente de uma mão, na oitava em que a mão está.
- **B. Mudança de oitava (pela classe de altura):** se uma só nota pendente tem a classe de altura
  da tecla, a tecla é dela, em qualquer oitava, desde que a esquerda continue abaixo da direita. A
  mão passa a estar nessa oitava. Não é erro: o resultado registra `MudancaDeOitava(mao, grupo,
  oitavas)` e a resposta, `mudouDeOitava = true`.
  - Vale para a primeira nota de cada mão (que diz onde a mão está) e para a nota repetida na
    partitura tocada em outra oitava: com a partitura C4 C4 D4, `C4 C5 D5` é a segunda nota no C5,
    não um reposicionamento.
  - A referência da outra mão é a tecla dela no passo (tocada, ou esperada na oitava dela) ou, se
    ela não está no passo, a última tecla aceita dela.
  - Mudou no ciclo 3: antes, a tecla tinha de ser da dona pela regra A, e a regra A, pela distância,
    dava a tecla à outra mão quando a mão estava longe da oitava esperada. Agora a regra A só decide
    teclas de outra classe.
  - Por quê: com o deslocamento fixo para a execução inteira, uma primeira nota na oitava errada
    travava a execução. Mudar de oitava no meio do exercício também não é erro de leitura.
- **C. Repetição:** a última tecla aceita de uma mão, tocada de novo, é ignorada em todas as fases e
  contada à parte (`repeticoesIgnoradas`).
  - Como a nota certa e a regra B vêm antes, a nota repetida na partitura conta como a nota (na
    mesma tecla ou em outra oitava). Se a mão já tocou no passo e a próxima nota dela é a mesma
    tecla, é repetição: no modo espera, uma nota só conta no passo dela.
  - Por quê: tecla que "volta" sozinha, ou o aluno que reforça a nota, não é erro de leitura.
- **Reposicionar a mão (a qualquer momento):** a tecla tem a classe de altura da última tecla aceita
  de uma mão, em outra oitava, e nenhuma regra acima serviu: a mão se reposiciona.
  - A mão é a que tem a última tecla aceita dessa classe; se as duas têm, aquela cuja última tecla
    aceita está mais perto (empate pela regra D). A esquerda tem de continuar abaixo da direita;
    senão, é tecla errada comum (regras A e D).
  - Efeito: a resposta é `Ignorado`; o resultado registra uma `MudancaDeOitava` no grupo da nota; a
    nota anterior da mão passa a ter a tecla nova (`NotaAvaliada.reposicionada`), sai da força
    (regra E) e o passo dela sai da sincronia, junto com o passo em que o reposicionamento veio.
  - Com as mãos juntas: depois de um par concluído e até a primeira tecla certa do passo seguinte,
    uma tecla da classe do par refaz o par com as duas últimas teclas distintas dessa classe (a mais
    grave na ME, a mais aguda na MD), sem erro. Ex.: em `C6 C4 C3 E4 E3`, o par C6/C4 vira C4/C3,
    e a MD fica na oitava 4 e a ME na 3.
  - Por quê: o dó de teste (tocar o C1 e começar no C4) e a mão que subiu uma oitava e voltou não são
    erro de leitura (professor, ciclo 2). Antes, custavam um erro e o acerto da nota seguinte.
  - Registro: o reposicionamento entra em `mudancasDeOitava`, e não num contador à parte, como o
    senior preferia. Reposicionar é a mão mudar de oitava; o relatório já mostra as mudanças por mão
    e grupo, e separar exigiria decidir se o aluno "corrigiu" ou "mudou", o que o app não sabe. As
    notas que trocaram de tecla ficam marcadas em `reposicionada`.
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
- **D. Empate na distância:** fica com a mão cuja última tecla (certa ou errada) está mais perto da
  tecla errada, ou seja, onde a mão está; persistindo, a direita. Uma tecla nunca tira o acerto de mais
  de uma nota.
  - Por quê: antes, no empate, as duas notas perdiam: um erro contava duas vezes.
- **Acerto na primeira tentativa (por nota):** a nota foi tocada sem que nenhuma tecla errada tivesse
  tirado o acerto dela antes. Só isso conta para a aprovação.
  - Decisão consciente: uma tecla errada no último passo, de uma mão que já tocou, não tira o acerto
    de nenhuma nota (`E4 D#4 E3` no fim dá 1 erro e acerto 1.0), porque a nota que perderia é a
    próxima da mão, e ela não existe. O erro aparece em `notasErradas`. O professor reavalia com
    dados reais (alternativa: tirar o acerto da última nota da mão, já tocada).
- **Estado:** o que é de cada mão (oitava, última nota, última tecla aceita, última tecla tocada e se
  a próxima nota perde o acerto) fica num `EnumMap<Mao, EstadoDaMao>`.

### 5. Resultado (`ResultadoModoEspera`)
- Por nota esperada, `NotaAvaliada(esperada, acertouNaPrimeira, teclaTocada, forca, instanteNs,
  reposicionada)`, com a força e o instante do toque certo; tecla de 0 a 127 e força de 1 a 127
  (conferidas). Numa nota reposicionada, a tecla é a do reposicionamento, e a força e o instante, os
  do toque.
- Acerto na primeira tentativa geral (o que a aprovação usa), por mão e por grupo; total de notas
  erradas depois do começo; teclas antes de começar; repetições ignoradas; mudanças de oitava
  (também as dos reposicionamentos); as diferenças entre as mãos (sincronia, abaixo).
- **E. Força:** a força média por dedo e o coeficiente de variação por mão (desvio padrão
  populacional ÷ média) usam só as notas acertadas na primeira tentativa, com dedo e não
  reposicionadas. A nota final, sem dedo, fica de fora também da força da mão. Um dedo (ou uma mão)
  sem nenhuma dessas notas fica fora do mapa; o coeficiente exige pelo menos duas notas na mão.
  - Por quê: a nota corrigida sai com outra força (o aluno hesita ou reforça), a nota final é longa
    e de outro caráter, e a nota reposicionada foi tocada em outro lugar do teclado; as três
    distorcem a comparação entre os dedos.

### 6. Sincronia da fase 3 (só informa)
- Em cada passo com as duas mãos, o alinhador guarda |instante MD − instante ME|, só nos **passos
  limpos**: as duas notas acertadas na primeira tentativa e nenhuma tecla errada nem
  reposicionamento entre o fim do passo anterior e o fim deste.
  - Fica de fora também o passo cuja nota perdeu o acerto por uma tecla da mesma mão no passo
    anterior (por exemplo, a nota adiantada), e o passo de uma nota reposicionada.
  - Teclas antes de começar e repetições ignoradas não tiram o passo da conta.
  - Por quê: com uma correção no meio, a diferença mede o tempo de procurar a tecla, não a
    sincronia (professor, ciclo 2).
- `ResultadoModoEspera.sincronia(limites)` dá `ResumoDaSincronia(passosMedidos, medianaMs,
  fracaoJuntos, alerta)`, ou `null` sem nenhum passo medido (uma mão só).
- Os limites ficam no `progression.json`, na fase 3:
  `"limites_informativos": {"sincronia": {"juntos_ate_ms": 50, "alerta_se_mediana_acima_de_ms": 150, "minimo_de_passos": 16}}`.
  "Junto" é diferença de até 50 ms; o alerta é mediana acima de 150 ms, e só com pelo menos 16 passos
  medidos (metade dos 32 passos da fase 3): com menos, a mediana diz pouco e o resumo não dá alerta.
  `"limites_informativos": {}` é recusado.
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
  repetições, mudanças de oitava (com os reposicionamentos), notas adiantadas (na resposta da hora)
  e a sincronia da fase 3.
- A tela Tocando não pode mostrar de que mão é a primeira tecla de um par antes da segunda: a
  resposta a ela é só "certa".
- O agente professor procura exercícios em `exercises/*.json` (`.claude/agents/professor.md`); os
  arquivos estão em `core/src/main/resources/pianocoach/`.
- O `:app` não muda nesta história. A biblioteca de JSON entra no APK pelo `:core`; os
  `META-INF/versions/9/module-info.class` dela já existem também no `kotlin-stdlib` e nas corrotinas,
  que o app empacota hoje. O CI confirma o APK.

## Riscos
- **Esbarrão aceito (regra B e reposicionar):** uma tecla da classe certa, em outra oitava, conta como
  nota certa ou como reposicionamento, sem erro. O risco é deixar passar um esbarrão, nunca o
  contrário; ele é pequeno (a esquerda tem de continuar abaixo da direita) e fica registrado em
  `mudancasDeOitava` e em `reposicionada`: se o relatório mostrar muitas mudanças, vale rever a regra.
- **Refazer o par pode mover a outra mão:** a regra usa as duas últimas teclas distintas da classe
  do par, sem saber que mão tocou. Depois de `C4 C3`, um C2 refaz o par como C2/C3: a MD passa ao C3
  sem ter tocado, e as mudanças de oitava dela (−1 e, no passo seguinte, +1) são falsas. Não há erro
  nem trava, mas a nota da MD sai da força.
- **O invariante cobre o Hanon:** os 172 começos tortos usam o Hanon nº 1, em que as duas notas de
  cada passo são da mesma classe e o par decide. Num exercício com classes diferentes nas duas mãos
  (terças, sextas, músicas), quem decide é a regra B, o reposicionamento e a regra A, e as travas não
  foram procuradas. Antes de usar um exercício assim com as mãos juntas, estender o invariante a ele.
- **Sincronia com poucos passos limpos:** um aluno que erra muito tem poucos passos medidos; com
  menos de 16, o resumo não dá alerta, mesmo com as mãos desencontradas.
- **Mão de cada tecla:** o app não sabe que mão tocou a tecla; adivinha pela altura. Com as mãos
  cruzadas (a esquerda acima da direita), as teclas vão para a mão errada, e o par põe a mais grave
  na esquerda.
