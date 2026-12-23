# Backlog

Legenda: US = história de usuário · T = história técnica · [ ] pendente · [x] feita

## Iteração 0 — Fundação
- [x] T0.1 Projeto Gradle com módulos `:core` (Kotlin/JVM) e `:app` (Android, Compose); gradle wrapper.
- [x] T0.2 Teste que falha se o manifest declarar `android.permission.INTERNET`.
- [x] T0.3 Workflow do GitHub Actions: testes, APK, Release `build-<n>`, `versionCode` = número do build.
- [x] T0.4 Assinatura fixa (keystore) para permitir atualizar o app.
- [x] T0.5 `ux/telas.md`, `CHANGELOG.md` e `docs/decisoes/0001-arquitetura.md`.
**Entrega:** APK “olá” instalável a partir da Release; um segundo build atualiza o primeiro sem desinstalar.

## Iteração 1 — Ouvir o piano
- [x] US-01 Como aluno, quero plugar o piano e o app reconhecer sozinho.
  - Aceite: mostra o nome do aparelho em até 2 s; avisa quando desconectar; reconecta sem reiniciar o app.
- [x] T1.1 `NoteSource` + `UsbMidiSource` (note on/off, velocity, CC64, timestamp em ns).
- [x] T1.2 Tela Debug: monitor de eventos e teclado virtual (`FakeNoteSource`).
  - Feita como a tela **Testar o piano**, também na release; o teclado virtual fica só na versão de teste (ADR 0002).
**Entrega:** o Matheus pluga o piano e vê as notas tocadas aparecendo no monitor.

## Iteração 2 — Mundo 1, fases 1 a 3 (modo espera)
- [x] T2.1 Formato de exercício + gerador do Hanon a partir do JSON; `hanon-01.json` com `conferido: false` (PR #4, ADR 0004).
  - Falta conferir os dados com a foto do livro do Matheus. O que olhar: a clave e a 1ª nota de cada mão (com 8va, se houver), quantos compassos tem a subida e quantos tem a descida, a 1ª nota depois da virada, o último compasso (nota, figura e dedo), o dedilhado impresso e o cabeçalho. Só então `conferido: true`.
- [x] T2.2 Alinhamento em modo espera, com oitava tolerante (PR #4, ADR 0004).
  - Notas e pedais sem par, quando o cabo cai e volta, não atrapalham: o modo espera só conta notas ligadas.
- [x] T2.3 `PerformanceSynth` e testes de alinhamento (PR #4; perturbações de tempo ficam para a T3.2).
- [x] US-02 Como aluno, quero ver o que tocar agora (mundo, fase, instrução) e começar com um toque (PR #6, ADR 0006).
  - Teclas pretas (decisão do professor): nomear em relação à nota esperada. Meio tom acima é o sustenido dela; meio tom abaixo, o bemol (esperado mi, tocou ré♯ → “mi♭”). Nos demais casos: dó♯, mi♭, fá♯, sol♯, si♭.
  - Instrução contra tensão na Preparação: “Devagar, sem pressa. Dedos perto das teclas, punho e ombros soltos. Depois de tocar, deixe a tecla subir; não precisa apertar o fundo.” Nenhum texto repete o conselho do Hanon de levantar bem os dedos.
- [x] US-03 Como aluno, quero tocar no modo espera e saber discretamente quando errei uma nota (PR #6).
  - Se o piano desconectar no meio de uma execução, o aluno precisa saber logo e a execução não pode ser avaliada como se ele tivesse parado de tocar: pausar ou descartar, e dizer desde quando (relato do agente usuario na Iteração 1).
  - Aviso neutro de nota errada, sem dizer de cara qual é a esperada (o aluno lê do livro). Depois de 2 teclas erradas na mesma nota: “É o mi, dedo 2.”
  - Textos próprios para tecla adiantada: se a mão ainda devia a nota, “pulou o mi”; se já tinha tocado, “a mão direita não esperou a esquerda” (a lição central da fase 3).
  - Teclas antes de começar, repetições e mudanças de oitava não geram aviso. Na tela: “Comece quando quiser, pelo dó.”
- [x] US-04 Como aluno, quero um relatório curto ao final, com acertos e volume por dedo (PR #6).
  - “31 de 32 notas de primeira” em vez de porcentagem. Nas fases 1–3, dizer “na 3ª repetição”, nunca “grupo 3”; nas fases 4–6, “compasso”.
  - Força por dedo como referência neutra, em % da média da mão, sem achado e sem pedir força: “Não tente compensar apertando; o som igual vem da mão solta e do peso do braço.”
  - Pedal só como informação: “Você usou o pedal. O Hanon é tocado sem pedal: deixe o pé fora dele.”
  - Repetições como comentário, nunca como erro: “siga em frente mesmo que a nota saia fraca”. Teclas antes de começar e mudanças de oitava ficam só no diagnóstico.
  - Fase 3: se a sincronia der alerta (mediana > 150 ms), a dica é “As mãos estão chegando uma depois da outra. Toque as duas juntas, mesmo que fique mais devagar.”
- [x] US-05 Como aluno, quero avançar de fase após 3 execuções aprovadas (núcleo no PR #4, persistência no PR #5, telas no PR #6).
  - Consolidar no modo espera depois de 3 reprovadas seguidas, sugerindo sem impor (textos atuais em `feedback_pt.json`, chaves `relatorio.consolidar_uma_mao` e `relatorio.consolidar_maos_juntas`).
- [x] T2.0 APKs de PR com `applicationIdSuffix` `.pr`, instalando ao lado do app real (fazer **antes** da T2.4: uma migração de banco de um PR ainda aberto não pode tocar nos dados reais).
  - Antecipada na Iteração 1: cada PR publica o pré-lançamento “PianoCoach (PR)” (ADR 0003).
- [x] T2.4 Room: execuções com eventos brutos e progresso por mundo (PR #5, ADR 0005).
  - Evento bruto = os bytes MIDI originais de cada bloco, com o instante, em formato próprio comprimido. A execução guarda o veredito, a marca de fase concluída e o resumo; a fase atual sai das execuções salvas.
  - Execução com blocos perdidos ou com o piano desconectado “não conta” (nem aprova, nem reprova); os eventos ficam guardados.
  - Teto de 1,5 MiB descomprimido por gravação (cerca de 11 minutos no pior caso medido): a parte C limita a execução a 10 minutos.
  - O app salva só por `salvarDoModoEspera`; montar ou salvar à mão exige opt-in.
**Entrega:** fases 1–3 do Hanon nº 1 jogáveis, com progresso salvo.
- Depois do teste do Matheus no piano (PR #6):
  - [ ] Som de aviso de nota errada, ou outro sinal além do texto: decidir com o Matheus depois do teste. O agente usuario, olhando o livro, não via o aviso; o PR #6 explica a regra na Preparação e mostra “Nota 3 de 8” no Tocando.
  - [ ] Relatório: dizer em qual nota o aluno mais errou (“mais vezes no mi, dedo 2”); exige guardar os erros por posição no resumo.
  - [ ] Parar, ou o gesto de voltar, descarta a execução sem confirmar; com o celular na estante, pode acontecer sem querer.
  - [ ] Nome “Espelho” da fase 2 sugere tocar espelhado (relato do agente usuario); o professor decide.
  - [ ] Pedal abaixado antes de Começar e mantido parado não é percebido (ADR 0006).
  - [ ] Testes de tela: trocar `createComposeRule` (obsoleto) e girar de verdade com `ActivityScenario.recreate()`.
  - [ ] Revisão depois das fases concluídas: dizer qual fase revisar e o que é uma revisão “curta” (relato do agente usuario); o professor decide o texto.
  - [ ] Calibrar com execuções reais do Matheus os valores da ressincronia (`ressincronizar_apos_passos: 3`, `ressincronizar_ate_passos_perdidos: 2`).
  - [ ] Dois erros próximos e erro na última nota: o app volta a ficar para trás do aluno que segue lendo (ADR 0007, em aberto; o Matheus decide depois do teste).
  - [ ] Observar no teste se “Confira no livro.” e “É o mi, dedo 2.” fazem o aluno voltar em vez de seguir; só mudar o texto se ele travar (professor).
  - [ ] Volume por dedo: tirar a nota do primeiro passo de uma ressincronia, como já sai da sincronia (regra E do ADR 0004; professor).
  - [ ] Se o Matheus ler “o app espera” como “espera a nota certa”: `preparacao.sem_metronomo` → “Sem metrônomo: o app espera você, no seu tempo.” e, no consolidar de uma mão, “…e toque bem devagar, no seu tempo.” (professor).
  - [ ] Alinhador (senior): não abrir candidata repetida com o mesmo começo; só aceitar a vencedora se ela estiver à frente da espera estrita; tirar `Candidata.indice`, sem uso; decidir se adiantar a última nota pode encerrar a execução na hora.
  - [ ] Tocando (agente usuario): “pelo dó” não diz qual dó (fase 2, mão esquerda); “Nota 3 de 8” não deixa claro se é a próxima nota; não diz se Parar conta como não aprovada; “depois, as duas juntas” não diz em que nota seguir.
  - [ ] Início: o bloco “Hoje” chega depois e empurra o botão Testar o piano para baixo (risco de toque sem querer).

## Iteração 3 — Metrônomo e o chefão
- [x] T3.1 Metrônomo de baixa latência no relógio do MIDI, com compasso de contagem (PR #7, ADR 0008).
- [x] US-06 Como aluno, quero calibrar a latência em menos de 30 s (PR #7, ADR 0008).
  - 4 cliques de contagem e 12 para tocar junto, a 60 BPM, em cerca de 16 s. Uma calibração por saída do som (alto-falante, fone com fio, Bluetooth, USB). Números no bloco `calibracao` do `progression.json`.
  - Na parte B, a calibração aplicada deve ser escolhida pela `routedDevice` da sessão do metrônomo, a mesma fonte com que foi salva. A estimativa do `AudioManager` abaixo do Android 13 fica só para a linha do Início (senior; ADR 0008, Riscos).
  - Na parte B, decidir se uma calibração Bluetooth só vale na conexão em que foi medida (professor).
- [ ] T3.2 Alinhamento em modo metrônomo; métricas de ritmo, legato, sincronia, dedo fraco e atrasado, pedal.
  - Dedo fraco só entre os dedos 2, 3 e 4. Os dedos 1 e 5 contra os demais contam como “acento nos tempos”, porque no Hanon nº 1 eles caem sempre nos tempos.
  - A nota final fica fora da igualdade de força.
- [ ] T3.3 Motor de feedback com prioridade e `feedback_pt.json`.
- [ ] US-07 Fases 4–6 com escada de tempo.
  - Fase 4: terminar a subida no dó (C6 na MD e C5 na ME, com MD 1 e ME 5, em mínima). Usar um campo `fim_da_subida`, conferido com a foto. Dizer isso na Preparação, porque a nota não está no livro.
  - `final` com `dedo_md: 1` e `dedo_me: 5`. A fase 4 também informa a sincronia.
  - Sugerir uma pausa depois de 15 a 20 minutos seguidos de Hanon. Se os erros se concentrarem nas trocas de posição, criar uma fase “subida em modo espera” antes da fase 4.
- [ ] US-08 Recuo sem punição (sugestão de consolidar).
  - Pausa depois de 6 reprovadas seguidas na mesma fase (valor no `progression.json`, `"pausa_apos_reprovadas_seguidas": 6`), como dica principal, sugerida sem bloquear: “Por hoje, chega desta fase. Solte as mãos e descanse; amanhã ela costuma sair mais fácil. Se quiser continuar ao piano, toque outra coisa, de ouvido.” O “De novo” pula a Preparação e o lembrete contra tensão (professor, PR #6).
**Entrega:** o Hanon nº 1 completo, do reconhecimento ao chefão.
- Da revisão do PR #7 (calibração), para depois do teste do Matheus no piano:
  - [ ] Acento do clique a 65%: se o 1º clique de cada par não se distinguir no piano real, subir até 70% (professor).
  - [ ] Aviso de volume abaixo de 50%: confirmar no teste se o limite serve. Pensar num clique de teste antes de começar (agente usuario).
  - [ ] Textos a observar (agente usuario); o professor decide se mudam:
    - “Toque no pulso” pode ser lido como o punho;
    - não fica claro como contar “um e dois e” nos 4 cliques de contagem (uma vez ou duas);
    - “Não é uma nota”, num app de piano, lê-se como nota musical;
    - “42 ms depois do clique” soa como erro do aluno;
    - mistura de “ms” e “milésimos de segundo”;
    - “uma tecla do meio do teclado” não diz se pode trocar de tecla.
  - [ ] Bluetooth (agente usuario e professor):
    - as mensagens parecem se contradizer (“prefira”, “use”, “calibre de novo sempre que conectar”);
    - com Bluetooth ligado, “o atraso ainda não foi calibrado” faz parecer que a calibração do alto-falante sumiu;
    - uma calibração antiga no Bluetooth aparece como válida;
    - mostrar o parágrafo `bluetooth` das instruções só com saída Bluetooth ou desconhecida.
  - [ ] Depois de “A saída do som mudou”, dizer para onde o som está indo agora (agente usuario).
  - [ ] Piano USB que também toca o som: a desconexão pode aparecer como “saída mudou” (senior; ADR 0008, Riscos). Se acontecer no teste, ignorar as trocas que partem de USB durante os cliques.
  - [ ] Quando houver regras de calibração v3 na `main`: texto próprio (`atraso_regras_mudaram`) ou recalcular as calibrações antigas pelas medições guardadas, em vez de descartá-las (professor).
  - [ ] Teste do `SomDoCelularAndroid` abaixo do Android 13 (`@Config(sdk = [32])`) (senior).

## Iteração 4 — Mais mundos
- [ ] Hanon 2–20 a partir dos PDFs, conferidos pelo professor e pelo Matheus.
  - Antes de exercícios com classes diferentes nas duas mãos (terças, sextas, movimento contrário, músicas), corrigir as travas do alinhador que o senior achou na Iteração 2: comparar a ordem das mãos só com teclas tocadas de fato, não com a oitava prevista. Casos mínimos no ADR 0004. Estender o `AlinhadorNaoTravaTest` a essas formas.
- [ ] Transferência entre mundos; nivelamento; tela Mundo com histórico.
- [ ] Exportar e importar dados.

## Iteração 5 — Músicas
- [ ] Importar MusicXML; seguir a partitura (saber em que compasso o aluno está, mesmo com erros); domínio por compasso; repetir só os trechos fracos.

## Pendências sem iteração definida
- [ ] Ícone próprio e sóbrio (hoje o app usa o ícone padrão do Android).
- [ ] Fixar as actions do CI pelo SHA do commit e mantê-las atualizadas com Dependabot (ver ADR 0001).
- [ ] Evitar que o `google()` seja consultado para grupos do Maven Central (gson, errorprone, guava, protobuf, j2objc) com `excludeGroup`; validar no CI com `--refresh-dependencies`.
- [ ] Tempo-limite para a abertura do piano: se o Android nunca responder ao `openDevice`, hoje o app fica esperando até o cabo ser replugado (sugestão do senior na Iteração 1).
- [ ] Trocar direto de um piano para outro (sem passar por “nenhum”) não gera marco na lista de Testar o piano.
- [ ] Texto de atualização no Início (“Versão instalada: build-<n>”, endereço do GitHub) soa técnico para o aluno (relato do agente usuario).
- [ ] Ajuda do cabo: dizer qual cabo serve (ponta quadrada USB-B no piano, ponta do celular do outro lado, ou um adaptador OTG) e explicar o que é OTG; o agente usuario travou aí na Iteração 1.
- [ ] Dica curta de Testar o piano fala da porta mesmo quando o cabo só soltou; e seguir “Mais dicas no Início” faz perder a lista do teste.
- [ ] `StatusDoPiano`: anotar `textoSemPiano` com `@StringRes`; e um teste da `MaquinaDeConexao` pelo caminho real que gera abertura dupla (sugestões do senior na Iteração 1).
- [ ] Nome do piano mais curto no status: o Android informa nomes como “Yamaha Corporation Digital Piano#127 MIDI 1.0”; mostrar algo como “Yamaha Digital Piano” (teste do Matheus na Iteração 1).
- [ ] Alinhador: fuzz com semente fixa no teste de invariante (cerca de 500 sementes, várias perturbações juntas); `eRepeticao` não deve mudar estado escondido; conferir `minimo_de_passos` contra o número de passos da fase (sugestões do senior no PR #4).
- [ ] Para o professor reavaliar com execuções reais: as mudanças de oitava falsas ao refazer o par (`C4 C3 C2`); se reposicionar a qualquer momento deixa os esbarrões de graça; o erro no último passo que não custa acerto.
- [ ] Conferir uma vez, numa branch descartável, que o passo do esquema no CI falha quando a entidade do Room muda sem subir a versão do banco (sugestão do senior no PR #5).
- [ ] `.claude/agents/professor.md` manda ler `exercises/*.json`, mas os dados ficam em `core/src/main/resources/pianocoach/` (precisa da autorização do Matheus para mudar o arquivo do agente).
