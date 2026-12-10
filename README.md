# PianoCoach

App Android que escuta o piano digital pelo cabo USB (USB-MIDI) e funciona como um professor:
você lê a partitura no livro (começando pelo Hanon), toca, e o app avalia, dá uma dica por vez
e conduz a progressão em fases. Tudo fica no aparelho; o app não usa internet.

**Estado atual:** Iteração 1 (ouvir o piano). O app reconhece o piano pelo cabo USB e tem a
tela **Testar o piano**, que mostra cada nota e cada pisada no pedal que chegam. Os exercícios
ainda não estão prontos.

## Instalar no celular
1. No navegador do celular, abra a versão mais recente:
   <https://github.com/onofre-matheus/piano/releases/latest> (título `PianoCoach build-<n>`).
2. Em **Assets**, baixe o arquivo `PianoCoach-build-<n>.apk`. Os itens "Source code" não são
   necessários.
3. Abra o arquivo baixado. O Android vai avisar que o app não vem da Play Store; isso é esperado.
   Na primeira vez, ele também pede para permitir a instalação de apps vindos do navegador (ou
   do gerenciador de arquivos): permita e toque em **Instalar**.
4. Para atualizar, repita com uma versão mais nova: atualizar é instalar por cima, não precisa
   desinstalar. A tela do app mostra `Versão instalada: build-<n>`.

O APK de um pull request fica na aba **Actions**, na execução do PR, como artifact
`PianoCoach-build-<n>` (um `.zip` com o APK; é preciso estar logado no GitHub).

## Instalar no Brasil (verificação de desenvolvedor)
Desde 30/09/2026, aparelhos Android certificados no Brasil bloqueiam apps de desenvolvedores não
verificados. Há dois caminhos; nenhum deles é o "certo", cada um tem os seus custos:

- **Fluxo avançado do Android**, no próprio celular: Opções do desenvolvedor → permitir apps de
  desenvolvedores não verificados → reiniciar o celular → esperar 24 horas → confirmar.
- **Conta gratuita de distribuição limitada** no Android Developer Console, em que o
  desenvolvedor registra o app.

Referência: <https://developer.android.com/developer-verification>

## Desenvolvimento
Requer JDK 17 ou mais novo. A lógica não precisa de Android SDK:

```sh
./gradlew :core:test          # testes do núcleo (Kotlin/JVM puro)
./gradlew -p buildSrc test    # testes da lógica de build (sem INTERNET, assinatura fixa)
```

Sem Android SDK, o módulo `:app` é ignorado (com um aviso no log). O APK é gerado e assinado no
CI (`.github/workflows/ci.yml`). O CI também gera o APK debug (versão de teste, com um teclado
virtual na tela Testar o piano), só para conferir que compila; ele não é publicado.

Documentos: regras em `CLAUDE.md`, plano em `docs/PLANO.md`, backlog em `docs/BACKLOG.md`,
decisões em `docs/decisoes/` e telas em `ux/telas.md`.
