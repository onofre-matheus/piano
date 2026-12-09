import com.android.build.api.artifact.SingleArtifact
import io.github.onofrematheus.piano.buildlogic.VerificarSemInternet
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // Sem versão: o AGP já está no classpath da raiz (ver build.gradle.kts da raiz).
    id("com.android.application")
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

// Assinatura fixa: no CI, o keystore (secret ASSINATURA_KEYSTORE_B64) é decodificado para um
// arquivo temporário, e o caminho e a senha chegam por variáveis de ambiente.
val assinaturaKeystore: File? = providers.environmentVariable("ASSINATURA_KEYSTORE_ARQUIVO").orNull
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?.takeIf { it.isFile }
val assinaturaSenha: String? = providers.environmentVariable("ASSINATURA_SENHA").orNull?.takeIf { it.isNotBlank() }
val secretsDeAssinaturaFaltando: List<String> = buildList {
    if (assinaturaKeystore == null) add("ASSINATURA_KEYSTORE_B64")
    if (assinaturaSenha == null) add("ASSINATURA_SENHA")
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

    signingConfigs {
        if (secretsDeAssinaturaFaltando.isEmpty()) {
            create("release") {
                storeFile = assinaturaKeystore
                storePassword = assinaturaSenha
                keyAlias = "pianocoach"
                keyPassword = assinaturaSenha
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            // Fora do CI e sem as variáveis, o release sai sem assinatura.
            signingConfig = signingConfigs.findByName("release")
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

// Local-first: cada variante verifica o manifest mesclado (com o das dependências) e falha se
// aparecer android.permission.INTERNET. A verificação é uma transformação do manifest mesclado:
// tudo o que o consome (recursos, empacotamento, install, bundle) depende dela, então nenhum APK
// sai sem passar por aqui. Também roda no check, e o CI a chama pelo nome.
androidComponents {
    onVariants { variant ->
        val sufixo = variant.name.replaceFirstChar { it.uppercase() }
        val verificar = tasks.register<VerificarSemInternet>("verificarSemInternet$sufixo") {
            variante.set(variant.name)
        }
        variant.artifacts.use(verificar)
            .wiredWithFiles(VerificarSemInternet::manifesto, VerificarSemInternet::manifestoVerificado)
            .toTransform(SingleArtifact.MERGED_MANIFEST)
        tasks.named("check") { dependsOn(verificar) }
    }
}

// No CI, um APK assinado com outra chave não atualizaria o app instalado: sem os secrets, falha.
val verificarAssinaturaRelease = tasks.register("verificarAssinaturaRelease") {
    group = "verification"
    description = "No CI, exige a assinatura fixa do APK de release."
    val noCi = providers.environmentVariable("CI").orNull == "true"
    val faltando = secretsDeAssinaturaFaltando
    doLast {
        if (noCi && faltando.isNotEmpty()) {
            throw GradleException(
                "Assinatura fixa ausente no CI: falta ${faltando.joinToString(" e ")}. " +
                    "Cadastre os secrets do repositório ASSINATURA_KEYSTORE_B64 (keystore PKCS12 em base64, " +
                    "alias pianocoach) e ASSINATURA_SENHA em Settings > Secrets and variables > Actions. " +
                    "Sem a chave fixa, o APK sairia com outra assinatura e não atualizaria o app já instalado.",
            )
        }
    }
}
tasks.named { it == "assembleRelease" }.configureEach { dependsOn(verificarAssinaturaRelease) }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
}
