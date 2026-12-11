package io.github.onofrematheus.piano.core.midi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
}
