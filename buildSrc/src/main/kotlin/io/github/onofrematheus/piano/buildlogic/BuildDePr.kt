package io.github.onofrematheus.piano.buildlogic

import org.gradle.api.GradleException

/** Nome da propriedade do Gradle que o CI passa nos builds de pull request. */
const val PROPRIEDADE_BUILD_DE_PR = "buildDePr"

/**
 * Lê a propriedade [PROPRIEDADE_BUILD_DE_PR]: `true` só nos builds de pull request do CI, que
 * geram o APK "PianoCoach (PR)" (ver docs/decisoes/0003-apk-de-pr-como-pre-lancamento.md).
 * Ausente vale `false`; qualquer valor além de `true` e `false` é erro, para que um erro de
 * digitação no CI não gere em silêncio um APK que substituiria o app normal.
 */
fun lerBuildDePr(valor: String?): Boolean = when (valor) {
    null, "false" -> false
    "true" -> true
    else -> throw GradleException(
        "A propriedade $PROPRIEDADE_BUILD_DE_PR deve ser true ou false; recebido: \"$valor\".",
    )
}
