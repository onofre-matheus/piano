import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        // Compila contra a API do JDK 17 mesmo quando o JDK local é mais novo.
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}

dependencies {
    // Só para ler os JSON de dados (exercícios e progression.json); não expõe tipos dela na API.
    implementation(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
