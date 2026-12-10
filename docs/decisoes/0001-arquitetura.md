# 0001 — Arquitetura do projeto, build e entrega

- **Status:** aceita
- **Data:** 2026-12-09
- **Iteração:** 0 (T0.1 a T0.5)

## Contexto
- O PianoCoach é local-first: nunca pode pedir acesso à internet (CLAUDE.md, regra 1).
- Toda a lógica precisa de testes rápidos, rodando em qualquer máquina com JDK.
- As sessões de desenvolvimento não têm Android SDK nem acesso ao Maven do Google
  (`dl.google.com`), e não devem instalar o SDK. O Maven Central, o Gradle Plugin Portal e
  o download da distribuição do Gradle funcionam.
- O Matheus não usa computador: instala o APK pelo celular, a partir das Releases do GitHub,
  e cada build novo precisa atualizar o anterior sem desinstalar.
- O repositório é público.

## Decisão

### Módulos
- `:core` — Kotlin/JVM puro (bytecode 17), sem nenhuma dependência Android, com JUnit 5
  (`kotlin("test")` + `useJUnitPlatform()`). Toda regra de negócio fica aqui.
- `:app` — Android com Jetpack Compose e Material 3; só adapta (MIDI, áudio, persistência, UI)
  e depende de `:core`.
- `buildSrc` — lógica de build que depende só da API do Gradle (hoje, a verificação sem INTERNET),
  testável sem Android SDK com `./gradlew -p buildSrc test`.

### Build que funciona sem Android SDK
- O `settings.gradle.kts` sempre inclui `:core` e só inclui `:app` se houver Android SDK
  (`ANDROID_HOME`, `ANDROID_SDK_ROOT` ou `sdk.dir` em `local.properties` apontando para um
  diretório existente). Sem SDK, registra o aviso
  `Android SDK não encontrado: módulo :app ignorado; rode ./gradlew :core:test`.
- O `build.gradle.kts` da raiz declara os plugins Kotlin (`jvm` e `compose`) com `apply false` e
  põe o AGP (`com.android.tools.build:gradle`) no `buildscript` da raiz **só quando o `:app` está
  no build** (`findProject(":app") != null`). Assim, um build sem `:app` nunca precisa resolver o
  AGP (ele só existe no Maven do Google).
- O AGP precisa estar no **mesmo classpath** que o plugin Kotlin (KGP) e o do Compose. A primeira
  versão declarava o AGP só em `app/build.gradle.kts` (classpath filho) e o CI quebrou ao aplicar o
  plugin Android: o KGP, carregado na raiz, não enxergava as classes do AGP
  (`Could not generate a decorated class for type KotlinAndroidTarget`,
  `com/android/build/gradle/api/BaseVariant`).
- Por o AGP já estar no classpath da raiz, o `:app` aplica `id("com.android.application")` **sem
  versão**; com versão (`alias(...)`), o Gradle recusa por o plugin já estar no classpath com
  "versão desconhecida".
- O repositório `google()` é filtrado por grupo (`com.android.*`, `com.google.*`, `androidx.*`),
  então Kotlin, JUnit e afins vêm sempre do Maven Central.
- O CI chama tarefas `:app:` explicitamente: se o SDK sumir de lá, o build falha alto em vez
  de pular o app em silêncio.

### Versões
| Item | Versão |
|---|---|
| Gradle (wrapper, com `distributionSha256Sum`) | 9.9.3 |
| Android Gradle Plugin | 9.5.3, com o Kotlin embutido do AGP 9 (sem `org.jetbrains.kotlin.android`) |
| Kotlin e plugin do compilador Compose | 2.5.0 |
| Compose BOM (traz o Material 3) | 2026.12.00 |
| `androidx.activity:activity-compose` | 1.13.0 |
| compileSdk / targetSdk / minSdk | 37.1 / 37 / 26 (o Compose 1.13.x exige compilar contra a API 37.1) |
| JDK | 17 (bytecode 17) |

As versões ficam no catálogo `gradle/libs.versions.toml`. Não usamos *toolchains* do Gradle:
o provisionamento automático de JDK não funciona no ambiente de desenvolvimento; o alvo 17 é
fixado por `sourceCompatibility`/`targetCompatibility` e `jvmTarget`. No `:core`,
`-Xjdk-release=17` faz o compilador usar a API do JDK 17 mesmo com um JDK local mais novo.

### Sem INTERNET
- Para cada variante, a tarefa `verificarSemInternet<Variante>` lê o **manifest mesclado**
  (`SingleArtifact.MERGED_MANIFEST`, que já inclui os manifests das dependências) e falha, com
  mensagem em pt-BR, se encontrar `<uses-permission>` ou `<uses-permission-sdk-23>` de
  `android.permission.INTERNET`.
- Ela é registrada como **transformação** desse artefato (`variant.artifacts.use(...)
  .wiredWithFiles(...).toTransform(MERGED_MANIFEST)`): copia o manifest para a saída só se estiver
  tudo certo, e todo consumidor do manifest (recursos, empacotamento, `install`, `bundle`) passa a
  depender dela. Uma simples dependência do `assemble<Variante>` não bastava: `packageRelease` ou
  `installDebug` poderiam rodar sem a verificação, e a ligação por nome de tarefa poderia sumir em
  silêncio numa versão nova do AGP.
- Ela também roda no `check`, e o CI chama `:app:verificarSemInternetDebug` e
  `:app:verificarSemInternetRelease` pelo nome: se a tarefa deixar de existir, o build falha alto.
- A detecção e a tarefa ficam no `buildSrc`, com testes; só o registro, que usa a API do AGP,
  fica em `app/build.gradle.kts`.
- O `AndroidManifest.xml` do app não menciona INTERNET de forma alguma, nem com
  `tools:node="remove"`: se uma dependência trouxer a permissão, queremos saber e trocar a
  dependência, não esconder o pedido.
- O manifest declara `android:allowBackup="false"`: os dados não vão para o backup automático do
  Android na nuvem. O backup do aluno é a exportação e importação em JSON (Iteração 4), que ele
  controla. A transferência direta entre aparelhos na troca de celular (Android 12+) não passa
  pela nuvem e continua permitida.

### CI, Release e versão
- GitHub Actions (`.github/workflows/ci.yml`), em push na `main` e em PR para a `main`:
  testes do `buildSrc`, `:core:test`, as verificações de assinatura e sem INTERNET (chamadas pelo
  nome) e `:app:assembleRelease`.
- `versionCode` = número da execução do workflow (`github.run_number`, passado como
  `-PversionCode`; padrão 1 fora do CI). `versionName` = `build-<versionCode>`, o mesmo texto
  que a tela "olá" mostra (`nomeDaVersao()` em `:core`) e o da tag da Release. Os três lugares
  que usam o formato `build-<n>` têm comentários apontando uns para os outros.
- Em PR, o APK fica como artifact `PianoCoach-build-<n>`. Em push na `main`, um job separado
  cria a Release `build-<n>` com `PianoCoach-build-<n>.apk` (via `gh release create`). Se a Release
  já existir publicada e com o APK (reexecução do workflow), o job só registra um aviso e termina
  com sucesso; se ela estiver em rascunho ou sem o APK, o job falha pedindo para apagá-la antes de
  reexecutar (não tenta consertar).
- Permissões mínimas: `contents: read` no workflow; `contents: write` só no job da Release, que
  não executa o build e só roda em push na `main` (condição repetida no próprio job, como defesa
  em profundidade).
- Actions nos majors atuais (Node 24): `actions/checkout@v5`, `actions/setup-java@v5`,
  `gradle/actions/setup-gradle@v5`, `actions/upload-artifact@v5`, `actions/download-artifact@v5`.
  **Pendência:** fixar cada action pelo SHA do commit (e manter com Dependabot).

### Assinatura fixa
- Um keystore PKCS12, gerado uma única vez, fica nos secrets do repositório:
  `ASSINATURA_KEYSTORE_B64` (o arquivo em base64) e `ASSINATURA_SENHA` (a mesma senha para o
  keystore e para a chave). Alias fixo: `pianocoach`.
- O CI decodifica o keystore para `runner.temp` e passa o caminho (`ASSINATURA_KEYSTORE_ARQUIVO`)
  e a senha ao Gradle por variáveis de ambiente.
- A impressão SHA-256 do certificado (pública) fica versionada em `app/build.gradle.kts`:
  `2F:E1:5A:FE:0F:BE:8B:89:13:B8:69:33:03:B4:54:BB:86:C5:2B:13:A6:AE:E0:B6:D2:51:46:59:83:84:6C:34`.
  Ela é a do keystore gerado em 09/12/2026 e entregue ao Matheus. Para conferir um keystore:
  `keytool -list -v -storetype PKCS12 -keystore <arquivo.p12> -alias pianocoach` (linha `SHA256:`).
- A tarefa `verificarAssinaturaRelease` roda antes de compilar o release (pendurada no
  `preReleaseBuild`, e chamada pelo nome no CI) e aplica as regras de `AssinaturaFixa.kt`, no
  `buildSrc`, testadas com keystores descartáveis gerados durante o teste:
  - com keystore e senha, o certificado de `pianocoach` precisa ter a impressão versionada;
    senão, o build falha mostrando as duas impressões;
  - no CI (`CI=true`), se faltar algum secret, o build falha dizendo quais cadastrar;
  - fora do CI, sem as variáveis, o release sai sem assinatura.
  Em todos os casos, a razão é a mesma: um APK assinado com outra chave não atualizaria o app
  instalado.
- Como o repositório é público, nenhum keystore é versionado: o `.gitignore` cobre `*.jks`,
  `*.keystore`, `*.p12` e `*.pfx`.

## Consequências
- `./gradlew :core:test` e `./gradlew -p buildSrc test` rodam em qualquer máquina com JDK 17
  ou mais novo. O `:app` só é compilado no CI: erros de Android aparecem só lá.
- Toda dependência nova do app passa pela verificação sem INTERNET; se trouxer a permissão,
  o build quebra.
- PRs vindos de forks não recebem os secrets e, por isso, não geram APK. Hoje só o Matheus
  abre PRs, então tudo bem.
- Se o keystore se perder, nenhum build novo atualiza o app instalado: seria preciso
  desinstalar (perdendo os dados locais). O Matheus deve guardar uma cópia do keystore e da
  senha fora do repositório.
- PRs e a `main` compartilham o contador de execuções (`run_number`), então os números das
  Releases pulam os usados por PRs. Instalar o APK de um PR e depois uma Release mais antiga seria
  uma volta de versão, que o Android recusa: instale sempre o mais novo.
- **Nunca renomear nem recriar `.github/workflows/ci.yml`.** O GitHub identifica o workflow pelo
  arquivo: um workflow "novo" recomeça o `run_number` do 1, os APKs passariam a ter `versionCode`
  menor que o instalado e o Android recusaria a atualização. Se um dia for inevitável, some ao
  `versionCode` um deslocamento maior que o último número publicado.
