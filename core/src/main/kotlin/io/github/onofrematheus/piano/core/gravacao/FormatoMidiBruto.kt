package io.github.onofrematheus.piano.core.gravacao

import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.EstadoDoLeitorMidi
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Os bytes não são uma gravação que esta versão do app saiba ler. A mensagem diz por quê, em pt-BR. */
class GravacaoInvalidaException(mensagem: String, causa: Throwable? = null) : IllegalArgumentException(mensagem, causa)

/**
 * O formato binário dos eventos brutos de uma execução ([GravacaoMidi]), guardado no banco
 * (docs/decisoes/0005-execucoes-salvas.md). Tudo vai comprimido com gzip; por dentro, versão 1:
 *
 * ```
 * "PCMB"                    assinatura (PianoCoach MIDI bruto), 4 bytes ASCII
 * versão                    1 byte (1)
 * estado inicial do leitor  status em vigor (1 byte; 0 = nenhum), sinais (1 byte: bit 0 mensagem
 *                           começada, bit 1 tem primeiro dado, bit 2 dentro de SysEx), primeiro
 *                           dado (1 byte), dados a descartar (1 byte) e, com a mensagem começada,
 *                           o instante dela (varint com sinal, ns desde o início da execução)
 * blocos perdidos           varint
 * quantidade de blocos      varint
 * cada bloco                delta do instante (varint com sinal, ns desde o bloco anterior; o
 *                           primeiro, desde o início da execução), tamanho (varint, 1 a 65536) e
 *                           os bytes
 * ```
 *
 * Varint: 7 bits por byte, do menos significativo ao mais, com o bit 8 dizendo "tem mais" (LEB128).
 * Com sinal: *zigzag* antes (0, -1, 1, -2… viram 0, 1, 2, 3…). Nada pode vir depois do último bloco.
 *
 * Uma versão nova do formato ganha um número novo; o app continua lendo as antigas.
 */
object FormatoMidiBruto {

    /** A versão que [codificar] escreve. */
    const val VERSAO = 1

    /** Tamanho máximo de um bloco. Um `onSend` do Android traz no máximo cerca de 1 KiB. */
    const val MAXIMO_DE_BYTES_POR_BLOCO = 65_536

    /**
     * Tamanho máximo da gravação descomprimida: 1,5 MiB. [codificar] recusa o que passar disso, e
     * [decodificar] não descomprime além disso (um gzip corrompido ou forjado não esgota a memória).
     *
     * O teto existe para que **toda gravação aceita volte do banco**: comprimida, ela fica sempre
     * abaixo de 1,8 MB (no pior caso, incomprimível, o gzip aumenta cerca de 0,03%: 5 bytes a cada
     * ~16 KiB), e o Android só devolve linhas de até cerca de 2 MB (a `CursorWindow`). No pior caso medido (300 blocos por
     * segundo, irregulares: meio-pedal contínuo e notas), cada minuto ocupa cerca de 138 KB
     * descomprimido, então cabem cerca de 11 minutos: a parte C limita a execução a 10
     * (docs/decisoes/0005-execucoes-salvas.md).
     */
    const val MAXIMO_DE_BYTES_DESCOMPRIMIDOS = 1_536 * 1_024

    private val ASSINATURA = byteArrayOf('P'.code.toByte(), 'C'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte())

    private const val MENSAGEM_COMECADA = 1
    private const val TEM_PRIMEIRO_DADO = 2
    private const val DENTRO_DE_SYSEX = 4

    /** Status em vigor, sinais, primeiro dado e dados a descartar: um byte cada. */
    private const val BYTES_FIXOS_DO_ESTADO = 4

    /** Os bytes (já comprimidos) da [gravacao]. */
    fun codificar(gravacao: GravacaoMidi): ByteArray {
        val corpo = ByteArrayOutputStream()
        corpo.write(ASSINATURA)
        corpo.write(VERSAO)
        escreverEstado(corpo, gravacao.estadoInicial)
        escreverVarint(corpo, gravacao.blocosPerdidos)
        escreverVarint(corpo, gravacao.blocos.size.toLong())
        var anterior = 0L
        for (bloco in gravacao.blocos) {
            require(bloco.bytes.size <= MAXIMO_DE_BYTES_POR_BLOCO) {
                "Bloco com ${bloco.bytes.size} bytes; o máximo é $MAXIMO_DE_BYTES_POR_BLOCO"
            }
            escreverVarint(corpo, zigzag(Math.subtractExact(bloco.instanteNs, anterior)))
            escreverVarint(corpo, bloco.bytes.size.toLong())
            corpo.write(bloco.bytes)
            anterior = bloco.instanteNs
        }
        require(corpo.size() <= MAXIMO_DE_BYTES_DESCOMPRIMIDOS) {
            "Gravação com ${corpo.size()} bytes descomprimidos; o máximo é $MAXIMO_DE_BYTES_DESCOMPRIMIDOS"
        }
        val comprimido = ByteArrayOutputStream()
        GZIPOutputStream(comprimido).use { corpo.writeTo(it) }
        return comprimido.toByteArray()
    }

    /**
     * O tamanho da [gravacao] descomprimida, em bytes, sem comprimir nada: o que [codificar] compara
     * com [MAXIMO_DE_BYTES_DESCOMPRIMIDOS]. O [GravadorMidi] faz a mesma conta bloco a bloco
     * ([GravadorMidi.bytesDescomprimidos]), para a execução parar antes do teto.
     */
    fun tamanhoDescomprimido(gravacao: GravacaoMidi): Long {
        var tamanho = tamanhoDoCabecalho(gravacao.estadoInicial, gravacao.blocosPerdidos, gravacao.blocos.size.toLong())
        var anterior = 0L
        for (bloco in gravacao.blocos) {
            tamanho += tamanhoDoBloco(bloco.instanteNs - anterior, bloco.bytes.size)
            anterior = bloco.instanteNs
        }
        return tamanho
    }

    /** Bytes de tudo o que vem antes dos blocos: assinatura, versão, estado inicial, perdidos e quantidade. */
    internal fun tamanhoDoCabecalho(estadoInicial: EstadoDoLeitorMidi, blocosPerdidos: Long, quantidadeDeBlocos: Long): Long =
        ASSINATURA.size + 1L + BYTES_FIXOS_DO_ESTADO +
            (estadoInicial.inicioDaMensagemNs?.let { tamanhoDoVarint(zigzag(it)) } ?: 0) +
            tamanhoDoVarint(blocosPerdidos) + tamanhoDoVarint(quantidadeDeBlocos)

    /** Bytes de um bloco com [tamanho] bytes, [deltaNs] depois do anterior: delta, tamanho e os bytes. */
    internal fun tamanhoDoBloco(deltaNs: Long, tamanho: Int): Long =
        tamanhoDoVarint(zigzag(deltaNs)) + tamanhoDoVarint(tamanho.toLong()) + tamanho.toLong()

    /** A gravação guardada em [bytes]; [GravacaoInvalidaException] se eles não forem uma. */
    fun decodificar(bytes: ByteArray): GravacaoMidi {
        val leitura = Leitura(descomprimir(bytes))
        try {
            val assinatura = leitura.bytes(ASSINATURA.size)
            if (!assinatura.contentEquals(ASSINATURA)) {
                throw GravacaoInvalidaException("Gravação inválida: assinatura PCMB ausente")
            }
            val versao = leitura.byte()
            if (versao != VERSAO) {
                throw GravacaoInvalidaException("Gravação na versão $versao do formato; esta versão do app lê só a $VERSAO")
            }
            val estadoInicial = lerEstado(leitura)
            val perdidos = leitura.varint()
            val quantidade = leitura.varint()
            if (quantidade < 0) throw GravacaoInvalidaException("Gravação inválida: quantidade de blocos negativa")
            val blocos = ArrayList<BlocoMidi>(minOf(quantidade, 4096L).toInt())
            var instante = 0L
            for (i in 0 until quantidade) {
                instante = Math.addExact(instante, desfazerZigzag(leitura.varint()))
                val tamanho = leitura.varint()
                if (tamanho !in 1L..MAXIMO_DE_BYTES_POR_BLOCO.toLong()) {
                    throw GravacaoInvalidaException("Gravação inválida: bloco ${i + 1} com $tamanho bytes")
                }
                blocos += BlocoMidi(leitura.bytes(tamanho.toInt()), instante)
            }
            if (!leitura.terminou) {
                throw GravacaoInvalidaException("Gravação inválida: ${leitura.restantes} bytes depois do último bloco")
            }
            return GravacaoMidi(estadoInicial, blocos, perdidos)
        } catch (e: GravacaoInvalidaException) {
            throw e
        } catch (e: IllegalArgumentException) {
            throw GravacaoInvalidaException("Gravação inválida: ${e.message}", e)
        } catch (e: ArithmeticException) {
            throw GravacaoInvalidaException("Gravação inválida: instante fora do intervalo", e)
        }
    }

    /** Descomprime [bytes] até [MAXIMO_DE_BYTES_DESCOMPRIMIDOS]; além disso, a gravação é recusada. */
    private fun descomprimir(bytes: ByteArray): ByteArray {
        val corpo = ByteArrayOutputStream()
        try {
            GZIPInputStream(bytes.inputStream()).use { entrada ->
                val trecho = ByteArray(8192)
                while (true) {
                    val lidos = entrada.read(trecho)
                    if (lidos < 0) break
                    if (corpo.size() + lidos > MAXIMO_DE_BYTES_DESCOMPRIMIDOS) {
                        throw GravacaoInvalidaException(
                            "Gravação inválida: passa de $MAXIMO_DE_BYTES_DESCOMPRIMIDOS bytes descomprimida",
                        )
                    }
                    corpo.write(trecho, 0, lidos)
                }
            }
        } catch (e: IOException) {
            throw GravacaoInvalidaException("Gravação inválida: não é um gzip íntegro (${e.message})", e)
        }
        return corpo.toByteArray()
    }

    private fun escreverEstado(saida: ByteArrayOutputStream, estado: EstadoDoLeitorMidi) {
        saida.write(estado.statusEmVigor ?: 0)
        var sinais = 0
        if (estado.inicioDaMensagemNs != null) sinais = sinais or MENSAGEM_COMECADA
        if (estado.primeiroDado != null) sinais = sinais or TEM_PRIMEIRO_DADO
        if (estado.dentroDeSysEx) sinais = sinais or DENTRO_DE_SYSEX
        saida.write(sinais)
        saida.write(estado.primeiroDado ?: 0)
        saida.write(estado.dadosADescartar)
        estado.inicioDaMensagemNs?.let { escreverVarint(saida, zigzag(it)) }
    }

    private fun lerEstado(leitura: Leitura): EstadoDoLeitorMidi {
        val status = leitura.byte()
        val sinais = leitura.byte()
        val primeiroDado = leitura.byte()
        val dadosADescartar = leitura.byte()
        if (sinais and (MENSAGEM_COMECADA or TEM_PRIMEIRO_DADO or DENTRO_DE_SYSEX).inv() != 0) {
            throw GravacaoInvalidaException("Gravação inválida: sinais desconhecidos no estado inicial ($sinais)")
        }
        val inicioDaMensagem = if (sinais and MENSAGEM_COMECADA != 0) desfazerZigzag(leitura.varint()) else null
        return EstadoDoLeitorMidi(
            statusEmVigor = if (status == 0) null else status,
            inicioDaMensagemNs = inicioDaMensagem,
            primeiroDado = if (sinais and TEM_PRIMEIRO_DADO != 0) primeiroDado else null,
            dadosADescartar = dadosADescartar,
            dentroDeSysEx = sinais and DENTRO_DE_SYSEX != 0,
        )
    }

    private fun escreverVarint(saida: ByteArrayOutputStream, valor: Long) {
        var resto = valor
        while (resto and 0x7FL.inv() != 0L) {
            saida.write(((resto and 0x7F) or 0x80).toInt())
            resto = resto ushr 7
        }
        saida.write(resto.toInt())
    }

    /** Quantos bytes [escreverVarint] usa para [valor]. */
    private fun tamanhoDoVarint(valor: Long): Int {
        var bytes = 1
        var resto = valor
        while (resto and 0x7FL.inv() != 0L) {
            bytes++
            resto = resto ushr 7
        }
        return bytes
    }

    private fun zigzag(valor: Long): Long = (valor shl 1) xor (valor shr 63)

    private fun desfazerZigzag(valor: Long): Long = (valor ushr 1) xor -(valor and 1)

    /** Lê o corpo já descomprimido, do começo ao fim. */
    private class Leitura(private val corpo: ByteArray) {
        private var posicao = 0

        val terminou: Boolean get() = posicao == corpo.size
        val restantes: Int get() = corpo.size - posicao

        fun byte(): Int {
            if (posicao >= corpo.size) throw GravacaoInvalidaException("Gravação inválida: terminou antes do fim")
            return corpo[posicao++].toInt() and 0xFF
        }

        fun bytes(quantidade: Int): ByteArray {
            if (quantidade > restantes) throw GravacaoInvalidaException("Gravação inválida: terminou antes do fim")
            return corpo.copyOfRange(posicao, posicao + quantidade).also { posicao += quantidade }
        }

        /** Varint sem sinal de até 64 bits (no máximo 10 bytes). */
        fun varint(): Long {
            var valor = 0L
            var deslocamento = 0
            while (true) {
                val b = byte()
                if (deslocamento == 63 && b > 1) throw GravacaoInvalidaException("Gravação inválida: número grande demais")
                valor = valor or ((b and 0x7F).toLong() shl deslocamento)
                if (b and 0x80 == 0) return valor
                deslocamento += 7
            }
        }
    }
}
