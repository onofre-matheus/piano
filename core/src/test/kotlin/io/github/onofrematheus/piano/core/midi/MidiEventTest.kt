package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.MidiEvent.Controle
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaDesligada
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaLigada
import kotlin.test.Test
import kotlin.test.assertFailsWith

class MidiEventTest {

    @Test
    fun `aceita os extremos validos`() {
        NotaLigada(nota = 0, velocidade = 1, canal = 0, instanteNs = 0)
        NotaLigada(nota = 127, velocidade = 127, canal = 15, instanteNs = Long.MAX_VALUE)
        NotaDesligada(nota = 127, velocidade = 0, canal = 15, instanteNs = 0)
        Controle(numero = 0, valor = 0, canal = 0, instanteNs = 0)
        Controle(numero = 127, valor = 127, canal = 15, instanteNs = 0)
    }

    @Test
    fun `rejeita valores fora do protocolo`() {
        assertFailsWith<IllegalArgumentException> { NotaLigada(128, 64, 0, 0) }
        assertFailsWith<IllegalArgumentException> { NotaLigada(-1, 64, 0, 0) }
        assertFailsWith<IllegalArgumentException> { NotaLigada(60, 0, 0, 0) } // é nota desligada
        assertFailsWith<IllegalArgumentException> { NotaLigada(60, 128, 0, 0) }
        assertFailsWith<IllegalArgumentException> { NotaDesligada(60, -1, 0, 0) }
        assertFailsWith<IllegalArgumentException> { NotaDesligada(60, 0, 16, 0) }
        assertFailsWith<IllegalArgumentException> { Controle(128, 0, 0, 0) }
        assertFailsWith<IllegalArgumentException> { Controle(64, 128, 0, 0) }
        assertFailsWith<IllegalArgumentException> { Controle(64, 0, -1, 0) }
    }
}
