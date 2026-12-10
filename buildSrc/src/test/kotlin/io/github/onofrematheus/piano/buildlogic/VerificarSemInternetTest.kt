package io.github.onofrematheus.piano.buildlogic

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import org.gradle.api.GradleException
import org.junit.jupiter.api.io.TempDir

class VerificarSemInternetTest {

    @TempDir
    lateinit var pasta: File

    private fun manifestoMesclado(permissoes: String): File =
        File(pasta, "AndroidManifest.xml").apply {
            writeText(
                """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    $permissoes
                    <application />
                </manifest>
                """.trimIndent(),
            )
        }

    @Test
    fun `passa quando o manifest nao pede internet`() {
        val arquivo = manifestoMesclado("""<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />""")
        exigirSemInternet("release", arquivo)
    }

    @Test
    fun `falha em pt-BR citando a variante, a permissao e o elemento`() {
        val arquivo = manifestoMesclado("""<uses-permission-sdk-23 android:name="android.permission.INTERNET" />""")
        val erro = assertFailsWith<GradleException> { exigirSemInternet("release", arquivo) }
        val mensagem = erro.message.orEmpty()
        assertContains(mensagem, "variante 'release'")
        assertContains(mensagem, "android.permission.INTERNET")
        assertContains(mensagem, "<uses-permission-sdk-23>")
        assertContains(mensagem, "local-first")
    }

    @Test
    fun `copia o manifest para a saida quando nao pede internet`() {
        val entrada = manifestoMesclado("""<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />""")
        val saida = File(pasta, "verificado/AndroidManifest.xml")
        verificarECopiar("debug", entrada, saida)
        assertEquals(entrada.readText(), saida.readText())
    }

    @Test
    fun `nao gera a saida quando o manifest pede internet`() {
        val entrada = manifestoMesclado("""<uses-permission android:name="android.permission.INTERNET" />""")
        val saida = File(pasta, "verificado/AndroidManifest.xml")
        assertFailsWith<GradleException> { verificarECopiar("debug", entrada, saida) }
        assertFalse(saida.exists())
    }
}
