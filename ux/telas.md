# Telas (descrição literal para o agente usuário)

Cada seção mostra o que aparece no celular, de cima para baixo, com os textos exatos.
Texto entre `<` e `>` muda conforme a situação; o exemplo ao lado mostra um valor real.

## Antes do app: página de download (Release no GitHub)
Aberta no navegador do celular.

- Título: `build-<n>` (ex.: `build-7`)
- Texto: `Build automático do commit <código longo de letras e números>.`
- Texto: `Para instalar ou atualizar: no celular, baixe o arquivo PianoCoach-build-<n>.apk abaixo e abra.`
- Seção `Assets` (o GitHub mostra em inglês), com três itens:
  - `PianoCoach-build-<n>.apk` (ex.: `PianoCoach-build-7.apk`)
  - `Source code (zip)`
  - `Source code (tar.gz)`

Tocar no `.apk`: o celular baixa o arquivo. Abrir o arquivo baixado: o Android mostra as telas do próprio sistema para instalar (permitir a fonte, Instalar). Essas telas não são do app.

## Ícone do app
- Nome embaixo do ícone: `PianoCoach`
- Ícone: o desenho padrão do Android para apps (o app ainda não tem ícone próprio).
- Tocar no ícone: abre a tela "Olá".

## Tela "Olá" (a única tela por enquanto)
Fundo liso, claro ou escuro conforme o tema do celular. Só texto, alinhado à esquerda, a partir do topo. Não há botões, menus, imagens, animações nem sons.

1. Título grande: `PianoCoach`
2. Texto: `O app está instalado. Por enquanto, não há nada para fazer aqui.`
3. Texto: `Na próxima versão, o app vai ouvir o seu piano pelo cabo USB.`
4. Texto menor, em cor mais apagada: `Versão instalada: build-<n>` (ex.: `Versão instalada: build-7`). O número é o mesmo do título da página de download.

O que acontece:
- Tocar em qualquer texto: nada.
- Botão ou gesto de voltar do celular: fecha o app.
- Plugar o piano no cabo USB: nada, ainda.
