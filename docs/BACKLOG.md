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
- [ ] T2.1 Formato de exercício + gerador do Hanon a partir do JSON; `hanon-01.json` com `conferido: false`.
- [ ] T2.2 Alinhamento em modo espera, com oitava tolerante.
  - Tratar notas e pedais sem par quando o cabo cai e volta (uma tecla “tocada” sem “solta”, um pedal “solto” sem “pressionado”).
- [ ] T2.3 `PerformanceSynth` e testes de alinhamento.
- [ ] US-02 Como aluno, quero ver o que tocar agora (mundo, fase, instrução) e começar com um toque.
  - Professor decide como mostrar teclas pretas: hoje o app sempre usa sustenido (`A# (lá#)`), e o aluno pode esperar si bemol.
- [ ] US-03 Como aluno, quero tocar no modo espera e saber discretamente quando errei uma nota.
  - Se o piano desconectar no meio de uma execução, o aluno precisa saber logo e a execução não pode ser avaliada como se ele tivesse parado de tocar: pausar ou descartar, e dizer desde quando (relato do agente usuario na Iteração 1).
- [ ] US-04 Como aluno, quero um relatório curto ao final, com acertos e força por dedo.
- [ ] US-05 Como aluno, quero avançar de fase após 3 execuções aprovadas.
- [x] T2.0 APKs de PR com `applicationIdSuffix` `.pr`, instalando ao lado do app real (fazer **antes** da T2.4: uma migração de banco de um PR ainda aberto não pode tocar nos dados reais).
  - Antecipada na Iteração 1: cada PR publica o pré-lançamento “PianoCoach (PR)” (ADR 0003).
- [ ] T2.4 Room: execuções com eventos brutos e progresso por mundo.
  - Antes, um ADR sobre o que é “evento bruto” (regra 5): hoje o `LeitorMidi` descarta pitch bend, aftertouch e SysEx. Decidir se guardamos os bytes MIDI originais com o instante, ou só os eventos já lidos.
**Entrega:** fases 1–3 do Hanon nº 1 jogáveis, com progresso salvo.

## Iteração 3 — Metrônomo e o chefão
- [ ] T3.1 Metrônomo de baixa latência no relógio do MIDI, com compasso de contagem.
- [ ] US-06 Como aluno, quero calibrar a latência em menos de 30 s.
- [ ] T3.2 Alinhamento em modo metrônomo; métricas de ritmo, legato, sincronia, dedo fraco e atrasado, pedal.
- [ ] T3.3 Motor de feedback com prioridade e `feedback_pt.json`.
- [ ] US-07 Fases 4–6 com escada de tempo.
- [ ] US-08 Recuo sem punição (sugestão de consolidar).
**Entrega:** o Hanon nº 1 completo, do reconhecimento ao chefão.

## Iteração 4 — Mais mundos
- [ ] Hanon 2–20 a partir dos PDFs, conferidos pelo professor e pelo Matheus.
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
