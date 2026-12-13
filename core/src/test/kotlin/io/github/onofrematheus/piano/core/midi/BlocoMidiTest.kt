package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.MidiEvent.Controle
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaDesligada
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaLigada
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame

class BlocoMidiTest {

    private fun ler(bytes: ByteArray, instanteNs: Long): List<MidiEvent> {
        val eventos = mutableListOf<MidiEvent>()
        LeitorMidi { eventos += it }.ler(bytes, 0, bytes.size, instanteNs)
        return eventos
    }

    @Test
    fun `bytes do evento tem o status completo`() {
        assertContentEquals(byteArrayOf(0x90.toByte(), 60, 100), bytesDoEvento(NotaLigada(60, 100, 0, 1)))
        assertContentEquals(byteArrayOf(0x8F.toByte(), 21, 0), bytesDoEvento(NotaDesligada(21, 0, 15, 1)))
        assertContentEquals(byteArrayOf(0xB3.toByte(), 64, 127), bytesDoEvento(Controle(64, 127, 3, 1)))
    }

    @Test
    fun `todo evento volta igual pelo leitor`() {
        val eventos = buildList {
            for (canal in 0..15) {
                for (nota in listOf(0, 21, 60, 108, 127)) {
                    for (velocidade in listOf(1, 64, 127)) add(NotaLigada(nota, velocidade, canal, 42))
                    for (velocidade in listOf(0, 1, 64, 127)) add(NotaDesligada(nota, velocidade, canal, 42))
                }
                for (numero in listOf(0, 64, 66, 67, 127)) {
                    for (valor in listOf(0, 1, 63, 64, 127)) add(Controle(numero, valor, canal, 42))
                }
            }
        }
        for (evento in eventos) {
            assertEquals(listOf(evento), ler(bytesDoEvento(evento), 42), "evento $evento")
        }
    }

    @Test
    fun `bloco compara pelo conteudo e recusa bloco vazio`() {
        val a = BlocoMidi(byteArrayOf(0x90.toByte(), 60, 100), 5)
        assertEquals(a, BlocoMidi(byteArrayOf(0x90.toByte(), 60, 100), 5))
        assertEquals(a.hashCode(), BlocoMidi(byteArrayOf(0x90.toByte(), 60, 100), 5).hashCode())
        assertNotEquals(a, BlocoMidi(byteArrayOf(0x90.toByte(), 60, 101), 5))
        assertNotEquals(a, BlocoMidi(byteArrayOf(0x90.toByte(), 60, 100), 6))
        assertEquals(BlocoMidi(a.bytes, -995), a.deslocado(-1_000))
        assertEquals("BlocoMidi(90 3C 64 @ 5 ns)", a.toString())
        assertFailsWith<IllegalArgumentException> { BlocoMidi(ByteArray(0), 0) }
    }

    @Test
    fun `receptor copia o trecho, le os eventos e guarda o estado de antes`() {
        val eventos = mutableListOf<MidiEvent>()
        val receptor = ReceptorMidi { eventos += it }
        val buffer = byteArrayOf(0x11, 0x90.toByte(), 60, 100, 0x22)

        val primeiro = receptor.receber(buffer, 1, 3, 1_000, sequencia = 7)
        buffer[2] = 61 // o Android reaproveita o buffer do onSend
        val segundo = receptor.receber(byteArrayOf(62, 0), 0, 2, 2_000, sequencia = 8)

        assertEquals(BlocoRecebido(7, BlocoMidi(byteArrayOf(0x90.toByte(), 60, 100), 1_000), EstadoDoLeitorMidi.INICIAL), primeiro)
        assertEquals(BlocoRecebido(8, BlocoMidi(byteArrayOf(62, 0), 2_000), EstadoDoLeitorMidi(statusEmVigor = 0x90)), segundo)
        assertNotSame(buffer, primeiro.bloco.bytes)
        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaDesligada(62, 0, 0, 2_000)), eventos)
    }
}
