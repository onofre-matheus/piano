# Changelog

## [não lançado]
- Núcleo do Hanon nº 1, ainda sem tela: os dados do exercício (`hanon-01.json`, provisórios, ainda não conferidos com a partitura) e das fases 1 a 3 (`progression.json`), o gerador das notas, a avaliação no modo espera e a regra de aprovação (3 execuções seguidas com pelo menos 95% de acertos na primeira tentativa), com testes e um gerador de execuções sintéticas.
- Avaliação no modo espera: o app espera a nota certa e conta os acertos na primeira tentativa. Teclas erradas antes da primeira nota certa não contam; repetir a última nota certa de uma mão não é erro; a nota errada conta para a mão que está mais perto dela (se essa mão já tinha tocado, conta na próxima nota dela, e uma nota adiantada é marcada como tal); o exercício vale em qualquer oitava, também trocando de oitava no meio, desde que a mão esquerda fique abaixo da direita; tocar de novo a última nota de uma mão em outra oitava (como o “dó de teste” antes de começar) é a mão se reposicionando, sem erro; com as mãos juntas, a mesma nota nas duas mãos espera as duas teclas, e a mais grave fica com a esquerda, então a execução não trava com as mãos fora da oitava escrita.
- Informações que não contam para a aprovação: a força de cada dedo e a igualdade de força da mão (só com as notas acertadas na primeira tentativa) e, na fase 3, a sincronia das mãos, medida só nos passos sem tecla errada nem reposicionamento (mediana da diferença e quantos passos saíram juntos, até 50 ms; alerta acima de 150 ms, só com pelo menos 16 passos medidos; limites no `progression.json`).
- CI: o build e a Release do merge na `main` não são mais cancelados pelo fechamento do PR, e o APK de release é conferido para ter os dados do exercício e das fases.
- Decisão `docs/decisoes/0004-alinhamento-modo-espera.md`.
- Execuções salvas, ainda sem tela: cada execução poderá ser guardada no celular com as notas tocadas exatamente como o piano as mandou (para reavaliar quando a avaliação melhorar), a data, se foi aprovada, um resumo do resultado e as versões usadas. A fase atual de cada mundo sai das execuções salvas.
- Uma execução em que o app deixou de receber parte do que o piano mandou, ou em que o piano desconectou no meio, não conta: não aprova nem reprova, não zera o “2 de 3” e não entra nas reprovadas seguidas. As notas tocadas ficam guardadas mesmo assim.
- Fase concluída fica concluída: a execução que completa as aprovadas seguidas fica marcada, e mudar depois o número de execuções pedido não tira nem dá fases. O veredito de cada execução também não muda depois.
- Nada muda na tela Testar o piano, nem na conexão com o piano.
- Decisão `docs/decisoes/0005-execucoes-salvas.md`.
- As fases 1 a 3 do Hanon nº 1 já podem ser tocadas. O Início mostra o bloco "Hoje", com a fase em que você está, as mãos, as aprovadas seguidas (`Aprovadas seguidas: 0 de 3`) e o botão `Abrir a fase 1`; o texto "Os exercícios ainda não estão prontos" saiu.
- Preparação: o que tocar no livro (só as 8 primeiras notas, 4 vezes, voltando à primeira depois da 8ª), o que é preciso para passar de fase (31 das 32 notas certas de primeira, 3 vezes seguidas), que não há metrônomo e o app só avança com a nota certa, como tocar sem tensão e, antes do botão, `Quando estiver pronto, toque em Começar.` O `Começar` só funciona com o piano conectado.
- Tocando: a fase e as mãos, a repetição, a nota que o app está esperando (`Nota 3 de 8`) e uma linha de aviso na mesma letra grande, que fica até a próxima nota certa: a tecla errada que você tocou, a nota e o dedo depois do segundo erro na mesma nota, a nota pulada, a mão que não esperou a outra e as mãos cruzadas. Teclas antes de começar, repetir a última nota e mudar de oitava não geram aviso. Sem som, sem cor, sem teclado na tela; a tela não apaga enquanto você toca. `Parar` descarta a execução.
- Relatório: aprovada ou não (ou "não aprovada por uma nota"), quantas notas de primeira e, na não aprovada, quantas aprovam (`Para aprovar: 31 de 32.`), em que repetição errou, uma dica principal (e até duas outras), o progresso e, na aprovada, o volume de cada dedo como referência. Depois de três não aprovadas seguidas, a dica principal é a sugestão de consolidar. Os botões: `De novo` (direto ao Tocando) e `Voltar ao Início`; quando a execução conclui a fase, `Ir para a fase 2` e `De novo`.
- Três aprovadas seguidas concluem a fase e a seguinte aparece no Início; com as três concluídas, o bloco passa a se chamar "Revisão" e oferece `Revisar a fase 1`, `2` e `3`. Errar numa revisão não tira a fase concluída nem sugere consolidar.
- Se o piano desconectar, ou parte do que você tocou não chegar ao app, a execução para na hora, não conta, e o app oferece `Começar de novo` quando o piano estiver conectado; o que foi tocado fica guardado. Se o piano desconectar antes da primeira nota certa, a execução nem tinha começado, e o aviso só diz isso. Uma execução que passa de 10 minutos é encerrada.
- Girar o celular ou sair do app no meio de uma execução não a perde nem conta notas em dobro, mesmo tocando enquanto isso. Uma execução tocada até o fim é salva mesmo que você saia da tela logo depois; se ela foi salva mas o relatório não abriu, o app avisa que ela foi salva.
- Os textos dos avisos e do relatório ficam no `feedback_pt.json`; o `progression.json` ganhou depois de quantas não aprovadas sugerir consolidar, a duração máxima da execução, depois de quantos erros mostrar a nota e de quanto em quanto arredondar o volume dos dedos (5%).
- Decisão `docs/decisoes/0006-telas-das-fases.md`.

## build-18 — Texto da página de download (11/12/2026)
- Notas da Release: o pedido de permissão do Android aparece só na primeira instalação.

## build-15 — Iteração 1, Ouvir o piano (11/12/2026)
- Se o Android não deixar abrir o piano, o app mostra `Não foi possível abrir o piano: <nome>. Desconecte e conecte o cabo USB de novo.` e tenta de novo sozinho depois de 1 segundo e a cada vez que o cabo é conectado.
- O app só reconhece sozinho aparelhos ligados pelo cabo USB; aparelhos virtuais de outros apps e Bluetooth ficam para a escolha manual, no futuro.
- Avisos de problema (desconectado, falha ao abrir, sem suporte a MIDI) aparecem em vermelho; "Nenhum piano conectado" fica na cor normal e explica que o app percebe o piano sozinho e onde ver as dicas se nada mudar em alguns segundos. Enquanto o piano não chega, o Início mostra a ajuda "Se o piano não aparecer:" (porta USB to Host, cabo de dados, adaptador OTG), e Testar o piano, uma dica curta no começo da lista, que não esconde os eventos.
- Testar o piano: só a lista rola; o topo fica fixo e, com o celular deitado (na estante do piano), compacto, só com o título e o status, e a instrução passa para a lista; a instrução explica que C4 é o dó central; os três pedais aparecem pelo nome (o da direita, o do meio, o da esquerda), pressionados com qualquer pisada; a lista marca `— Piano desconectado —` e `— Piano conectado de novo —`, continua ao girar o celular, e a tela do celular não apaga enquanto Testar o piano está aberta.
- Cada PR ganha um pré-lançamento `pr-<número>` com o APK **PianoCoach (PR)**, que instala ao lado do app normal e some quando o PR fecha; `releases/latest` continua sendo a versão normal (decisão `docs/decisoes/0003-apk-de-pr-como-pre-lancamento.md`). A versão de teste passa a se chamar **PianoCoach (teste)** e também fica ao lado do app normal.
- O app reconhece o piano pelo cabo USB: a tela Início mostra `Piano conectado: <nome>`, avisa quando o piano é desconectado (para conferir o cabo) e reconecta sozinho quando ele volta, sem reiniciar o app.
- Tela Testar o piano, aberta pelo Início: mostra os últimos 50 eventos que chegam do piano (nota tocada com a força, nota solta, pedal de sustentação e outros controles), o mais recente em cima. Existe também no app baixado das Releases.
- Na tela Início, a frase "Em breve, ele vai ouvir o seu piano pelo cabo USB." deu lugar a um texto sobre o que o app já faz.
- Versão de teste (APK debug, não publicado): teclado virtual de uma oitava e pedal na tela Testar o piano, para testar sem o piano. O CI gera esse APK só para conferir que compila e que o teclado virtual não vai para o APK das Releases.
- Núcleo: leitura dos bytes MIDI (running status, SysEx, mensagens de tempo real como o *active sensing*), nomes das notas (`C4 (dó)`), escolha do aparelho e máquina de estados da conexão, com testes.
- O app declara que precisa de MIDI (`android.software.midi`); nenhuma permissão nova.
- Decisão `docs/decisoes/0002-ouvir-o-piano.md`.

## build-6 — Iteração 0, Fundação (09/12/2026)
- Plano do produto, backlog e agentes.
- Projeto Gradle (wrapper 9.9.3) com os módulos `:core` (Kotlin/JVM puro) e `:app` (Android, Compose).
- Tela “olá”: confirma que o app está instalado e funcionando, mostra a versão instalada (`build-<n>`) e o endereço para buscar atualizações.
- O build falha se o manifest mesclado de qualquer variante declarar `android.permission.INTERNET`; nenhum APK sai sem essa verificação.
- Backup automático do Android desligado (local-first); o backup será a exportação em JSON.
- CI no GitHub Actions: testes, APK de release, artifact nos PRs e Release `PianoCoach build-<n>` a cada push na `main`, com instruções de instalação em pt-BR; `versionCode` = número do build.
- APK de release assinado com uma chave fixa (secrets do repositório), para que cada build atualize o anterior sem desinstalar; o build confere a impressão do certificado.
- Documentação: `README.md` (com a instalação no Brasil e a verificação de desenvolvedor), `ux/telas.md` e a decisão `docs/decisoes/0001-arquitetura.md`.
