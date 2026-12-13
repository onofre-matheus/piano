buildscript {
    // O AGP precisa estar no mesmo classpath que o plugin Kotlin (KGP) e o do Compose, que
    // ficam aqui na raiz: em classpaths separados, o KGP não enxerga as classes do AGP.
    // Ele só entra quando o :app está no build (há Android SDK; ver settings.gradle.kts),
    // para que builds sem SDK nunca precisem resolvê-lo no Maven do Google.
    if (findProject(":app") != null) {
        repositories {
            google {
                content {
                    includeGroupByRegex("com\\.android.*")
                    includeGroupByRegex("com\\.google.*")
                    includeGroupByRegex("androidx.*")
                }
            }
            mavenCentral()
        }
        dependencies {
            classpath(libs.android.gradle.plugin)
            // O KSP (que gera o código do Room) usa as classes do AGP e do Kotlin: fica no mesmo
            // classpath, e o :app o aplica sem versão, como o AGP.
            classpath(libs.ksp.gradle.plugin)
            // O plugin do Room configura o KSP para exportar o esquema do banco: fica junto dele.
            classpath(libs.androidx.room.gradle.plugin)
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
