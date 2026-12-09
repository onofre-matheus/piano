// Lógica de build testável sem Android SDK: depende só da API do Gradle.
// Testes: ./gradlew -p buildSrc test
plugins {
    `embedded-kotlin`
}

dependencies {
    implementation(gradleApi())
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
