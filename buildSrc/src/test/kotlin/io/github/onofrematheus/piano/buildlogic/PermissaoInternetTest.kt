package io.github.onofrematheus.piano.buildlogic

import kotlin.test.Test
import kotlin.test.assertEquals

class PermissaoInternetTest {

    private fun manifesto(conteudo: String) = """
        <?xml version="1.0" encoding="utf-8"?>
        <manifest xmlns:android="http://schemas.android.com/apk/res/android"
            package="io.github.onofrematheus.piano">
            $conteudo
            <application android:label="PianoCoach" />
        </manifest>
    """.trimIndent()

    @Test
    fun `manifest sem permissoes passa`() {
        assertEquals(emptyList(), declaracoesDeInternet(manifesto("")))
    }

    @Test
    fun `uses-permission de INTERNET e detectada`() {
        val xml = manifesto("""<uses-permission android:name="android.permission.INTERNET" />""")
        assertEquals(listOf("uses-permission"), declaracoesDeInternet(xml))
    }

    @Test
    fun `uses-permission-sdk-23 de INTERNET e detectada`() {
        val xml = manifesto("""<uses-permission-sdk-23 android:name="android.permission.INTERNET" />""")
        assertEquals(listOf("uses-permission-sdk-23"), declaracoesDeInternet(xml))
    }

    @Test
    fun `permissoes parecidas nao confundem`() {
        val xml = manifesto(
            """
            <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
            <uses-permission android:name="android.permission.INTERNET_EXTRA" />
            <uses-permission android:name="io.github.onofrematheus.piano.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" />
            <permission android:name="android.permission.INTERNET" />
            """,
        )
        assertEquals(emptyList(), declaracoesDeInternet(xml))
    }

    @Test
    fun `detecta mesmo com outro prefixo para o namespace do Android`() {
        val xml = """
            <manifest xmlns:a="http://schemas.android.com/apk/res/android">
                <uses-permission a:name="android.permission.INTERNET" />
            </manifest>
        """.trimIndent()
        assertEquals(listOf("uses-permission"), declaracoesDeInternet(xml))
    }
}
