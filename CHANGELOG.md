# Changelog

## [não lançado]
- Notas da Release: o pedido de permissão do Android aparece só na primeira instalação.
- Plano do produto, backlog e agentes.
- Projeto Gradle (wrapper 9.9.3) com os módulos `:core` (Kotlin/JVM puro) e `:app` (Android, Compose).
- Tela “olá”: confirma que o app está instalado e funcionando, mostra a versão instalada (`build-<n>`) e o endereço para buscar atualizações.
- O build falha se o manifest mesclado de qualquer variante declarar `android.permission.INTERNET`; nenhum APK sai sem essa verificação.
- Backup automático do Android desligado (local-first); o backup será a exportação em JSON.
- CI no GitHub Actions: testes, APK de release, artifact nos PRs e Release `PianoCoach build-<n>` a cada push na `main`, com instruções de instalação em pt-BR; `versionCode` = número do build.
- APK de release assinado com uma chave fixa (secrets do repositório), para que cada build atualize o anterior sem desinstalar; o build confere a impressão do certificado.
- Documentação: `README.md` (com a instalação no Brasil e a verificação de desenvolvedor), `ux/telas.md` e a decisão `docs/decisoes/0001-arquitetura.md`.
