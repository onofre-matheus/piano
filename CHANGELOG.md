# Changelog

## [não lançado]
- O app reconhece o piano pelo cabo USB: a tela Início mostra `Piano conectado: <nome>`, avisa quando o piano é desconectado (para conferir o cabo) e reconecta sozinho quando ele volta, sem reiniciar o app.
- Tela Testar o piano, aberta pelo Início: mostra os últimos 50 eventos que chegam do piano (nota tocada com a força, nota solta, pedal de sustentação e outros controles), o mais recente em cima. Existe também no app baixado das Releases.
- Na tela Início, a frase "Em breve, ele vai ouvir o seu piano pelo cabo USB." deu lugar a um texto sobre o que o app já faz.
- Versão de teste (APK debug, não publicado): teclado virtual de uma oitava e pedal na tela Testar o piano, para testar sem o piano. O CI gera esse APK só para conferir que compila e que o teclado virtual não vai para o APK das Releases.
- Núcleo: leitura dos bytes MIDI (running status, SysEx, mensagens de tempo real como o *active sensing*), nomes das notas (`C4 (dó)`), escolha do aparelho e estado da conexão, com testes.
- O app declara que precisa de MIDI (`android.software.midi`); nenhuma permissão nova.
- Decisão `docs/decisoes/0002-ouvir-o-piano.md`.
- Plano do produto, backlog e agentes.
- Projeto Gradle (wrapper 9.9.3) com os módulos `:core` (Kotlin/JVM puro) e `:app` (Android, Compose).
- Tela “olá”: confirma que o app está instalado e funcionando, mostra a versão instalada (`build-<n>`) e o endereço para buscar atualizações.
- O build falha se o manifest mesclado de qualquer variante declarar `android.permission.INTERNET`; nenhum APK sai sem essa verificação.
- Backup automático do Android desligado (local-first); o backup será a exportação em JSON.
- CI no GitHub Actions: testes, APK de release, artifact nos PRs e Release `PianoCoach build-<n>` a cada push na `main`, com instruções de instalação em pt-BR; `versionCode` = número do build.
- APK de release assinado com uma chave fixa (secrets do repositório), para que cada build atualize o anterior sem desinstalar; o build confere a impressão do certificado.
- Documentação: `README.md` (com a instalação no Brasil e a verificação de desenvolvedor), `ux/telas.md` e a decisão `docs/decisoes/0001-arquitetura.md`.
