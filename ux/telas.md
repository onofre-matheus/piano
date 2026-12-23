# Telas (descrição literal para o agente usuário)

Cada seção mostra o que aparece no celular, de cima para baixo, com os textos exatos.
Texto entre `<` e `>` muda conforme a situação; o exemplo ao lado mostra um valor real.

## Antes do app: página de download (Release no GitHub)
Aberta no navegador do celular. A versão mais recente fica sempre em
`https://github.com/onofre-matheus/piano/releases/latest`.

- Título: `PianoCoach build-<n>` (ex.: `PianoCoach build-7`)
- Textos, nesta ordem:
  1. `Para instalar ou atualizar: baixe o arquivo PianoCoach-build-<n>.apk logo abaixo, em "Assets", e abra. Os itens "Source code" não são necessários.` (o nome do arquivo aparece em fonte de código)
  2. `Atualizar é instalar por cima: não precisa desinstalar.`
  3. `Na primeira instalação, o Android pode pedir para permitir instalações a partir do navegador e avisar que o app não vem da Play Store. Isso é esperado: permita e toque em Instalar.`
  4. `A versão mais recente está sempre em https://github.com/onofre-matheus/piano/releases/latest` (o endereço é um link)
  5. `O que mudou: lista de mudanças` (`lista de mudanças` é um link para a página com as mudanças de cada versão)
  6. `Detalhes técnicos: commit <código longo de letras e números>`
- Seção `Assets` (o GitHub mostra em inglês), com três itens:
  - `PianoCoach-build-<n>.apk` (ex.: `PianoCoach-build-7.apk`)
  - `Source code (zip)`
  - `Source code (tar.gz)`

Tocar no `.apk`: o celular baixa o arquivo. Abrir o arquivo baixado: o Android mostra as telas do
próprio sistema para instalar (permitir a fonte, aviso de que o app não vem da Play Store,
Instalar). Essas telas não são do app.

## Antes do app: página de teste de um pull request (pré-lançamento)
Só existe enquanto um pull request (PR) está aberto; serve para testar a mudança no celular antes
do merge. Ela aparece na lista de Releases do GitHub com a etiqueta `Pre-release` e **não** é a
página de `releases/latest`, que continua sendo a da versão normal.

- Título: `PianoCoach PR #<número do PR> (build-<n>)` (ex.: `PianoCoach PR #3 (build-12)`)
- Textos, nesta ordem:
  1. `Versão de teste do PR #<número>, para conferir as mudanças no celular antes de elas entrarem no app. Não é a versão para o dia a dia: essa fica em https://github.com/onofre-matheus/piano/releases/latest` (o começo, até o número, em negrito; o endereço é um link)
  2. Uma lista com quatro itens:
     - `Instala ao lado do app normal, com o nome PianoCoach (PR). O PianoCoach normal continua instalado e não muda.` (`PianoCoach (PR)` em negrito)
     - `Para instalar: baixe o arquivo PianoCoach-PR-<número>-build-<n>.apk logo abaixo, em "Assets", e abra. Para atualizar, instale por cima.` (o nome do arquivo em fonte de código)
     - `O que testar: veja a descrição do PR #<número>.` (`PR #<número>` é um link para o PR)
     - `Esta página é trocada a cada atualização do PR e apagada quando o PR é fechado. Depois do merge, a mudança chega no app normal pela página de sempre; o PianoCoach (PR) pode ser desinstalado.`
  3. `Detalhes técnicos: build-<n>; código do PR no commit <código longo>, testado junto com a main (commit <outro código longo>).`
- Seção `Assets`: `PianoCoach-PR-<número>-build-<n>.apk`, `Source code (zip)` e `Source code (tar.gz)`.

Instalar o `.apk` desta página cria um segundo app no celular, `PianoCoach (PR)`, com os seus
próprios dados. As telas dele são as mesmas descritas abaixo, com `PianoCoach (PR)` no lugar de
`PianoCoach` no título do Início.

## Ícone do app
- Nome embaixo do ícone: `PianoCoach`
- Ícone: o desenho padrão do Android para apps (o app ainda não tem ícone próprio).
- Tocar no ícone: abre a tela Início.
- Outras versões, cada uma com o seu ícone (o mesmo desenho), ao lado do app normal:
  - `PianoCoach (PR)`: a versão de teste de um pull request (página acima).
  - `PianoCoach (teste)`: a versão de desenvolvimento, com o teclado virtual (não é publicada).

  Nelas, o título do Início também muda para `PianoCoach (PR)` ou `PianoCoach (teste)`.

## Tela Início
Fundo liso, claro ou escuro conforme o tema do celular. Só texto e botões, alinhados à esquerda,
a partir do topo. Não há menus, imagens, animações nem sons. Se o texto não couber (letra grande),
a tela rola.

1. Título grande: `PianoCoach` (nas outras versões, `PianoCoach (PR)` ou `PianoCoach (teste)`)
2. Status do piano, em letra um pouco maior que a dos textos seguintes. Quando é um problema
   (piano desconectado, falha ao abrir, celular sem suporte a MIDI), o texto fica na cor de aviso
   do tema (vermelho). Nos outros casos, inclusive `Nenhum piano conectado…`, fica na cor normal do
   texto, **não** em vermelho. Um destes textos, conforme a situação:
   - Ao abrir o app sem piano plugado (cor normal): `Nenhum piano conectado. Ligue o piano e conecte o cabo USB ao celular. O app percebe o piano sozinho; se nada mudar em alguns segundos, veja as dicas abaixo.`
     As "dicas abaixo" são a ajuda `Se o piano não aparecer:`, logo abaixo deste texto.
   - Piano plugado e reconhecido: `Piano conectado: <nome do aparelho>` (ex.: `Piano conectado: Roland Digital Piano`).
     O nome é o que o próprio piano informa; se ele não informar nada, aparece
     `Piano conectado: aparelho sem nome` (o mesmo vale para os outros avisos com nome).
     Só pianos e aparelhos ligados pelo cabo USB são reconhecidos.
   - Piano desconectado depois de ter sido reconhecido (cabo solto, piano desligado):
     `Piano desconectado: <nome do aparelho>. Confira se ele está ligado e se o cabo USB está bem encaixado.`
     (ex.: `Piano desconectado: Roland Digital Piano. Confira se ele está ligado e se o cabo USB está bem encaixado.`)
     Esse aviso fica na tela até o piano voltar.
   - O celular reconheceu o piano, mas o app não conseguiu abri-lo (raro; o app tenta de novo sozinho
     uma vez, 1 segundo depois, antes de mostrar isto de vez):
     `Não foi possível abrir o piano: <nome do aparelho>. Desconecte e conecte o cabo USB de novo.`
     Desconectar o cabo troca o aviso por `Piano desconectado: …`; conectar de novo faz o app tentar outra vez.
   - Celular sem suporte a MIDI (raro): `Este celular não tem suporte a MIDI, então o app não consegue ouvir o piano por ele.`

   **Só quando o status é** `Nenhum piano conectado…`, `Piano desconectado…` ou `Não foi possível
   abrir o piano…`, logo abaixo dele aparece a ajuda (some quando o piano conecta):
   - Título pequeno: `Se o piano não aparecer:`
   - Três itens, cada um começando com um ponto (`•`):
     - `Use a porta USB do piano marcada “USB to Host”, em geral a quadrada.`
     - `Use um cabo que transmita dados: os que só carregam o celular não funcionam.`
     - `O celular pode precisar de um adaptador OTG. Em alguns celulares, também é preciso ligar a opção OTG nas configurações.`
3. Título médio: `Hoje` (ou `Revisão`, depois de concluir as fases 1, 2 e 3; ver abaixo)
4. O bloco "Hoje", logo abaixo do título, com o exercício do dia. Ao abrir o app, ele leva uma
   fração de segundo para aparecer; antes disso, nem o título `Hoje` aparece (logo abaixo do
   status vem o botão `Testar o piano`), e o título e o bloco aparecem juntos (a linha do atraso,
   no item 7, aparece no mesmo momento ou uma fração de segundo antes).
   - Normalmente, nesta ordem:
     - `Mundo 1 · Hanon nº 1`
     - Em letra um pouco maior: a fase em que o aluno está, `Fase <n> · <nome>`. São três fases:
       `Fase 1 · Reconhecimento`, `Fase 2 · Espelho` e `Fase 3 · Encaixe`. O app começa na fase 1;
       ao concluir uma fase, a seguinte passa a aparecer aqui.
     - As mãos da fase: `Mão direita` (fase 1), `Mão esquerda` (fase 2) ou `Mãos juntas` (fase 3).
     - `Aprovadas seguidas: <x> de 3` (ex.: `Aprovadas seguidas: 0 de 3`): quantas execuções
       aprovadas seguidas o aluno tem nesta fase. Três seguidas concluem a fase.
       (Raro: se uma versão nova do app passar a pedir menos aprovadas seguidas e o aluno já tiver
       esse número sem ter concluído a fase, aparece, por exemplo, `Você tem 2 aprovadas seguidas
       e a fase agora pede 2: a próxima aprovada conclui a fase.`)
     - Botão: `Abrir a fase <n>` (ex.: `Abrir a fase 1`)
   - Depois de concluir as fases 1, 2 e 3, o título médio passa a ser `Revisão` e, no lugar da
     fase, das mãos, das aprovadas e do botão `Abrir a fase <n>`:
     - `Mundo 1 · Hanon nº 1`
     - `Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta.`
     - Três botões com contorno, um embaixo do outro: `Revisar a fase 1`, `Revisar a fase 2` e
       `Revisar a fase 3`.
   - Se os exercícios não abrirem (raro, um defeito do app): só o texto
     `Não foi possível abrir os exercícios. Feche o app e abra de novo.`, sem o título `Hoje`.
5. Botão com contorno (menos destacado que o `Abrir a fase <n>`): `Testar o piano`
6. Logo abaixo, outro botão com contorno, igual: `Calibrar o atraso`
7. Texto, do mesmo tamanho e cor dos textos do bloco "Hoje", com o atraso do som que vale para a
   saída do som de agora (o alto-falante do celular, um fone ou caixa com fio, um fone ou caixa
   Bluetooth…). Cada saída do som tem a sua calibração: vale a última que mediu naquela saída.
   Nenhum número aparece com sinal: o sentido vem em palavras, `depois do clique` ou `antes do
   clique` (um atraso que, arredondado, dá 0 ms aparece como `0 ms depois do clique`).
   - Antes de qualquer calibração: `Atraso do som ainda não calibrado. Ele só vai ser usado a partir da fase 4, a primeira com metrônomo; dá para calibrar quando quiser, em cerca de 16 segundos.`
   - Com uma calibração feita na saída do som de agora: `Atraso calibrado: <ms> ms depois do clique (<saída do som>).`
     (ex.: `Atraso calibrado: 42 ms depois do clique (alto-falante do celular).`) ou, quando o aluno
     tocou um pouco antes dos cliques: `Atraso calibrado: <ms> ms antes do clique (<saída do som>).`
     (ex.: `Atraso calibrado: 12 ms antes do clique (alto-falante do celular).`).
     A saída do som é uma destas: `alto-falante do celular`, `fone ou caixa com fio`,
     `fone ou caixa Bluetooth`, `fone, caixa ou piano pelo USB` ou `outra saída de som`.
   - O som sai agora por um fone ou caixa Bluetooth, sem calibração nele (haja ou não calibração em
     outra saída): `Com fone ou caixa Bluetooth, o atraso ainda não foi calibrado. Para as fases com metrônomo, a partir da fase 4, prefira o alto-falante do celular ou um fone com fio.`
   - Com calibração feita só em outra saída do som (e a de agora não é Bluetooth): `Atraso ainda não calibrado para a saída do som de agora (<saída do som>). Ele só vai ser usado a partir da fase 4, a primeira com metrônomo.`
     (ex.: `Atraso ainda não calibrado para a saída do som de agora (fone ou caixa com fio). Ele só vai ser usado a partir da fase 4, a primeira com metrônomo.`)
   - Raro: se o celular não disser por onde o som sai agora, vale a última calibração de todas; se
     ele também não tinha informado a saída dela: `Atraso calibrado: <ms> ms depois do clique.` ou
     `Atraso calibrado: <ms> ms antes do clique.` (sem os parênteses).
   - Raro: uma calibração feita numa versão de teste antiga do app, com outras regras, não vale: a
     saída dela aparece como não calibrada.
   - Raro: se o app não conseguir ler as calibrações, esta linha não aparece.
8. Texto, do mesmo tamanho e cor: `Versão instalada: build-<n>` (ex.: `Versão instalada: build-7`). O número é o mesmo do título da página de download.
9. Texto, do mesmo tamanho e cor: `Para atualizar, abra no navegador:`
10. Logo abaixo, colado ao texto anterior, o endereço: `github.com/onofre-matheus/piano/releases/latest`. Não é link: tocar nele não abre nada. Mas dá para copiá-lo: com um toque longo no endereço, uma parte dele fica selecionada e aparece o menu do Android com `Copiar` e `Selecionar tudo`. Para copiar o endereço inteiro, toque em `Selecionar tudo` e depois em `Copiar`; aí é só colar no navegador.

O que acontece:
- Plugar o piano no cabo USB (com o piano ligado): em até 2 segundos, o status muda para
  `Piano conectado: <nome do aparelho>`, sem precisar tocar em nada, e a ajuda `Se o piano não
  aparecer:` some.
- Desplugar o cabo ou desligar o piano: o status muda na hora para o aviso `Piano desconectado: …`,
  em vermelho, e a ajuda volta a aparecer.
- Plugar de novo: o status volta a `Piano conectado: …`, sem fechar nem reabrir o app.
- Tocar em `Abrir a fase <n>`: abre a tela Preparação dessa fase. (Ainda não começa a ouvir o
  piano: isso só acontece no `Começar` da Preparação.)
- Tocar em `Revisar a fase <n>` (só com as três fases concluídas): abre a tela Preparação daquela
  fase, para revisar.
- Tocar em `Testar o piano`: abre a tela Testar o piano.
- Tocar em `Calibrar o atraso`: abre a tela Calibrar o atraso (funciona com ou sem piano; lá, o
  `Começar` só acende com o piano conectado).
- Tocar em qualquer texto: nada.
- Toque longo no endereço (última linha): seleciona para copiar, como descrito acima. Nas outras linhas, nada.
- Botão ou gesto de voltar do celular: fecha o app.
- Voltar ao Início depois de tocar: o bloco "Hoje" já mostra as aprovadas e a fase atualizadas.
- Voltar ao Início depois de calibrar: a linha do item 7 já mostra o atraso novo. Se voltar
  enquanto a calibração ainda mostra `Guardando o atraso…`, a linha muda sozinha assim que o atraso
  for guardado.
- Conectar ou desconectar um fone ou caixa (com fio ou Bluetooth) com o Início aberto: a linha do
  item 7 muda sozinha, em cerca de um segundo, para a calibração da nova saída do som (ou para o
  texto de saída não calibrada, ou o do Bluetooth).

## Tela Preparação
Aberta pelo `Abrir a fase <n>` do Início (ou por um `Revisar a fase <n>`, para revisar), ou pelo
`Ir para a fase <n>` do Relatório. Mesmo fundo e estilo do Início: só texto e botões, alinhados à
esquerda; rola se não couber. Exemplo da fase 1:

1. Título: `Fase <n> · <nome>` (ex.: `Fase 1 · Reconhecimento`)
2. Em letra um pouco menor: as mãos, `Mão direita`, `Mão esquerda` ou `Mãos juntas`
3. **Só se a fase já foi concluída** (revisão): `Revisão: esta fase já está concluída.`
4. `No livro: só as 8 primeiras notas, 4 vezes seguidas. Depois da 8ª, volte à primeira, sem seguir para as próximas notas do livro.`
5. **Só se a fase ainda não foi concluída:** `Aprovada: pelo menos 31 das 32 notas certas de primeira. Para passar de fase: 3 aprovadas seguidas.`
   (na fase 3, com as duas mãos: `Aprovada: pelo menos 61 das 64 notas certas de primeira, somando as duas mãos. Para passar de fase: 3 aprovadas seguidas.`)
6. `Sem metrônomo: o app espera cada nota.`
7. `Se errar, siga em frente, sem voltar: o app acompanha você.`
8. `Devagar, sem pressa. Dedos perto das teclas, punho e ombros soltos. Depois de tocar, deixe a tecla subir; não precisa apertar o fundo.`
9. O status do piano, com os mesmos textos e cores do Início (ex.: `Piano conectado: Roland Digital Piano`)
   e, quando o piano não está chegando, a mesma ajuda `Se o piano não aparecer:` logo abaixo.
10. `Quando estiver pronto, toque em Começar.`
11. Botão: `Começar`. Só funciona com o piano conectado; sem piano, fica apagado (cinza) e tocar
    nele não faz nada.
12. Botão com contorno: `Voltar`

**Só quando a tentativa anterior foi encerrada pelo app** (ver Tocando), aparece no topo, antes
do título, um destes textos:
- `A execução passou de 10 minutos e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.`
- `A execução ficou grande demais para o app guardar e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.` (raro)

O que acontece:
- Plugar ou desplugar o piano: o status muda na hora, e o `Começar` acende ou apaga.
- Tocar em `Começar` (com o piano conectado): abre a tela Tocando.
- Tocar no piano nesta tela: nada (o app só ouve depois do `Começar`).
- Tocar em `Voltar`, ou o voltar do celular: volta ao Início.

## Tela Tocando
Aberta pelo `Começar` da Preparação. Pouca coisa, só texto e um botão, alinhados à esquerda: o
aluno olha o livro e o piano, não o celular. Não há teclado, partitura, cores, animação nem som.
**Enquanto ela estiver aberta, a tela do celular não apaga sozinha.**

1. O mesmo cabeçalho da Preparação: título `Fase <n> · <nome>` (ex.: `Fase 1 · Reconhecimento`)
   e, embaixo, em letra um pouco menor, as mãos (`Mão direita`, `Mão esquerda` ou `Mãos juntas`)
2. Em letra grande: `Repetição <r> de 4` (ex.: `Repetição 1 de 4`). Muda para a seguinte assim que
   a última nota da repetição é tocada.
3. Logo abaixo, na mesma letra grande: `Nota <p> de 8` (ex.: `Nota 3 de 8`), a nota do padrão que
   o app está esperando agora. Anda uma a cada nota certa e volta a `Nota 1 de 8` a cada
   repetição. Com as mãos juntas, cada posição é a nota das duas mãos: só anda quando as duas a
   tocaram. Uma tecla errada não faz a posição andar: o app continua esperando a mesma nota.
   **Errou e seguiu em frente:** se, depois da tecla errada, o aluno toca as 3 notas seguintes
   do livro (começando na nota logo depois da errada, ou pulando uma), sem outra tecla errada no
   meio, o app acompanha: na 3ª delas, a posição pula para a nota seguinte a essas três (ex.: na
   fase 1, dó, ré no lugar do mi, fá, sol, lá: a posição vai de `Nota 2 de 8` direto para
   `Nota 6 de 8`), e a repetição também muda se as três atravessarem o fim da repetição. Perto do
   fim do trecho, bastam as notas que faltam. Se o erro foi na última nota do trecho, isso não
   vale: o app espera a nota certa. Com as mãos juntas, cada uma das 3 posições conta só quando
   as duas mãos a tocaram.
4. Uma linha de aviso, na mesma letra grande (com espaço para três linhas, mesmo vazia: o botão
   não pula). Sem cor e sem som. Um destes textos, ou nada:
   - Ao abrir, até a primeira nota certa: `Comece quando quiser, pelo dó.`
   - Tecla errada: `Não é o <tecla tocada>. Confira no livro.` (ex.: `Não é o ré. Confira no livro.`).
     Diz só a tecla que o aluno tocou, não a certa. As teclas pretas aparecem com ♯ ou ♭:
     meio tom acima da nota esperada é o sustenido dela, meio tom abaixo é o bemol dela (esperando
     o mi, o ré sustenido aparece como `Não é o mi♭. Confira no livro.`); as outras pretas são
     `dó♯`, `mi♭`, `fá♯`, `sol♯` e `si♭`.
   - Segunda tecla errada na mesma nota: `É o <nota>, dedo <dedo>.` (ex.: `É o mi, dedo 2.`); com
     as mãos juntas, diz a mão: `Mão <mão>: é o <nota>, dedo <dedo>.` (ex.: `Mão esquerda: é o sol, dedo 2.`)
   - A próxima nota tocada antes da hora: `Pulou o <nota>.` (ex.: `Pulou o fá.`)
   - Com as mãos juntas, uma mão foi para a nota seguinte antes de a outra tocar a dela:
     `A mão <mão> não esperou a <outra>. Toque a <outra>; depois, as duas juntas.` (ex.: `A mão direita não esperou a esquerda. Toque a esquerda; depois, as duas juntas.`)
   - A mesma nota da esperada, mas com a mão esquerda acima da direita (raro): sempre
     `As mãos se cruzaram. Ponha a esquerda abaixo da direita, como no livro.`, quantas vezes
     acontecer (essas teclas não contam para o `É o <nota>…`).
   - Nenhum aviso (a linha fica como estava) para teclas antes da primeira nota certa, para a
     última nota certa tocada de novo e para tocar o exercício em outra oitava.
   - O aviso de tecla errada fica na tela até a próxima nota certa, que o apaga.
   - Errou e seguiu em frente: enquanto o aluno toca as notas seguintes, o aviso continua o da
     primeira tecla errada (ex.: `Não é o ré. Confira no livro.`; essas notas não viram
     `É o mi, dedo 2.`) e a posição não anda. Na 3ª nota seguida, o aviso some e a posição pula
     (item 3). Se ele erra uma tecla antes da 3ª, as notas que ele tinha tocado depois da errada
     contam como erradas na nota esperada, e o aviso pode passar a `É o <nota>, dedo <dedo>.`
     (ex.: dó, ré, fá, sol, si: `É o mi, dedo 2.`, ainda em `Nota 2 de 8`).
5. Botão: `Parar`

Exemplo, no meio da fase 1, logo depois de uma tecla errada:

```
Fase 1 · Reconhecimento
Mão direita
Repetição 2 de 4
Nota 3 de 8
Não é o ré. Confira no livro.
[Parar]
```

O que acontece:
- Tocar as notas certas: nada muda além da repetição, da posição e do aviso. Sem som, sem cor,
  sem contagem.
- Tocar a última nota da 4ª repetição: aparece por um instante `Salvando…` (abaixo) e depois a
  tela Relatório.
- Tocar em `Parar`, ou o voltar do celular: a execução é descartada (não é salva e não conta) e
  volta a Preparação.
- Girar o celular, ou ir para outro app e voltar: a execução continua de onde estava; as notas
  tocadas enquanto isso contam normalmente; nada se perde nem conta duas vezes.
- Errar uma nota e seguir lendo, sem voltar: na 3ª nota certa seguida, a posição pula para
  acompanhar (item 3). A nota que ficou para trás conta como não certa de primeira.
- Passar de 10 minutos desde o `Começar`: a execução é encerrada e descartada, como no `Parar`, e
  a Preparação aparece com o aviso no topo
  `A execução passou de 10 minutos e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.`
  (Raro: se a gravação ficar grande demais antes disso, o aviso é
  `A execução ficou grande demais para o app guardar e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.`)
- Desplugar o piano ou parte do que foi tocado não chegar ao app: a tela muda na hora para
  "Execução interrompida" (abaixo).

### Tocando: salvando
Logo depois da última nota, por um instante:
1. O cabeçalho: `Fase <n> · <nome>` e, embaixo, as mãos
2. `Salvando…`

Sem botões; o voltar do celular não faz nada. Em seguida, aparece o Relatório. A tela do celular
continua sem apagar.

### Tocando: execução interrompida
Quando o piano desconecta, ou parte do que foi tocado não chega ao app. A execução não conta, nem
a favor nem contra (não soma nem zera as aprovadas seguidas). **A tela do celular continua sem
apagar.**

1. O cabeçalho: `Fase <n> · <nome>` e, embaixo, as mãos
2. Um destes textos:
   - Piano desconectado no meio: `O piano desconectou na <r>ª repetição. Esta execução não conta, nem a favor nem contra. Quando ele voltar, toque em Começar de novo.`
     (ex.: `O piano desconectou na 2ª repetição. …`)
   - Piano desconectado antes da primeira nota certa (a execução nem tinha começado):
     `O piano desconectou. Quando ele voltar, toque em Começar de novo.`
     (Com as mãos juntas, a primeira tecla do primeiro par já conta como começo: desconectar
     depois dela dá o texto de cima, `O piano desconectou na 1ª repetição. …`.)
   - Parte não chegou: `Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra: você continua com <x> de 3 aprovadas seguidas. Quando quiser, toque em Começar de novo.`
     Numa fase já concluída (revisão), sem a contagem: `Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra. Quando quiser, toque em Começar de novo.`
   - Parte não chegou antes da primeira nota certa (a execução nem tinha começado; nada é
     guardado): `Parte do que você tocou não chegou ao app (não foi erro seu). Quando quiser, toque em Começar de novo.`
3. **Raro:** `Não foi possível guardar o que você tocou nesta execução.`
4. Só a linha do status do piano (ex.: `Piano desconectado: Roland Digital Piano. Confira se ele está ligado e se o cabo USB está bem encaixado.`, em vermelho), **sem** a ajuda `Se o piano não aparecer:`.
5. Botão: `Começar de novo`. Só funciona com o piano conectado; até ele voltar, fica apagado (cinza).
6. Botão com contorno: `Voltar ao Início`

O que acontece:
- Plugar o piano de novo: o status volta a `Piano conectado: …` e o `Começar de novo` acende.
- Tocar em `Começar de novo`: a tela Tocando da mesma fase, do início (`Repetição 1 de 4`, `Nota 1 de 8`).
- Tocar em `Voltar ao Início`, ou o voltar do celular: volta ao Início.

### Tocando: não foi possível salvar
Raro (um defeito do app ou do celular), no lugar do Relatório:
1. O cabeçalho: `Fase <n> · <nome>` e, embaixo, as mãos
2. `Não foi possível salvar esta execução, então ela não conta.`
3. Botão com contorno: `Voltar ao Início` (o voltar do celular faz o mesmo).

### Tocando: salva, mas sem relatório
Raro (um defeito do app ou do celular): a execução foi salva e conta, mas o relatório não pôde ser
montado. No lugar do Relatório:
1. O cabeçalho: `Fase <n> · <nome>` e, embaixo, as mãos
2. `A execução foi salva, mas não foi possível montar o relatório. Volte ao Início para ver o seu progresso.`
3. Botão: `Voltar ao Início` (o voltar do celular faz o mesmo).

## Tela Relatório
Aberta sozinha depois da última nota. Só texto, alinhado à esquerda, sem cores de vitória, sem
nota ou pontuação; rola se não couber. **Enquanto ela estiver aberta, a tela do celular não apaga
sozinha** (o aluno lê ao piano, antes de tocar de novo). De cima para baixo:

1. `Fase <n> · <nome>` (ex.: `Fase 1 · Reconhecimento`)
2. Em letra maior, o resultado: `Aprovada` ou `Não aprovada`. Quando bastaria uma nota a mais
   para aprovar: `Não aprovada por uma nota`.
3. `<x> de <total> notas certas de primeira.` (ex.: `31 de 32 notas certas de primeira.`; na fase 3, de 64).
   A nota que ficou para trás quando o aluno errou e seguiu em frente (Tocando, item 3) conta como
   não certa de primeira, e a repetição dela entra no `Onde errou`.
4. **Só na não aprovada,** logo abaixo: `Para aprovar: <mínimo> de <total>.` (`Para aprovar: 31 de 32.`;
   na fase 3, `Para aprovar: 61 de 64.`)
5. **Só se errou alguma:** `Onde errou: na <r>ª repetição.` (ex.: `Onde errou: na 2ª repetição.`,
   `Onde errou: na 1ª e na 3ª repetição.`, `Onde errou: na 1ª, na 2ª e na 3ª repetição.`); se
   errou nas quatro: `Onde errou: em todas as repetições.`
6. **Só se houver dica:** título pequeno `Dica principal` e, embaixo, uma destas, nesta ordem de
   prioridade:
   - Depois de **3 não aprovadas seguidas** numa fase ainda não concluída (as que não contam
     ficam de fora), a sugestão de consolidar, no lugar da dica de notas (que então não aparece):
     - nas fases 1 e 2: `Vamos consolidar: tire a mão do teclado, solte o braço e respire. Depois leia o trecho no livro dizendo o nome de cada nota e toque bem devagar: o app espera.`
     - na fase 3: `Vamos consolidar: solte as mãos e respire. Antes de tocar em De novo, toque o trecho uma vez só com a mão <mão>, bem devagar, por conta própria. Depois volte às duas.`
       (a mão que mais errou; se as duas erraram igual, a esquerda; ex.: `… só com a mão esquerda, bem devagar, …`)
   - Só na não aprovada (sem a sugestão de consolidar):
     - nas fases 1 e 2: `Antes de tocar de novo, leia o trecho no livro dizendo o nome e o dedo de cada nota. Depois toque bem devagar, uma nota de cada vez.`
     - na fase 3: `As duas mãos tocam as mesmas notas. Toque de novo bem devagar, dizendo o nome de cada nota em voz alta, e só siga quando as duas tiverem tocado.`
   - Só na fase 3, quando as mãos chegam uma depois da outra: `As mãos estão chegando uma depois da outra. Toque as duas juntas, mesmo que fique mais devagar.`
   - Se o pedal da direita foi usado: `Você usou o pedal. O Hanon é tocado sem pedal: deixe o pé fora dele.`
7. **Só se houver mais de uma dica:** título pequeno `Também` e as outras, uma por linha (com a
   sugestão de consolidar, a das mãos e a do pedal vêm aqui).
8. **Só na aprovada:** o volume de cada dedo, só como referência, uma linha por mão (na fase 3,
   primeiro a direita, depois a esquerda), com cada número arredondado de 5 em 5:
   `Volume de cada dedo da mão <mão>, em % da média da mão (não conta para aprovar): dedo 1 <n>%, dedo 2 <n>%, dedo 3 <n>%, dedo 4 <n>% e dedo 5 <n>%.`
   (ex.: `Volume de cada dedo da mão direita, em % da média da mão (não conta para aprovar): dedo 1 105%, dedo 2 105%, dedo 3 105%, dedo 4 80% e dedo 5 105%.`)
   e, logo abaixo: `Não tente compensar apertando; o som igual vem da mão solta e do peso do braço.`
9. **Só se alguma nota certa foi tocada de novo:** `Algumas notas foram tocadas de novo depois de certas. Não precisa: siga em frente mesmo que a nota saia fraca.`
10. O progresso, um destes:
    - `Aprovadas seguidas: <x> de 3` (ex.: `Aprovadas seguidas: 1 de 3`; uma não aprovada volta a 0)
    - Na terceira aprovada seguida: `Fase <n> concluída. Próxima: Fase <n+1> · <nome>.` (ex.: `Fase 1 concluída. Próxima: Fase 2 · Espelho.`)
    - Ao concluir a fase 3, só: `Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta.`
    - Numa fase já concluída (revisão): `Revisão: esta fase já está concluída.`
    - (Raro: se uma versão nova do app passar a pedir menos aprovadas seguidas, por exemplo
      `Você tem 2 aprovadas seguidas e a fase agora pede 2: a próxima aprovada conclui a fase.`)
11. **Só se o piano não estiver conectado:** o status do piano e, se for o caso, a ajuda `Se o piano não aparecer:`.
12. Os botões, conforme o caso:
    - **Esta execução concluiu a fase 1 ou 2:** botão `Ir para a fase <n+1>` (ex.: `Ir para a fase 2`)
      e, embaixo, botão com contorno `De novo`.
    - **Nos outros casos** (a fase ainda não foi concluída, é uma revisão, ou esta execução
      concluiu a fase 3): botão `De novo` e, embaixo, botão com contorno `Voltar ao Início`.
    - `De novo` fica apagado (cinza) sem o piano conectado.

Exemplo, primeira execução da fase 1 com um erro:

```
Fase 1 · Reconhecimento
Aprovada
31 de 32 notas certas de primeira.
Onde errou: na 2ª repetição.
Volume de cada dedo da mão direita, em % da média da mão (não conta para aprovar): dedo 1 100%, dedo 2 100%, dedo 3 100%, dedo 4 95% e dedo 5 105%.
Não tente compensar apertando; o som igual vem da mão solta e do peso do braço.
Aprovadas seguidas: 1 de 3
[De novo]
[Voltar ao Início]
```

Exemplo, terceira não aprovada seguida da fase 1:

```
Fase 1 · Reconhecimento
Não aprovada
29 de 32 notas certas de primeira.
Para aprovar: 31 de 32.
Onde errou: na 1ª, na 2ª e na 3ª repetição.
Dica principal
Vamos consolidar: tire a mão do teclado, solte o braço e respire. Depois leia o trecho no livro dizendo o nome de cada nota e toque bem devagar: o app espera.
Aprovadas seguidas: 0 de 3
[De novo]
[Voltar ao Início]
```

O que acontece:
- Tocar em `De novo`: a tela Tocando da mesma fase, direto (sem passar pela Preparação), com
  `Repetição 1 de 4`, `Nota 1 de 8` e `Comece quando quiser, pelo dó.`
- Tocar em `Ir para a fase <n+1>`: a Preparação da fase seguinte.
- Tocar em `Voltar ao Início`, ou o voltar do celular: volta ao Início.

## Tela Testar o piano
Aberta pelo botão `Testar o piano` do Início. Mesmo fundo e estilo do Início: só texto, alinhado à
esquerda. **Enquanto esta tela estiver aberta, a tela do celular não apaga sozinha** (o aluno toca
olhando para as teclas); ao voltar para o Início, o celular volta a apagar a tela no tempo de
sempre.

A tela tem duas partes, separadas por uma linha fina horizontal:

- **Topo fixo:** não rola e não se mexe ao arrastar o dedo.
- **Lista, embaixo:** a única parte que rola.

O que vai em cada parte depende de como o celular está:

**Celular em pé (retrato)**
- Topo fixo, nesta ordem: título grande `Testar o piano`; o status do piano; a instrução (item 3
  abaixo).
- Lista, nesta ordem: a dica curta (item 4, só quando há problema); o teclado virtual (item 5, só
  na versão de teste); os eventos (item 6).

**Celular deitado (paisagem; por exemplo, apoiado na estante do piano)**
- Topo fixo, compacto (cerca de 1/3 da altura da tela): título `Testar o piano`, em letra menor
  que no retrato, e logo abaixo o status do piano. A instrução **não** fica no topo.
- Lista, nesta ordem: a dica curta (item 4, só quando há problema); a instrução (item 3); o teclado
  virtual (item 5, só na versão de teste); os eventos (item 6).

Com a letra do celular configurada muito grande, se o topo não couber em metade da altura, só
então ele rola por dentro; com a letra normal, isso não acontece.

1. Título: `Testar o piano`
2. Status do piano: o mesmo texto e a mesma cor do Início para a mesma situação (ex.:
   `Piano conectado: Roland Digital Piano`), com uma diferença: sem piano, o texto é
   `Nenhum piano conectado. Ligue o piano e conecte o cabo USB ao celular. O app percebe o piano sozinho; se nada mudar em alguns segundos, veja a dica no começo da lista.`
   (na cor normal, não em vermelho).
3. Instrução: `Toque algumas teclas e use os pedais. Cada evento aparece na lista abaixo, o mais recente em cima. C4 é o dó central; o número indica a oitava.`
4. **Só quando o status é** `Nenhum piano conectado…`, `Piano desconectado…` ou `Não foi possível
   abrir o piano…`: uma dica curta, como primeira linha da lista, na cor normal:
   `Dica: o cabo deve estar na porta “USB to Host” do piano. Mais dicas no Início.`
   Ela ocupa uma ou duas linhas e não esconde os eventos. Some quando o piano conecta. As dicas
   completas (`Se o piano não aparecer:`) ficam só no Início.
5. **Só na versão de teste** (o APK "debug", usado no desenvolvimento; o app baixado das
   Releases **não** tem isto): o bloco do teclado virtual, para testar sem o piano:
   - Título pequeno: `Teclado virtual (só na versão de teste)`
   - Texto: `Segure um botão para abaixar a tecla e solte para soltá-la. Os eventos entram na mesma lista do piano.`
   - Uma fileira de 8 botões com contorno: `C4` `D4` `E4` `F4` `G4` `A4` `B4` `C5`
   - Uma fileira de 5 botões com contorno: `C#4` `D#4` `F#4` `G#4` `A#4`
   - Um botão largo com contorno: `Pedal de sustentação`

   Segurar o botão de uma nota põe na lista `<nota> tocada, força 80 de 127` (a força é sempre
   80); soltar o botão põe `<nota> solta`. Segurar `Pedal de sustentação` põe
   `Pedal de sustentação (o da direita) pressionado`; soltar,
   `Pedal de sustentação (o da direita) solto`. Os eventos do teclado virtual e os do piano
   aparecem misturados na mesma lista, na ordem em que chegam. O teclado rola junto com a lista
   (com o celular deitado, ele ocupa quase toda a lista; role para ver os eventos).
6. A lista de eventos: uma linha de texto por evento, a mais recente em cima. Mostra os 50 mais
   recentes; os mais antigos vão sumindo do fim.
   - Enquanto nada chegou, a lista tem uma linha só: `Nenhum evento chegou ainda.`
   - Tecla abaixada: `<nota> tocada, força <força> de 127` (ex.: `C4 (dó) tocada, força 64 de 127`).
     A nota aparece com a letra, a oitava e o nome em solfejo: o dó central é `C4 (dó)`, e o fá
     sustenido da oitava de baixo é `F#3 (fá#)`. A força vai de 1 (toque bem leve) a 127 (bem forte).
   - Tecla solta: `<nota> solta` (ex.: `C4 (dó) solta`).
   - Pedais, cada um com uma linha ao pisar e outra ao soltar:
     - `Pedal de sustentação (o da direita) pressionado` / `Pedal de sustentação (o da direita) solto`
     - `Pedal tonal (o do meio) pressionado` / `Pedal tonal (o do meio) solto` (se o piano tiver três pedais)
     - `Pedal suave (o da esquerda) pressionado` / `Pedal suave (o da esquerda) solto`

     O pedal conta como pressionado com qualquer pisada, mesmo bem leve, e como solto só quando
     sobe de todo. Em pianos com meio-pedal, que mandam vários valores a cada pisada, aparece uma
     linha só ao pisar e outra só ao soltar de todo.
   - Outro controle do piano (raro; botões ou alavancas que o piano tenha):
     `Outro controle (nº <número>): valor <valor>` (ex.: `Outro controle (nº 7): valor 100`).
   - Marcos de conexão, quando o piano é conectado ou desconectado com a tela aberta:
     `— Piano desconectado —`, `— Piano conectado de novo —` (quando volta depois de desconectado)
     e `— Piano conectado —` (quando a tela foi aberta sem piano e ele é conectado depois). Ao abrir
     a tela, não aparece marco: o status no topo já diz como está.

Exemplo com o celular em pé, depois de tocar e soltar o dó central, pisar no pedal da direita,
tocar e soltar o mi e soltar o pedal:

```
Testar o piano
Piano conectado: Roland Digital Piano
Toque algumas teclas e use os pedais. Cada evento aparece na lista abaixo, o mais recente em cima. C4 é o dó central; o número indica a oitava.
────────────────────────
Pedal de sustentação (o da direita) solto
E4 (mi) solta
E4 (mi) tocada, força 71 de 127
Pedal de sustentação (o da direita) pressionado
C4 (dó) solta
C4 (dó) tocada, força 64 de 127
```

Exemplo com o celular deitado, logo depois de o cabo soltar (as linhas de baixo continuam na lista,
basta rolar):

```
Testar o piano
Piano desconectado: Roland Digital Piano. Confira se ele está ligado e se o cabo USB está bem encaixado.
────────────────────────
Dica: o cabo deve estar na porta “USB to Host” do piano. Mais dicas no Início.
Toque algumas teclas e use os pedais. Cada evento aparece na lista abaixo, o mais recente em cima. C4 é o dó central; o número indica a oitava.
— Piano desconectado —
E4 (mi) solta
E4 (mi) tocada, força 71 de 127
C4 (dó) solta
```

O que acontece:
- Tocar no piano: cada tecla abaixada ou solta e cada pisada num pedal vira, na hora, uma linha nova no topo da lista.
- Arrastar a lista: rola só a lista; o que está no topo fixo fica parado. Arrastar o topo fixo não
  faz nada.
- Desplugar o piano: o status muda para o aviso `Piano desconectado: …` (em vermelho), a dica curta
  `Dica: o cabo deve estar na porta “USB to Host” do piano. Mais dicas no Início.` aparece como
  primeira linha da lista, e os eventos ganham, no topo, a linha `— Piano desconectado —`; o resto
  da lista continua como estava, logo abaixo. Plugar de novo: o status volta a
  `Piano conectado: …`, a dica some, aparece `— Piano conectado de novo —` e os eventos voltam a
  chegar, sem sair da tela.
- Tocar em qualquer texto ou linha da lista: nada.
- Botão ou gesto de voltar do celular: volta ao Início. Ao abrir `Testar o piano` de novo, a lista começa vazia.
- Ir para outro app (ou para a tela inicial do celular) e voltar: a lista continua como estava. O que
  for tocado enquanto o app estiver fora de vista não aparece.
- Girar o celular: a tela continua em Testar o piano, com a lista como estava; muda só a arrumação
  (em pé ou deitado, como descrito acima).
- Deixar o celular parado: a tela não apaga enquanto Testar o piano estiver aberta.

## Tela Calibrar o atraso
Aberta pelo botão `Calibrar o atraso` do Início. Mesmo fundo e estilo do Início: só texto e
botões, alinhados à esquerda; rola se não couber. Não há teclado, luz, contagem na tela nem nada
que pisque no ritmo: **o único som é o clique do metrônomo**, que sai pelo alto-falante do celular
(ou pelo fone ou caixa ligados a ele), no volume de mídia do celular.

O clique é curto e seco. Os cliques vêm um por segundo, em grupos de dois: o primeiro de cada grupo
é um pouco mais agudo e um pouco mais forte que o segundo. São 16 cliques: 4 de contagem (dois
grupos), só para contar junto, ainda sem tocar, e 12 para tocar junto. Do `Começar` ao resultado,
cerca de 16 segundos.

Nenhum número aparece com sinal: o sentido vem em palavras, `depois do clique` ou `antes do clique`.

No topo de todos os estados, o título grande: `Calibrar o atraso`.

### Calibrar: instruções (ao abrir)
Ao abrir, por uma fração de segundo, só o título; logo aparece o resto, nesta ordem:

1. Título: `Calibrar o atraso`
2. Em letra maior: `Toque no pulso, junto com o clique: não espere ouvi-lo para então tocar.`
3. **Só se a calibração anterior foi interrompida** (ver abaixo):
   `A calibração foi interrompida (por uma ligação, outro app ou a tela apagada), e nada foi guardado. Quando quiser, toque em Começar.`
4. `Ao tocar em Começar, vêm 4 cliques de contagem: ainda sem tocar, conte “um e dois e” baixinho junto com eles. Depois vêm mais 12: siga contando e toque uma tecla do meio do teclado junto com cada um, como quem bate palmas numa música, com a mão solta e toque leve. Leva cerca de 16 segundos.`
5. `O som do celular sai com um pequeno atraso, o piano leva um instante para avisar o app, e cada pessoa toca junto com o metrônomo de um jeito um pouco diferente. O app mede tudo isso de uma vez para saber, nas fases com metrônomo (a partir da fase 4), se você tocou no tempo.`
6. `Antes de começar, ajuste o volume de mídia do celular para ouvir bem o clique mesmo com o piano soando.`
7. `Com fone ou caixa Bluetooth, o atraso é maior, pode mudar a cada conexão e às vezes nem dá para medir; para estudar com metrônomo, prefira o alto-falante do celular ou um fone com fio. Se usar Bluetooth, calibre de novo sempre que conectar.`
8. **Só se a saída do som de agora já tem um atraso calibrado**, com o mesmo texto do Início (item 7
   do Início): `Atraso calibrado: <ms> ms depois do clique (<saída do som>).` (ex.:
   `Atraso calibrado: 42 ms depois do clique (alto-falante do celular).`) ou
   `Atraso calibrado: <ms> ms antes do clique (<saída do som>).` Sem calibração nesta saída, a linha
   não aparece (a duração aparece uma vez só, no item 4). Raro: se o app não conseguir ler as
   calibrações, a linha também não aparece; o resto da tela aparece e dá para calibrar normalmente.
9. O status do piano, com os mesmos textos e cores do Início (ex.: `Piano conectado: Roland Digital Piano`)
   e, quando o piano não está chegando, a mesma ajuda `Se o piano não aparecer:` logo abaixo.
10. **Só se o volume de mídia do celular estiver abaixo da metade do máximo**, em letra um pouco
    maior, logo acima do `Começar`:
    `O volume de mídia do celular está baixo: aumente antes de calibrar, para ouvir os cliques.`
11. Botão: `Começar`. Só funciona com o piano conectado; sem piano, fica apagado (cinza) e tocar
    nele não faz nada. O aviso do item 10 não impede de começar.
12. Botão com contorno: `Voltar`

O que acontece:
- Plugar ou desplugar o piano: o status muda na hora, e o `Começar` acende ou apaga.
- Aumentar ou baixar o volume pelos botões do celular com esta tela aberta: o aviso do item 10
  aparece ou some em até meio segundo.
- Conectar ou desconectar um fone ou caixa: em até meio segundo, a linha do item 8 passa a mostrar
  a calibração da nova saída do som (ou some, se ela não tiver uma).
- Tocar no piano nesta tela: nada (o app só ouve depois do `Começar`).
- Tocar em `Começar` (com o piano conectado): os cliques começam logo, cerca de meio segundo
  depois, e a tela passa para "Calibrar: ouvindo".
- Tocar em `Voltar`, ou o voltar do celular: volta ao Início.

### Calibrar: ouvindo (o metrônomo tocando)
**Enquanto o metrônomo toca, a tela do celular não apaga sozinha.**

1. Título: `Calibrar o atraso`
2. O status do piano (ex.: `Piano conectado: Roland Digital Piano`)
3. Em letra maior, uma linha que muda **uma vez só**:
   - Durante os 3 primeiros cliques de contagem: `Contagem: ainda sem tocar, conte “um e dois e”.`
   - A partir do último clique da contagem (o 4º), um segundo antes do primeiro clique para tocar
     junto, para dar tempo de ler: `Depois da contagem, uma tecla a cada clique, até o último.`
4. `Toque no pulso, junto com o clique: não espere ouvi-lo para então tocar.`
5. Botão com contorno: `Parar`

Nada mais muda na tela enquanto os cliques tocam: não há contador de cliques nem nada piscando.
Depois do último clique, cerca de meio segundo de silêncio, e a tela passa ao resultado.

O que acontece:
- Tocar teclas do piano: o app anota cada tecla abaixada (qualquer tecla, de qualquer força;
  soltar a tecla e os pedais não contam). Uma tecla tocada muito longe de qualquer clique, ou uma
  segunda tecla no mesmo clique, é ignorada.
- Tocar em `Parar`, ou o voltar do celular: o som para na hora, nada é guardado, e a tela volta às
  instruções (sem aviso). Para sair da tela, toque em `Voltar` lá (ou o voltar do celular de novo).
- Desplugar o piano: o som para na hora, e a tela passa a "Calibrar: não mediu", com o motivo do piano.
- Conectar ou desconectar um fone ou caixa (com fio ou Bluetooth): o som para na hora (em até meio
  segundo, às vezes um pouco mais com Bluetooth), nada é guardado, e a tela passa a "Calibrar: não
  mediu", com o motivo da saída do som.
- Ir para outro app, para a tela inicial do celular, ou apagar a tela pelo botão do celular (ou
  receber uma ligação): o som para na hora, nada é guardado. Ao voltar ao app, a tela mostra as
  instruções com o aviso do item 3.
- Girar o celular: a calibração continua, os cliques não param e a tela continua igual.

### Calibrar: guardando
Por uma fração de segundo depois do resultado (a tela continua acesa):

1. Título: `Calibrar o atraso`
2. `Guardando o atraso…`

### Calibrar: atraso medido
1. Título: `Calibrar o atraso`
2. Em letra maior, um destes:
   - `Atraso calibrado: <ms> ms depois do clique.` (ex.: `Atraso calibrado: 42 ms depois do clique.`;
     também `0 ms depois do clique`, quando o valor arredondado dá zero)
   - Quando o aluno tocou, em média, um pouco antes dos cliques:
     `Atraso calibrado: <ms> ms antes do clique.` (ex.: `Atraso calibrado: 12 ms antes do clique.`)
3. `Saída do som: <saída do som>.` (ex.: `Saída do som: alto-falante do celular.`). Não aparece se o
   celular não informou por onde o som saiu.
4. A explicação do número, com o mesmo número do item 2:
   - Depois do clique: `Em média, suas teclas chegaram ao app <ms> milésimos de segundo depois de cada clique, somando o atraso do som, o do piano e o seu jeito de tocar junto. Não é uma nota: qualquer valor aceito serve, e não precisa repetir para mudar o número.`
   - Antes do clique: `Em média, suas teclas chegaram ao app <ms> milésimos de segundo antes de cada clique: quem toca com metrônomo costuma antecipar um pouco, e isso é normal. Não é uma nota: qualquer valor aceito serve, e não precisa repetir para mudar o número.`
5. `Guardado. Nas fases com metrônomo, a partir da fase 4, esse instante vai valer como o seu “junto com o clique”. O app guarda um atraso para cada saída do som e usa sozinho o da saída ligada, então não precisa calibrar a cada dia. Calibre de novo se trocar de piano ou, com fone ou caixa Bluetooth, sempre que conectar.`
6. O status do piano (e a ajuda, se ele não está chegando), como nas instruções.
7. Botão: `Voltar`
8. Botão com contorno: `Calibrar de novo`. Só funciona com o piano conectado; sem piano, fica
   apagado (cinza).

A variação dos toques não aparece (fica só guardada com a medição).

A tela pode apagar sozinha de novo, no tempo de sempre do celular.

O que acontece:
- Tocar em `Voltar`, ou o voltar do celular: volta ao Início, que já mostra
  `Atraso calibrado: <ms> ms depois do clique (<saída do som>).` (ou `antes do clique`), enquanto o
  som sair pela mesma saída.
- Tocar em `Calibrar de novo` (com o piano conectado): os cliques recomeçam direto, sem passar pelas
  instruções, e a tela passa a "Calibrar: ouvindo". A calibração nova, se medir, passa a valer no
  lugar desta, para a saída do som em que foi feita.
- Ir para outro app e voltar, ou girar o celular: a tela continua igual.

### Calibrar: não mediu
Quando o app não conseguiu medir o atraso. Nada é guardado, e o atraso calibrado antes na saída do
som de agora (se houver) continua valendo.

1. Título: `Calibrar o atraso`
2. Em letra maior: `Não foi possível medir o atraso.` (não aparece no caso "mediu, mas não guardou",
   abaixo)
3. O motivo, com o que fazer: um destes textos (os números são exemplos). Quando há mais de um
   motivo, vale o primeiro desta lista, com uma exceção: o piano que desconecta e a saída do som que
   muda param a calibração na hora, durante os cliques, e entre esses dois vale o que acontecer
   primeiro (com um piano que também toca o som, os dois podem vir juntos):
   - Um fone ou caixa conectou ou desconectou no meio: `A saída do som mudou durante a calibração. Deixe o som saindo por onde você vai estudar (alto-falante do celular, fone ou caixa) e toque em Calibrar de novo.`
   - O celular não informou quando o som saiu (raro; mais comum com Bluetooth): `O celular não informou quando os cliques tocaram, então não dá para medir. Se estiver com fone ou caixa Bluetooth, tente com o alto-falante do celular ou um fone com fio; se já estiver assim, toque em Calibrar de novo.`
   - Poucas teclas junto com os cliques (menos de 9 dos 12): `Só 3 dos 12 cliques tiveram uma tecla junto, e o app precisa de pelo menos 9. Toque uma tecla a cada clique, do primeiro depois da contagem até o último. Se o clique estiver baixo, aumente o volume de mídia do celular.`
   - Teclas tocadas, em média, mais de 150 ms depois dos cliques (já arredondado: 150,4 passa, 150,6 não): `Suas teclas chegaram, em média, 230 milésimos de segundo depois de cada clique: tarde demais para ser só o atraso do som. Parece que você esperou ouvir o clique para então tocar. Desta vez, conte “um e dois e” baixinho desde a contagem e toque no mesmo instante do clique, como quem bate palmas numa música. Se estiver com fone ou caixa Bluetooth, tente com o alto-falante do celular.`
   - Com fone ou caixa Bluetooth, atraso fora da faixa (para qualquer lado): `Com fone ou caixa Bluetooth, o clique chega tarde demais para o app saber se você tocou no tempo. Para as fases com metrônomo, use o alto-falante do celular ou um fone com fio e toque em Calibrar de novo.`
   - Teclas tocadas, em média, mais de 80 ms antes dos cliques (já arredondado: 80,4 passa, 80,6 não): `Suas teclas chegaram, em média, 100 milésimos de segundo antes de cada clique: adiantado demais para medir. Desta vez, conte “um e dois e” baixinho desde a contagem e toque no mesmo instante do clique, sem correr na frente dele.`
   - Teclas espalhadas (variação acima de 30 milésimos de segundo, já arredondada: 30,4 passa, 30,6 não): `Os toques variaram demais em volta dos cliques: 45 milésimos de segundo, e o app aceita até 30. Desta vez, conte “um e dois e” baixinho desde a contagem e toque sempre a mesma tecla, com o mesmo dedo e a mão solta.`
   - O piano desconectou no meio: `O piano desconectou durante a calibração. Quando ele voltar, toque em Calibrar de novo.`
   - O som não pôde tocar (raro): `Não foi possível tocar o som do metrônomo. Feche os apps que estejam usando o som e toque em Calibrar de novo.`
   - Mediu, mas não guardou (raro, um defeito do app): `O atraso foi medido, mas não foi possível guardá-lo. Toque em Calibrar de novo.`
4. **Só se a saída do som de agora tinha um atraso calibrado antes** (sem número):
   `Continua valendo o último atraso calibrado para a saída do som de agora (<saída do som>).` (ex.:
   `Continua valendo o último atraso calibrado para a saída do som de agora (alto-falante do celular).`).
   Raro: se o celular não tinha informado a saída daquela calibração,
   `Continua valendo o último atraso calibrado.`
   Não aparece quando o motivo é o do Bluetooth (atraso fora da faixa com fone ou caixa Bluetooth).
5. O status do piano (e a ajuda, se ele não está chegando), como nas instruções.
6. **Só se o volume de mídia do celular estiver abaixo da metade do máximo**, em letra um pouco
   maior, logo acima do `Calibrar de novo`:
   `O volume de mídia do celular está baixo: aumente antes de calibrar, para ouvir os cliques.`
7. Botão: `Calibrar de novo`. Só funciona com o piano conectado; sem piano, fica apagado (cinza).
8. Botão com contorno: `Voltar`

O que acontece:
- Plugar ou desplugar o piano: o status muda na hora, e o `Calibrar de novo` acende ou apaga.
- Aumentar ou baixar o volume pelos botões do celular: o aviso do item 6 aparece ou some em até
  meio segundo.
- Conectar ou desconectar um fone ou caixa: em até meio segundo, o item 4 passa a falar da
  calibração da nova saída do som (ou some, se ela não tiver uma).
- Tocar em `Calibrar de novo` (com o piano conectado): os cliques recomeçam direto e a tela passa a
  "Calibrar: ouvindo".
- Tocar em `Voltar`, ou o voltar do celular: volta ao Início.

### Calibrar: não abriu (raro, um defeito do app)
1. Título: `Calibrar o atraso`
2. `Não foi possível abrir a calibração. Volte ao Início e tente de novo.`
3. Botão com contorno: `Voltar` (volta ao Início, como o voltar do celular)
