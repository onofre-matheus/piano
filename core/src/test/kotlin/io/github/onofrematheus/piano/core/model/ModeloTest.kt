package io.github.onofrematheus.piano.core.model

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModeloTest {

    @Test
    fun `maos de cada escolha`() {
        assertTrue(Mao.DIREITA in Maos.DIREITA)
        assertFalse(Mao.ESQUERDA in Maos.DIREITA)
        assertTrue(Mao.ESQUERDA in Maos.ESQUERDA)
        assertFalse(Mao.DIREITA in Maos.ESQUERDA)
        assertTrue(Mao.DIREITA in Maos.JUNTAS && Mao.ESQUERDA in Maos.JUNTAS)
    }

    @Test
    fun `nota esperada recusa valores sem sentido`() {
        fun nota(tempo: Double = 0.0, altura: Int = 60, dedo: Int? = 1, duracao: Double = 1.0, grupo: Int = 1) =
            NotaEsperada(tempo, altura, Mao.DIREITA, dedo, duracao, grupo)

        nota(dedo = null) // sem dedo é permitido
        assertFailsWith<IllegalArgumentException> { nota(tempo = -1.0) }
        assertFailsWith<IllegalArgumentException> { nota(altura = 128) }
        assertFailsWith<IllegalArgumentException> { nota(dedo = 0) }
        assertFailsWith<IllegalArgumentException> { nota(dedo = 6) }
        assertFailsWith<IllegalArgumentException> { nota(duracao = 0.0) }
        assertFailsWith<IllegalArgumentException> { nota(grupo = 0) }
    }
}
