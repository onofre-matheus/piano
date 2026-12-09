package io.github.onofrematheus.piano.buildlogic

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Falha o build se o manifest mesclado de uma variante pedir acesso à internet.
 * O registro por variante (com o manifest mesclado do AGP) fica em app/build.gradle.kts.
 */
@DisableCachingByDefault(because = "Verificação rápida que não produz arquivos.")
abstract class VerificarSemInternet : DefaultTask() {

    @get:Input
    abstract val variante: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifesto: RegularFileProperty

    init {
        group = "verification"
        description = "Falha se o manifest mesclado declarar a permissão $PERMISSAO_INTERNET."
    }

    @TaskAction
    fun verificar() = exigirSemInternet(variante.get(), manifesto.get().asFile)
}

/** Lança [GradleException], com explicação em pt-BR, se o [manifesto] da [variante] pedir internet. */
fun exigirSemInternet(variante: String, manifesto: File) {
    val declaracoes = declaracoesDeInternet(manifesto.readText())
    if (declaracoes.isNotEmpty()) {
        throw GradleException(
            "O manifest mesclado da variante '$variante' declara a permissão $PERMISSAO_INTERNET " +
                "(${declaracoes.joinToString { "<$it>" }}) em ${manifesto.path}. " +
                "O PianoCoach é local-first e não pode ter acesso à internet. " +
                "Provavelmente uma dependência nova trouxe essa permissão: remova a dependência " +
                "ou troque-a por outra que não use rede.",
        )
    }
}
