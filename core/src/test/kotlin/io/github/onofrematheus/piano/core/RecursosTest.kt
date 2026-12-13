package io.github.onofrematheus.piano.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RecursosTest {

    @Test
    fun `os dados do core estao no classpath, em UTF-8`() {
        assertTrue("\"titulo\": \"Hanon nº 1\"" in Recursos.lerTexto(Recursos.HANON_01))
        assertTrue("\"Reconhecimento\"" in Recursos.lerTexto(Recursos.PROGRESSAO))
    }

    @Test
    fun `recurso que nao existe da erro com o caminho`() {
        val erro = assertFailsWith<IllegalArgumentException> { Recursos.lerTexto("pianocoach/hanon-99.json") }

        assertEquals("Recurso não encontrado no :core: pianocoach/hanon-99.json", erro.message)
    }
}
