package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.MidiEvent.Controle
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaDesligada
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaLigada
import kotlin.test.Test
import kotlin.test.assertEquals

class LeitorMidiTest {

    private val recebidos = mutableListOf<MidiEvent>()
    private val leitor = LeitorMidi { recebidos += it }

    /** Lê um trecho inteiro, como se tivesse chegado no instante [instanteNs]. */
    private fun ler(instanteNs: Long, vararg bytes: Int) {
        val trecho = ByteArray(bytes.size) { bytes[it].toByte() }
        leitor.ler(trecho, 0, trecho.size, instanteNs)
    }

    @Test
    fun `nota ligada, nota desligada e controle, com canal e instante`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 0x80, 60, 64)
        ler(3_000, 0xB0, 64, 127)
        ler(4_000, 0x9F, 21, 1) // canal 16 dos manuais

        assertEquals(
            listOf<MidiEvent>(
                NotaLigada(nota = 60, velocidade = 100, canal = 0, instanteNs = 1_000),
                NotaDesligada(nota = 60, velocidade = 64, canal = 0, instanteNs = 2_000),
                Controle(numero = 64, valor = 127, canal = 0, instanteNs = 3_000),
                NotaLigada(nota = 21, velocidade = 1, canal = 15, instanteNs = 4_000),
            ),
            recebidos,
        )
    }

    @Test
    fun `nota ligada com velocidade 0 vira nota desligada`() {
        ler(1_000, 0x91, 62, 0)

        assertEquals(listOf<MidiEvent>(NotaDesligada(nota = 62, velocidade = 0, canal = 1, instanteNs = 1_000)), recebidos)
    }

    @Test
    fun `running status repete o ultimo status de canal`() {
        // Prática comum dos pianos: um único 0x90 e depois só pares de dados,
        // soltando as teclas com velocidade 0.
        ler(1_000, 0x90, 60, 80, 64, 90)
        ler(2_000, 60, 0)
        ler(3_000, 64, 0)

        assertEquals(
            listOf<MidiEvent>(
                NotaLigada(60, 80, 0, 1_000),
                NotaLigada(64, 90, 0, 1_000),
                NotaDesligada(60, 0, 0, 2_000),
                NotaDesligada(64, 0, 0, 3_000),
            ),
            recebidos,
        )
    }

    @Test
    fun `running status de controle, como o pedal com meio-pedal`() {
        ler(1_000, 0xB0, 64, 10, 64, 70, 64, 127)

        assertEquals(
            listOf<MidiEvent>(Controle(64, 10, 0, 1_000), Controle(64, 70, 0, 1_000), Controle(64, 127, 0, 1_000)),
            recebidos,
        )
    }

    @Test
    fun `varias mensagens no mesmo trecho`() {
        ler(5_000, 0x90, 60, 100, 0x80, 60, 40, 0xB0, 64, 0, 0x90, 67, 50)

        assertEquals(
            listOf<MidiEvent>(
                NotaLigada(60, 100, 0, 5_000),
                NotaDesligada(60, 40, 0, 5_000),
                Controle(64, 0, 0, 5_000),
                NotaLigada(67, 50, 0, 5_000),
            ),
            recebidos,
        )
    }

    @Test
    fun `mensagem dividida entre dois trechos leva o instante do primeiro`() {
        ler(1_000, 0x90, 60)
        assertEquals(emptyList<MidiEvent>(), recebidos)
        ler(1_300, 100)

        ler(2_000, 0x80)
        ler(2_100, 60)
        ler(2_200, 0)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaDesligada(60, 0, 0, 2_000)), recebidos)
    }

    @Test
    fun `mensagem em running status dividida entre trechos comeca no primeiro byte de dados`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 62)
        ler(2_500, 90)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaLigada(62, 90, 0, 2_000)), recebidos)
    }

    @Test
    fun `active sensing e clock sao ignorados, mesmo no meio de uma mensagem`() {
        ler(1_000, 0xFE)
        ler(1_100, 0x90, 0xFE, 60, 0xF8, 100)
        ler(1_200, 0xFE, 0xFA, 0xFC, 0xFF)
        ler(1_300, 62, 0xFE, 90) // o running status sobrevive aos bytes de tempo real

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_100), NotaLigada(62, 90, 0, 1_300)), recebidos)
    }

    @Test
    fun `byte de tempo real entre trechos de uma mensagem dividida nao a desfaz`() {
        ler(1_000, 0x90, 60)
        ler(1_100, 0xFE)
        ler(1_200, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), recebidos)
    }

    @Test
    fun `sysex e ignorado sem desalinhar o resto`() {
        // Identidade do aparelho (resposta típica a um pedido de identificação).
        ler(1_000, 0xF0, 0x7E, 0x10, 0x06, 0x02, 0x41, 0x2B, 0x02, 0xF7, 0x90, 60, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), recebidos)
    }

    @Test
    fun `sysex dividido entre trechos e com bytes de tempo real no meio`() {
        ler(1_000, 0xF0, 0x41, 0x10)
        ler(1_100, 0x42, 0xFE, 0x12, 0x40)
        ler(1_200, 0x00, 0x7F, 0xF7)
        ler(1_300, 0x90, 60, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_300)), recebidos)
    }

    @Test
    fun `sysex cancela o running status`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 0xF0, 0x7E, 0xF7)
        ler(3_000, 62, 100) // dados sem status: descartados

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), recebidos)
    }

    @Test
    fun `status no meio de um sysex o encerra`() {
        ler(1_000, 0xF0, 0x41, 0x10, 0x90, 60, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), recebidos)
    }

    @Test
    fun `mensagens comuns do sistema sao ignoradas com os seus dados e cancelam o running status`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 0xF2, 0x10, 0x20) // posição na música: 2 bytes de dados
        ler(2_100, 0xF1, 0x35) // quarter frame: 1 byte
        ler(2_200, 0xF3, 0x05) // seleção de música: 1 byte
        ler(2_300, 0xF6) // tune request: nenhum
        ler(2_400, 62, 100) // sem running status: descartado
        ler(3_000, 0x90, 64, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaLigada(64, 100, 0, 3_000)), recebidos)
    }

    @Test
    fun `dados de mensagem comum do sistema divididos entre trechos sao descartados`() {
        ler(1_000, 0xF2, 0x10)
        ler(1_100, 0x20, 0x90, 60, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_100)), recebidos)
    }

    @Test
    fun `mensagens comuns do sistema indefinidas F4 e F5 cancelam o running status`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 0xF4)
        ler(2_100, 62, 100) // descartado
        ler(3_000, 0x90, 64, 100)
        ler(4_000, 0xF5)
        ler(4_100, 65, 100) // descartado

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaLigada(64, 100, 0, 3_000)), recebidos)
    }

    @Test
    fun `F7 solto, sem sysex aberto, cancela o running status`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 0xF7)
        ler(3_000, 62, 100) // descartado

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), recebidos)
    }

    @Test
    fun `tempo real indefinido F9 e FD nao cancela o running status nem interrompe a mensagem`() {
        ler(1_000, 0x90, 60, 100)
        ler(2_000, 0xF9)
        ler(3_000, 62, 0xFD, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaLigada(62, 100, 0, 3_000)), recebidos)
    }

    @Test
    fun `sysex sem F7 descarta os dados seguintes ate o proximo status`() {
        ler(1_000, 0xF0, 1, 2, 3)
        ler(2_000, 0xFE, 4, 5) // ainda dentro do sysex, com active sensing no meio
        ler(3_000, 62, 100) // ainda dentro do sysex: descartados
        ler(4_000, 0x80, 60, 0) // um status encerra o sysex

        assertEquals(listOf<MidiEvent>(NotaDesligada(60, 0, 0, 4_000)), recebidos)
    }

    @Test
    fun `byte de dados sem status e ignorado`() {
        ler(1_000, 60, 100, 0x7F)
        ler(2_000, 0x90, 60, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 2_000)), recebidos)
    }

    @Test
    fun `status novo no meio de uma mensagem abandona a incompleta`() {
        ler(1_000, 0x90, 60, 0x80, 60, 0)

        assertEquals(listOf<MidiEvent>(NotaDesligada(60, 0, 0, 1_000)), recebidos)
    }

    @Test
    fun `mensagens de canal sem uso sao descartadas sem desalinhar as seguintes`() {
        ler(1_000, 0xC0, 5, 0x90, 60, 100) // troca de timbre: 1 byte de dados
        ler(2_000, 0xD0, 40, 41) // pressão do canal em running status: 2 mensagens de 1 byte
        ler(3_000, 0xE0, 0x00, 0x40, 0xA0, 60, 30) // pitch bend e aftertouch polifônico: 2 bytes
        ler(4_000, 0x90, 62, 90)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000), NotaLigada(62, 90, 0, 4_000)), recebidos)
    }

    @Test
    fun `respeita o inicio e a quantidade do trecho`() {
        val trecho = byteArrayOf(0x90.toByte(), 1, 2, 0x90.toByte(), 60, 100, 0x80.toByte())
        leitor.ler(trecho, 3, 3, 7_000)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 7_000)), recebidos)
    }

    @Test
    fun `cada leitor tem o seu proprio estado`() {
        val outros = mutableListOf<MidiEvent>()
        val outroLeitor = LeitorMidi { outros += it }

        ler(1_000, 0x90, 60)
        outroLeitor.ler(byteArrayOf(100), 0, 1, 1_100) // dado sem status para o outro leitor
        ler(1_200, 100)

        assertEquals(listOf<MidiEvent>(NotaLigada(60, 100, 0, 1_000)), recebidos)
        assertEquals(emptyList<MidiEvent>(), outros)
    }
}
