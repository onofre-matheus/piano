# Changelog

## [não lançado]
- Plano do produto, backlog e agentes.
- Projeto Gradle (wrapper 9.9.3) com os módulos `:core` (Kotlin/JVM puro) e `:app` (Android, Compose).
- Tela “olá”: confirma que o app está instalado e mostra a versão instalada (`build-<n>`).
- O build falha se o manifest mesclado de qualquer variante declarar `android.permission.INTERNET`.
- CI no GitHub Actions: testes, APK de release, artifact nos PRs e Release `build-<n>` a cada push na `main`; `versionCode` = número do build.
- APK de release assinado com uma chave fixa (secrets do repositório), para que cada build atualize o anterior sem desinstalar.
- Documentação: `README.md`, `ux/telas.md` e a decisão `docs/decisoes/0001-arquitetura.md`.
