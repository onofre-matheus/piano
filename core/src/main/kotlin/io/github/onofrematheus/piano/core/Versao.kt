package io.github.onofrematheus.piano.core

/**
 * Nome da versão instalada, no mesmo formato das Releases do CI: `build-<n>`,
 * onde `n` é o número do build (o `versionCode` do APK).
 *
 * O formato `build-<n>` aparece em três lugares; mude os três juntos: aqui, no `versionName` de
 * `app/build.gradle.kts` e na tag, no título e no nome do APK em `.github/workflows/ci.yml`.
 */
fun nomeDaVersao(numeroDoBuild: Int): String {
    require(numeroDoBuild >= 1) { "O número do build deve ser positivo; recebido: $numeroDoBuild" }
    return "build-$numeroDoBuild"
}
