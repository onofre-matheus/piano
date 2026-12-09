import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// O CI passa -PversionCode=<número do build>; sem a propriedade, vale 1.
val numeroDoBuild: Int = providers.gradleProperty("versionCode").orNull.let { valor ->
    if (valor == null) {
        1
    } else {
        valor.toIntOrNull()?.takeIf { it in 1..2_100_000_000 }
            ?: throw GradleException(
                "A propriedade versionCode deve ser um inteiro entre 1 e 2100000000; recebido: \"$valor\".",
            )
    }
}

android {
    namespace = "io.github.onofrematheus.piano"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.onofrematheus.piano"
        minSdk = 26
        targetSdk = 37
        versionCode = numeroDoBuild
        // Mesmo formato de nomeDaVersao() em :core e do nome das Releases do CI.
        versionName = "build-$numeroDoBuild"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
}
