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
Fundo liso, claro ou escuro conforme o tema do celular. Só texto e um botão, alinhados à esquerda,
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
3. Texto: `Por enquanto, o app ouve o seu piano pelo cabo USB e ajuda a testar a conexão. Os exercícios ainda não estão prontos.`
4. Botão: `Testar o piano`
5. Texto, do mesmo tamanho e cor do item 3: `Versão instalada: build-<n>` (ex.: `Versão instalada: build-7`). O número é o mesmo do título da página de download.
6. Texto, do mesmo tamanho e cor: `Para atualizar, abra no navegador:`
7. Logo abaixo, colado ao texto anterior, o endereço: `github.com/onofre-matheus/piano/releases/latest`. Não é link: tocar nele não abre nada. Mas dá para copiá-lo: com um toque longo no endereço, uma parte dele fica selecionada e aparece o menu do Android com `Copiar` e `Selecionar tudo`. Para copiar o endereço inteiro, toque em `Selecionar tudo` e depois em `Copiar`; aí é só colar no navegador.

O que acontece:
- Plugar o piano no cabo USB (com o piano ligado): em até 2 segundos, o status muda para
  `Piano conectado: <nome do aparelho>`, sem precisar tocar em nada, e a ajuda `Se o piano não
  aparecer:` some.
- Desplugar o cabo ou desligar o piano: o status muda na hora para o aviso `Piano desconectado: …`,
  em vermelho, e a ajuda volta a aparecer.
- Plugar de novo: o status volta a `Piano conectado: …`, sem fechar nem reabrir o app.
- Tocar em `Testar o piano`: abre a tela Testar o piano.
- Tocar em qualquer texto: nada.
- Toque longo no endereço (última linha): seleciona para copiar, como descrito acima. Nas outras linhas, nada.
- Botão ou gesto de voltar do celular: fecha o app.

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
