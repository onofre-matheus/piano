import com.android.build.api.artifact.SingleArtifact
import io.github.onofrematheus.piano.buildlogic.PROPRIEDADE_BUILD_DE_PR
import io.github.onofrematheus.piano.buildlogic.VerificarSemInternet
import io.github.onofrematheus.piano.buildlogic.exigirAssinaturaFixa
import io.github.onofrematheus.piano.buildlogic.lerBuildDePr
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // Sem versão: o AGP, o KSP e o plugin do Room já estão no classpath da raiz (ver o
    // build.gradle.kts da raiz).
    id("com.android.application")
    id("com.google.devtools.ksp")
    id("androidx.room")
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

// O CI passa -PbuildDePr=true só nos builds de pull request: o APK de release sai como um app à
// parte, "PianoCoach (PR)", com o id terminado em .pr, para ser instalado ao lado do app normal
// sem substituí-lo (ver docs/decisoes/0003-apk-de-pr-como-pre-lancamento.md). Sem a propriedade,
// vale false.
val buildDePr: Boolean = lerBuildDePr(providers.gradleProperty(PROPRIEDADE_BUILD_DE_PR).orNull)

// Assinatura fixa: no CI, o keystore (secret ASSINATURA_KEYSTORE_B64) é decodificado para um
// arquivo temporário, e o caminho e a senha chegam por variáveis de ambiente.
val assinaturaKeystore: File? = providers.environmentVariable("ASSINATURA_KEYSTORE_ARQUIVO").orNull
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?.takeIf { it.isFile }
val assinaturaSenha: String? = providers.environmentVariable("ASSINATURA_SENHA").orNull?.takeIf { it.isNotBlank() }
val assinaturaAlias = "pianocoach"
// Impressão SHA-256 (pública) do certificado da chave fixa. Se o keystore recebido não bater,
// o build de release falha: um APK assinado com outra chave não atualizaria o app instalado.
val assinaturaCertificadoSha256 = "2F:E1:5A:FE:0F:BE:8B:89:13:B8:69:33:03:B4:54:BB:86:C5:2B:13:A6:AE:E0:B6:D2:51:46:59:83:84:6C:34"

android {
    namespace = "io.github.onofrematheus.piano"
    // 37.1: as bibliotecas do Compose 1.13.x exigem compilar contra a API 37.1 ou mais nova.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.onofrematheus.piano"
        minSdk = 26
        targetSdk = 37
        versionCode = numeroDoBuild
        // Formato build-<n>, o mesmo de nomeDaVersao() (core/.../Versao.kt) e da tag, do título e
        // do nome do APK das Releases (.github/workflows/ci.yml): mude os três juntos.
        versionName = "build-$numeroDoBuild"
    }

    signingConfigs {
        if (assinaturaKeystore != null && assinaturaSenha != null) {
            create("release") {
                storeFile = assinaturaKeystore
                storePassword = assinaturaSenha
                keyAlias = assinaturaAlias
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
            if (buildDePr) {
                // Mesmo código e mesma chave do release; só o id e o nome mudam.
                applicationIdSuffix = ".pr"
            }
        }
        getByName("debug") {
            // A versão de teste (com o teclado virtual) também fica ao lado do app normal, com o
            // nome "PianoCoach (teste)" (app/src/debug/res/values/strings.xml).
            applicationIdSuffix = ".debug"
        }
    }

    if (buildDePr) {
        // O nome "PianoCoach (PR)" sobrepõe o app_name de src/main, como um recurso do release.
        sourceSets.getByName("release").res.directories.add("src/pr/res")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // As telas nos testes do Robolectric precisam dos recursos (strings.xml).
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Room: o plugin exporta o esquema de cada versão do banco para app/schemas/, versionado no git. É a
// base das migrações futuras; o CI falha se o esquema gerado não for o versionado
// (docs/decisoes/0005-execucoes-salvas.md).
room {
    schemaDirectory(layout.projectDirectory.dir("schemas").asFile.path)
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

// Confere a assinatura fixa antes de compilar o release: o certificado precisa ser o esperado e,
// no CI, os secrets são obrigatórios (regras em buildSrc, AssinaturaFixa.kt). O CI também a chama
// pelo nome, para falhar alto se o gancho no preReleaseBuild deixar de existir.
val verificarAssinaturaRelease = tasks.register("verificarAssinaturaRelease") {
    group = "verification"
    description = "Confere a assinatura fixa do APK de release; no CI, exige os secrets."
    val noCi = providers.environmentVariable("CI").orNull == "true"
    val keystore = assinaturaKeystore
    val senha = assinaturaSenha
    val alias = assinaturaAlias
    val esperado = assinaturaCertificadoSha256
    doLast { exigirAssinaturaFixa(noCi, keystore, senha, alias, esperado) }
}
tasks.named { it == "preReleaseBuild" }.configureEach { dependsOn(verificarAssinaturaRelease) }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // O Room de verdade, com banco em memória, na JVM (Robolectric), e as telas. O Robolectric baixa
    // o android-all do Maven Central na primeira execução.
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    // As telas das fases no Robolectric (Início → Preparação → Tocando → Relatório).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
