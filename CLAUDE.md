# PianoCoach — regras do repositório

App Android **local-first** que escuta o piano digital via USB-MIDI e funciona como um professor:
o aluno lê a partitura no livro (começando pelo Hanon), toca, e o app avalia, dá feedback e controla a progressão em fases.

- Plano completo: `docs/PLANO.md` (fonte da verdade do produto)
- Backlog e iterações: `docs/BACKLOG.md`
- Decisões: `docs/decisoes/NNNN-titulo.md` (formato ADR curto)
- Idioma do app, dos commits e da documentação: **pt-BR**

## Regras inegociáveis
1. **Sem internet.** O `AndroidManifest.xml` nunca declara `android.permission.INTERNET`. Um teste garante isso.
2. **Núcleo puro.** Toda a lógica (modelo, gerador de exercícios, alinhamento, métricas, feedback, progressão) fica no módulo `:core`, em Kotlin/JVM puro, sem nenhuma dependência Android, e com testes unitários.
3. **Interface sóbria.** Nada de teclado animado, notas caindo, partitura na tela, confete ou sons de vitória. A interface é praticamente texto.
4. **Limiares e textos são dados.** Critérios de aprovação, tolerâncias e mensagens de feedback ficam em arquivos de configuração (`progression.json` e `feedback_pt.json`), nunca espalhados pelo código.
5. **Eventos brutos são guardados.** Cada execução salva os eventos MIDI originais, para recalcular métricas quando o algoritmo melhorar.
6. **Ambiente.** Se a sessão não tiver Android SDK, não tente instalá-lo. Rode `./gradlew :core:test` e deixe o APK para o CI (GitHub Actions).

## Fluxo de trabalho com agentes
Agentes em `.claude/agents/`: `codificador`, `senior`, `professor`, `usuario`.

Para cada história do `BACKLOG.md`:
1. **Orquestrador** (sessão principal): escolhe a próxima história da iteração atual, quebra em tarefas e escreve os critérios de aceite em uma nota curta.
2. **codificador**: implementa em uma branch `it<N>/<id-da-historia>`, com testes.
3. **senior**: revisa o diff. Se houver item **[BLOQUEANTE]**, volta ao passo 2.
4. **professor**: chamado **se** a mudança tocar em dados de exercício, fases, limiares, métricas ou textos de feedback.
5. **usuario**: chamado **se** a mudança tocar em telas ou fluxo. O Orquestrador entrega a ele **apenas** o conteúdo de `ux/telas.md` (e capturas de tela, se existirem) e uma tarefa em linguagem de usuário. **Nunca** passe o plano, o código ou explicações.
6. Consolidar os pareceres, voltar ao codificador se necessário. **Máximo de 3 ciclos** por história; se sobrar divergência, registre um ADR e pergunte ao Matheus.
7. Atualizar `docs/BACKLOG.md` e `CHANGELOG.md`, abrir PR. O Matheus testa o APK no piano real e aprova o merge.

## Definição de pronto
- [ ] `./gradlew :core:test` passa; CI verde e APK publicado
- [ ] senior sem bloqueantes
- [ ] professor aprovou (se aplicável)
- [ ] usuario sem pontos de confusão graves (se aplicável)
- [ ] `ux/telas.md` atualizado se alguma tela mudou
- [ ] BACKLOG e CHANGELOG atualizados

## `ux/telas.md`
Arquivo mantido pelo codificador que descreve **literalmente** cada estado de cada tela: textos exatos, botões, ordem e o que acontece ao tocar em cada elemento. É o que o agente `usuario` “vê”.
