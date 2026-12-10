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

## Ícone do app
- Nome embaixo do ícone: `PianoCoach`
- Ícone: o desenho padrão do Android para apps (o app ainda não tem ícone próprio).
- Tocar no ícone: abre a tela "Olá".

## Tela "Olá" (a única tela por enquanto)
Fundo liso, claro ou escuro conforme o tema do celular. Só texto, alinhado à esquerda, a partir do
topo. Não há botões, menus, imagens, animações nem sons.

1. Título grande: `PianoCoach`
2. Texto: `O app está instalado e funcionando.`
3. Texto: `Em breve, ele vai ouvir o seu piano pelo cabo USB.`
4. Texto, do mesmo tamanho e cor dos anteriores: `Versão instalada: build-<n>` (ex.: `Versão instalada: build-7`). O número é o mesmo do título da página de download.
5. Texto, do mesmo tamanho e cor: `Para atualizar, abra no navegador:`
6. Logo abaixo, colado ao texto anterior, o endereço: `github.com/onofre-matheus/piano/releases/latest`. Não é link: tocar nele não abre nada. Mas dá para copiá-lo: com um toque longo no endereço, uma parte dele fica selecionada e aparece o menu do Android com `Copiar` e `Selecionar tudo`. Para copiar o endereço inteiro, toque em `Selecionar tudo` e depois em `Copiar`; aí é só colar no navegador.

O que acontece:
- Tocar em qualquer texto: nada.
- Toque longo no endereço (última linha): seleciona para copiar, como descrito acima. Nas outras linhas, nada.
- Botão ou gesto de voltar do celular: fecha o app.
- Plugar o piano no cabo USB: nada, ainda.
