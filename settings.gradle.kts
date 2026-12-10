pluginManagement {
    repositories {
        // O Maven do Google só é consultado para artefatos Android/Google;
        // Kotlin, JUnit e afins vêm sempre do Maven Central.
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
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
}

rootProject.name = "PianoCoach"

include(":core")

// O :app só entra no build quando há Android SDK. Sem SDK (sessões de desenvolvimento
// sem Android), o núcleo continua testável com ./gradlew :core:test; o APK sai do CI.
fun androidSdkDisponivel(): Boolean {
    val doAmbiente = listOf("ANDROID_HOME", "ANDROID_SDK_ROOT")
        .mapNotNull { providers.environmentVariable(it).orNull?.takeIf(String::isNotBlank) }
    val localProperties = File(settingsDir, "local.properties")
    val doLocalProperties = if (localProperties.isFile) {
        java.util.Properties()
            .apply { localProperties.inputStream().use { load(it) } }
            .getProperty("sdk.dir")
            ?.takeIf(String::isNotBlank)
    } else {
        null
    }
    return (doAmbiente + listOfNotNull(doLocalProperties)).any { File(it).isDirectory }
}

if (androidSdkDisponivel()) {
    include(":app")
} else {
    logger.warn("Android SDK não encontrado: módulo :app ignorado; rode ./gradlew :core:test")
}
