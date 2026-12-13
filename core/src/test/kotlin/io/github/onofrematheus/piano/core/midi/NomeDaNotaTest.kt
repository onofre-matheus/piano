package io.github.onofrematheus.piano.core.midi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NomeDaNotaTest {

    @Test
    fun `MIDI 60 e o C4, o do central`() {
        assertEquals("C4", nomeCientifico(60))
        assertEquals("C4 (dó)", nomeDaNota(60))
    }

    @Test
    fun `sustenidos usam o sinal #`() {
        assertEquals("F#3 (fá#)", nomeDaNota(54))
        assertEquals("C#4 (dó#)", nomeDaNota(61))
        assertEquals("A#4 (lá#)", nomeDaNota(70))
    }

    @Test
    fun `uma oitava inteira a partir do C4`() {
        assertEquals(
            listOf(
                "C4 (dó)", "C#4 (dó#)", "D4 (ré)", "D#4 (ré#)", "E4 (mi)", "F4 (fá)",
                "F#4 (fá#)", "G4 (sol)", "G#4 (sol#)", "A4 (lá)", "A#4 (lá#)", "B4 (si)", "C5 (dó)",
            ),
            (60..72).map(::nomeDaNota),
        )
    }

    @Test
    fun `a oitava muda no do`() {
        assertEquals("B3", nomeCientifico(59))
        assertEquals("C4", nomeCientifico(60))
        assertEquals("A4", nomeCientifico(69)) // lá de 440 Hz
    }

    @Test
    fun `extremos do MIDI e do piano de 88 teclas`() {
        assertEquals("C-1 (dó)", nomeDaNota(0))
        assertEquals("G9 (sol)", nomeDaNota(127))
        assertEquals("A0 (lá)", nomeDaNota(21)) // tecla mais grave do piano
        assertEquals("C8 (dó)", nomeDaNota(108)) // tecla mais aguda do piano
    }

    @Test
    fun `rejeita notas fora do MIDI`() {
        assertFailsWith<IllegalArgumentException> { nomeDaNota(-1) }
        assertFailsWith<IllegalArgumentException> { nomeDaNota(128) }
        assertFailsWith<IllegalArgumentException> { nomeCientifico(128) }
    }

    @Test
    fun `le o nome cientifico de volta para a nota MIDI`() {
        assertEquals(60, notaDoNomeCientifico("C4"))
        assertEquals(54, notaDoNomeCientifico("F#3"))
        assertEquals(91, notaDoNomeCientifico("G6"))
        assertEquals(0, notaDoNomeCientifico("C-1"))
        assertEquals(127, notaDoNomeCientifico("G9"))
    }

    @Test
    fun `ler o nome e o inverso de escrever, em todo o MIDI`() {
        for (nota in 0..127) assertEquals(nota, notaDoNomeCientifico(nomeCientifico(nota)))
    }

    @Test
    fun `nome fora do formato ou fora do MIDI da erro com o nome recebido`() {
        for (nome in listOf("", "c4", "H4", "C", "4", "Db4", "C 4", "C#", "C123456789012")) {
            val erro = assertFailsWith<IllegalArgumentException> { notaDoNomeCientifico(nome) }
            assertTrue("\"$nome\"" in erro.message.orEmpty(), erro.message)
        }
        assertFailsWith<IllegalArgumentException> { notaDoNomeCientifico("G#9") } // 128
        assertFailsWith<IllegalArgumentException> { notaDoNomeCientifico("B-2") }
    }
}
