package io.github.onofrematheus.piano.core.gravacao

import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.EstadoDoLeitorMidi
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FormatoMidiBrutoTest {

    private fun bloco(instanteNs: Long, vararg bytes: Int) = BlocoMidi(ByteArray(bytes.size) { bytes[it].toByte() }, instanteNs)

    private fun idaEVolta(gravacao: GravacaoMidi): GravacaoMidi = FormatoMidiBruto.decodificar(FormatoMidiBruto.codificar(gravacao))

    private fun gzip(corpo: ByteArray): ByteArray =
        ByteArrayOutputStream().also { saida -> GZIPOutputStream(saida).use { it.write(corpo) } }.toByteArray()

    private fun corpo(vararg bytes: Int) = ByteArray(bytes.size) { bytes[it].toByte() }

    private fun erro(bytes: ByteArray): String =
        assertFailsWith<GravacaoInvalidaException> { FormatoMidiBruto.decodificar(bytes) }.message.orEmpty()

    @Test
    fun `ida e volta de blocos com instantes negativos, fora de ordem e grandes`() {
        val gravacao = GravacaoMidi(
            estadoInicial = EstadoDoLeitorMidi(statusEmVigor = 0x90),
            blocos = listOf(
                bloco(-3_000_000, 0xFE), // chegou antes do início da execução
                bloco(0, 60, 100),
                bloco(250_000_000, 60, 0, 0xFE),
                bloco(249_999_000, 0xF0, 0x43, 0x10, 0x4C, 0xF7), // instante menor que o do anterior
                bloco(3_600_000_000_000, 0xE0, 0x00, 0x40), // uma hora depois
                BlocoMidi(ByteArray(FormatoMidiBruto.MAXIMO_DE_BYTES_POR_BLOCO) { (it % 128).toByte() }, 3_600_000_000_001),
            ),
            blocosPerdidos = 3,
        )
        assertEquals(gravacao, idaEVolta(gravacao))
    }

    @Test
    fun `ida e volta do estado inicial com mensagem comecada antes do inicio`() {
        for (estado in listOf(
            EstadoDoLeitorMidi.INICIAL,
            EstadoDoLeitorMidi(statusEmVigor = 0xB0, inicioDaMensagemNs = -1_500_000),
            EstadoDoLeitorMidi(statusEmVigor = 0x90, inicioDaMensagemNs = -7, primeiroDado = 127),
            EstadoDoLeitorMidi(statusEmVigor = 0xEF, inicioDaMensagemNs = Long.MIN_VALUE, primeiroDado = 0),
            EstadoDoLeitorMidi(dentroDeSysEx = true),
            EstadoDoLeitorMidi(dadosADescartar = 2),
        )) {
            val gravacao = GravacaoMidi(estado, listOf(bloco(10, 0x7F)))
            assertEquals(gravacao, idaEVolta(gravacao), "estado $estado")
        }
    }

    @Test
    fun `gravacao vazia tem so o cabecalho`() {
        val vazia = GravacaoMidi(EstadoDoLeitorMidi.INICIAL, emptyList())
        val bytes = FormatoMidiBruto.codificar(vazia)
        assertEquals(vazia, FormatoMidiBruto.decodificar(bytes))
        // Assinatura, versão, estado (4 bytes), perdidos e quantidade.
        assertContentEquals(corpo('P'.code, 'C'.code, 'M'.code, 'B'.code, 1, 0, 0, 0, 0, 0, 0), GZIPInputStream(bytes.inputStream()).readBytes())
    }

    @Test
    fun `o corpo segue o formato descrito, com varint e zigzag`() {
        val gravacao = GravacaoMidi(
            EstadoDoLeitorMidi(statusEmVigor = 0x90, inicioDaMensagemNs = -1, primeiroDado = 60),
            listOf(bloco(300, 100), bloco(299, 0xFE)),
            blocosPerdidos = 128,
        )
        val corpo = GZIPInputStream(FormatoMidiBruto.codificar(gravacao).inputStream()).readBytes()
        assertContentEquals(
            corpo(
                'P'.code, 'C'.code, 'M'.code, 'B'.code, 1,
                0x90, 0b011, 60, 0, 1, // estado: sinais "mensagem começada" e "tem primeiro dado"; -1 em zigzag é 1
                0x80, 0x01, // 128 blocos perdidos
                2, // dois blocos
                0xD8, 0x04, 1, 100, // +300 ns em zigzag (600) e 1 byte
                1, 1, 0xFE, // -1 ns em zigzag (1) e 1 byte
            ),
            corpo,
        )
    }

    @Test
    fun `uma execucao tipica fica pequena`() {
        // 64 notas (ligada e solta) em 64 s, com active sensing a cada 300 ms.
        val blocos = buildList {
            for (i in 0 until 64) {
                add(bloco(i * 1_000_000_000L + 12_345, 0x90, 60 + i % 8, 70 + i % 5))
                add(bloco(i * 1_000_000_000L + 812_345, 0x90, 60 + i % 8, 0))
            }
            for (i in 0 until 213) add(bloco(i * 300_000_000L + 7, 0xFE))
        }.sortedBy { it.instanteNs }
        val bytes = FormatoMidiBruto.codificar(GravacaoMidi(EstadoDoLeitorMidi.INICIAL, blocos))
        assertTrue(bytes.size < 2_000, "a gravação ocupou ${bytes.size} bytes")
    }

    @Test
    fun `bytes que nao sao uma gravacao sao recusados com o motivo`() {
        assertTrue("gzip" in erro(corpo(1, 2, 3)))
        assertTrue("assinatura" in erro(gzip(corpo('P'.code, 'C'.code, 'M'.code, 'X'.code, 1, 0, 0, 0, 0, 0, 0))))
        assertEquals(
            "Gravação na versão 2 do formato; esta versão do app lê só a 1",
            erro(gzip(corpo('P'.code, 'C'.code, 'M'.code, 'B'.code, 2, 0, 0, 0, 0, 0, 0))),
        )
        val valida = GZIPInputStream(FormatoMidiBruto.codificar(GravacaoMidi(EstadoDoLeitorMidi.INICIAL, listOf(bloco(5, 0x90, 60, 1)))).inputStream()).readBytes()
        assertTrue("antes do fim" in erro(gzip(valida.copyOf(valida.size - 1))))
        assertTrue("depois do último bloco" in erro(gzip(valida + 0)))
        // Gzip cortado no meio.
        val comprimida = FormatoMidiBruto.codificar(GravacaoMidi(EstadoDoLeitorMidi.INICIAL, listOf(bloco(5, 0x90, 60, 1))))
        assertTrue("gzip" in erro(comprimida.copyOf(comprimida.size - 4)))
    }

    @Test
    fun `campos fora do permitido sao recusados`() {
        val cabecalho = corpo('P'.code, 'C'.code, 'M'.code, 'B'.code, 1)
        // Status em vigor 0xF0.
        assertTrue("Status em vigor" in erro(gzip(cabecalho + corpo(0xF0, 0, 0, 0, 0, 0))))
        // Sinal desconhecido.
        assertTrue("sinais desconhecidos" in erro(gzip(cabecalho + corpo(0, 8, 0, 0, 0, 0))))
        // Bloco com 0 bytes e com mais que o máximo.
        assertTrue("bloco 1 com 0 bytes" in erro(gzip(cabecalho + corpo(0, 0, 0, 0, 0, 1, 0, 0))))
        assertTrue("bloco 1 com 65537 bytes" in erro(gzip(cabecalho + corpo(0, 0, 0, 0, 0, 1, 0, 0x81, 0x80, 0x04))))
        // Varint com mais de 64 bits.
        assertTrue("grande demais" in erro(gzip(cabecalho + corpo(0, 0, 0, 0) + ByteArray(9) { 0xFF.toByte() } + corpo(0x02))))
        // Perdidos negativo (o bit de sinal ligado).
        assertTrue("perdidos negativo" in erro(gzip(cabecalho + corpo(0, 0, 0, 0) + ByteArray(9) { 0xFF.toByte() } + corpo(0x01, 0))))
    }

    @Test
    fun `gravacao grande demais e recusada nos dois sentidos`() {
        val maximo = FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS
        // Um gzip pequeno que se expande além do máximo: a leitura para antes de descomprimir tudo.
        val bomba = gzip(corpo('P'.code, 'C'.code, 'M'.code, 'B'.code, 1) + ByteArray(maximo))
        assertTrue(bomba.size < 20_000, "o gzip ocupou ${bomba.size} bytes")
        assertTrue("passa de $maximo bytes descomprimida" in erro(bomba))

        // Gravar só o que se consegue ler de volta.
        val blocoMaximo = ByteArray(FormatoMidiBruto.MAXIMO_DE_BYTES_POR_BLOCO) { 0x40 }
        val quantosCabem = maximo / (blocoMaximo.size + 4) // 4 bytes: delta e tamanho de cada bloco
        val noLimite = GravacaoMidi(EstadoDoLeitorMidi.INICIAL, List(quantosCabem) { BlocoMidi(blocoMaximo, it.toLong()) })
        assertEquals(quantosCabem, idaEVolta(noLimite).blocos.size)
        val demais = GravacaoMidi(EstadoDoLeitorMidi.INICIAL, List(quantosCabem + 1) { BlocoMidi(blocoMaximo, it.toLong()) })
        val recusa = assertFailsWith<IllegalArgumentException> { FormatoMidiBruto.codificar(demais) }
        assertTrue("o máximo é $maximo" in recusa.message.orEmpty())
    }
}
