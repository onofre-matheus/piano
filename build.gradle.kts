// Só os plugins Kotlin ficam aqui. O plugin Android (AGP) é declarado apenas em
// app/build.gradle.kts, para que builds sem Android SDK nunca precisem resolvê-lo.
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
