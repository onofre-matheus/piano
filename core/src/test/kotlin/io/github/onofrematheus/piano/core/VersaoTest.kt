package io.github.onofrematheus.piano.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VersaoTest {

    @Test
    fun `usa o formato das Releases do CI`() {
        assertEquals("build-1", nomeDaVersao(1))
        assertEquals("build-42", nomeDaVersao(42))
    }

    @Test
    fun `rejeita numero de build zero ou negativo`() {
        assertFailsWith<IllegalArgumentException> { nomeDaVersao(0) }
        assertFailsWith<IllegalArgumentException> { nomeDaVersao(-3) }
    }
}
