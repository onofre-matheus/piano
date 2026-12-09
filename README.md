# PianoCoach

App Android que escuta o piano digital pelo cabo USB (USB-MIDI) e funciona como um professor:
você lê a partitura no livro (começando pelo Hanon), toca, e o app avalia, dá uma dica por vez
e conduz a progressão em fases. Tudo fica no aparelho; o app não usa internet.

**Estado atual:** Iteração 0 (fundação). O app instala e mostra a versão; ouvir o piano vem na
próxima iteração.

## Instalar no celular
1. No celular, abra as [Releases](https://github.com/onofre-matheus/piano/releases) e escolha a
   mais recente (`build-<n>`).
2. Baixe o arquivo `PianoCoach-build-<n>.apk`.
3. Abra o arquivo baixado. Na primeira vez, o Android pede para permitir a instalação de apps
   vindos do navegador (ou do gerenciador de arquivos): permita e toque em **Instalar**.
4. Para atualizar, repita com uma Release mais nova: ela substitui a versão instalada sem
   desinstalar. A tela do app mostra `Versão instalada: build-<n>`.

O APK de um pull request fica na aba **Actions**, na execução do PR, como artifact
`PianoCoach-build-<n>` (um `.zip` com o APK; é preciso estar logado no GitHub).

## Desenvolvimento
Requer JDK 17 ou mais novo. A lógica não precisa de Android SDK:

```sh
./gradlew :core:test          # testes do núcleo (Kotlin/JVM puro)
./gradlew -p buildSrc test    # testes da lógica de build (verificação sem INTERNET)
```

Sem Android SDK, o módulo `:app` é ignorado (com um aviso no log). O APK é gerado e assinado no
CI (`.github/workflows/ci.yml`).

Documentos: regras em `CLAUDE.md`, plano em `docs/PLANO.md`, backlog em `docs/BACKLOG.md`,
decisões em `docs/decisoes/` e telas em `ux/telas.md`.
