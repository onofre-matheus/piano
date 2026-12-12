package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.MidiEvent.Controle
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaDesligada
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaLigada
import io.github.onofrematheus.piano.core.teste.blocosDoPiano
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** O estado do [LeitorMidi] entre dois trechos, e um leitor que começa no meio do fluxo com ele. */
class EstadoDoLeitorMidiTest {

    private val recebidos = mutableListOf<MidiEvent>()
    private val leitor = LeitorMidi { recebidos += it }

    private fun ler(leitor: LeitorMidi, instanteNs: Long, vararg bytes: Int) {
        val trecho = ByteArray(bytes.size) { bytes[it].toByte() }
        leitor.ler(trecho, 0, trecho.size, instanteNs)
    }

    /** Um leitor novo, criado com o estado de [leitor] agora, e os eventos que ele entrega. */
    private fun continuacao(): Pair<LeitorMidi, MutableList<MidiEvent>> {
        val eventos = mutableListOf<MidiEvent>()
        return LeitorMidi(leitor.estado()) { eventos += it } to eventos
    }

    @Test
    fun `leitor novo e leitor so com running status nao alocam estado`() {
        assertSame(EstadoDoLeitorMidi.INICIAL, leitor.estado())
        ler(leitor, 1_000, 0x90, 60, 100)
        assertEquals(EstadoDoLeitorMidi(statusEmVigor = 0x90), leitor.estado())
        assertSame(leitor.estado(), leitor.estado())
    }

    @Test
    fun `estado so com running status nao aloca, nem com status acima de 127`() {
        // Um Int? no caminho encaixotaria o 0xB0 (176) a cada chamada: o cache do Integer vai até 127.
        val memoria = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        if (memoria == null || !memoria.isThreadAllocatedMemorySupported || !memoria.isThreadAllocatedMemoryEnabled) return
        ler(leitor, 1_000, 0xB0, 64, 127)
        val estado = leitor.estado()
        val thread = Thread.currentThread().id
        val antes = memoria.getThreadAllocatedBytes(thread)
        var iguais = 0
        for (i in 1..100_000) if (leitor.estado() === estado) iguais++
        val alocados = memoria.getThreadAllocatedBytes(thread) - antes
        assertEquals(100_000, iguais)
        assertTrue(alocados < 100_000, "estado() alocou $alocados bytes em 100 mil chamadas")
    }

    @Test
    fun `running status continua no leitor que comeca no meio`() {
        // O caso que importa: o piano mandou o 0x90 uma vez, antes de a execução começar.
        ler(leitor, 1_000, 0x90, 60, 100, 60, 0)
        val (seguinte, eventos) = continuacao()
        ler(seguinte, 2_000, 62, 90, 62, 0)

        assertEquals(listOf<MidiEvent>(NotaLigada(62, 90, 0, 2_000), NotaDesligada(62, 0, 0, 2_000)), eventos)

        // Sem o estado, o leitor novo descartaria tudo até o próximo status.
        val semEstado = mutableListOf<MidiEvent>()
        ler(LeitorMidi { semEstado += it }, 2_000, 62, 90, 62, 0)
        assertEquals(emptyList(), semEstado)
    }

    @Test
    fun `mensagem dividida continua com o instante do primeiro trecho`() {
        ler(leitor, 1_000, 0x90, 60)
        assertEquals(EstadoDoLeitorMidi(statusEmVigor = 0x90, inicioDaMensagemNs = 1_000, primeiroDado = 60), leitor.estado())
        val (seguinte, eventos) = continuacao()
        ler(seguinte, 2_000, 0xFE, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), eventos)
    }

    @Test
    fun `status sozinho no fim do trecho`() {
        ler(leitor, 1_000, 0xB0)
        assertEquals(EstadoDoLeitorMidi(statusEmVigor = 0xB0, inicioDaMensagemNs = 1_000), leitor.estado())
        val (seguinte, eventos) = continuacao()
        ler(seguinte, 2_000, 64, 127)

        assertEquals(listOf<MidiEvent>(Controle(64, 127, 0, 1_000)), eventos)
    }

    @Test
    fun `sysex e mensagem do sistema em andamento continuam descartados`() {
        ler(leitor, 1_000, 0xF0, 0x43, 0x10)
        assertEquals(EstadoDoLeitorMidi(dentroDeSysEx = true), leitor.estado())
        val (depoisDoSysEx, eventosDoSysEx) = continuacao()
        ler(depoisDoSysEx, 2_000, 0x4C, 0x00, 0xF7, 0x90, 60, 1)
        assertEquals(listOf<MidiEvent>(NotaLigada(60, 1, 0, 2_000)), eventosDoSysEx)

        ler(leitor, 3_000, 0xF2, 0x10)
        assertEquals(EstadoDoLeitorMidi(dadosADescartar = 1), leitor.estado())
        val (depoisDaPosicao, eventosDaPosicao) = continuacao()
        ler(depoisDaPosicao, 4_000, 0x20, 0x90, 61, 2)
        assertEquals(listOf<MidiEvent>(NotaLigada(61, 2, 0, 4_000)), eventosDaPosicao)
    }

    @Test
    fun `comecar em qualquer bloco da os mesmos eventos que ler tudo`() {
        val eventos = (0 until 40).flatMap { i ->
            val nota = 60 + i % 12
            val canal = if (i % 10 == 7) 1 else 0 // quase tudo no canal 1 dos manuais, em running status
            listOf(NotaLigada(nota, 40 + i, canal, i * 100_000_000L), NotaDesligada(nota, 0, canal, i * 100_000_000L + 80_000_000))
        } + Controle(64, 127, 0, 4_100_000_000) + NotaLigada(72, 70, 0, 4_200_000_000)
        val blocos = blocosDoPiano(eventos, dividir = setOf(3, 4, 11, 30, 80))

        // Lendo tudo: os eventos de cada bloco e o estado antes dele.
        val porBloco = mutableListOf<List<MidiEvent>>()
        val estados = mutableListOf<EstadoDoLeitorMidi>()
        val doBloco = mutableListOf<MidiEvent>()
        val inteiro = LeitorMidi { doBloco += it }
        for (bloco in blocos) {
            estados += inteiro.estado()
            doBloco.clear()
            inteiro.ler(bloco.bytes, 0, bloco.bytes.size, bloco.instanteNs)
            porBloco += doBloco.toList()
        }
        assertEquals(eventos, porBloco.flatten(), "os blocos do piano não reproduzem os eventos")

        for (inicio in blocos.indices) {
            val lidos = mutableListOf<MidiEvent>()
            val doMeio = LeitorMidi(estados[inicio]) { lidos += it }
            for (bloco in blocos.drop(inicio)) doMeio.ler(bloco.bytes, 0, bloco.bytes.size, bloco.instanteNs)
            assertEquals(porBloco.drop(inicio).flatten(), lidos, "começando no bloco $inicio")
        }
    }

    @Test
    fun `estados impossiveis sao recusados`() {
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(statusEmVigor = 0xF0) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(statusEmVigor = 0x7F) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(inicioDaMensagemNs = 1) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(statusEmVigor = 0x90, primeiroDado = 60) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(statusEmVigor = 0x90, dentroDeSysEx = true) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(statusEmVigor = 0x90, dadosADescartar = 1) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(dadosADescartar = 3) }
        assertFailsWith<IllegalArgumentException> { EstadoDoLeitorMidi(dadosADescartar = 1, dentroDeSysEx = true) }
        assertFailsWith<IllegalArgumentException> {
            EstadoDoLeitorMidi(statusEmVigor = 0xC0, inicioDaMensagemNs = 1, primeiroDado = 5)
        }
    }

    @Test
    fun `deslocar muda so o instante da mensagem comecada`() {
        val comMensagem = EstadoDoLeitorMidi(statusEmVigor = 0x90, inicioDaMensagemNs = 1_000, primeiroDado = 60)
        assertEquals(comMensagem.copy(inicioDaMensagemNs = -4_000), comMensagem.deslocado(-5_000))
        assertSame(EstadoDoLeitorMidi.INICIAL, EstadoDoLeitorMidi.INICIAL.deslocado(123))
    }
}
