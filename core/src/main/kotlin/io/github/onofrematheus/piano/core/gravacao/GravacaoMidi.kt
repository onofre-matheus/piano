package io.github.onofrematheus.piano.core.gravacao

import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EstadoDoLeitorMidi
import io.github.onofrematheus.piano.core.midi.LeitorMidi
import io.github.onofrematheus.piano.core.midi.MidiEvent

/**
 * Os eventos MIDI brutos de uma execução (regra 5 do CLAUDE.md): os blocos de bytes como chegaram
 * do piano, para recalcular a avaliação quando o algoritmo melhorar
 * (docs/decisoes/0005-execucoes-salvas.md). É o que [FormatoMidiBruto] guarda.
 *
 * - [estadoInicial]: o estado do leitor da porta antes do primeiro bloco, com o instante da mensagem
 *   começada (se houver) contado a partir do início da execução.
 * - [blocos]: em ordem de chegada, com os instantes **contados a partir do início da execução**
 *   (o instante absoluto do `System.nanoTime()` não vale fora daquele boot do celular). Um bloco que
 *   chegou um pouco antes do início tem instante negativo.
 * - [blocosPerdidos]: quantos blocos a fonte publicou durante a execução e não chegaram à gravação
 *   (o buffer da fonte estava cheio). Zero numa gravação completa.
 */
data class GravacaoMidi(
    val estadoInicial: EstadoDoLeitorMidi,
    val blocos: List<BlocoMidi>,
    val blocosPerdidos: Long = 0,
) {
    init {
        require(blocosPerdidos >= 0) { "Total de blocos perdidos negativo: $blocosPerdidos" }
    }
}

/**
 * Lê de novo a [gravacao] com um [LeitorMidi] e devolve os eventos, com os instantes somados a
 * [inicioNs] (o início da execução; com 0, contados a partir dele). Com o mesmo [inicioNs] da
 * gravação, os eventos são iguais aos que o [GravadorMidi] entregou durante a execução.
 */
fun reproduzir(gravacao: GravacaoMidi, inicioNs: Long = 0): List<MidiEvent> {
    val eventos = mutableListOf<MidiEvent>()
    val leitor = LeitorMidi(gravacao.estadoInicial.deslocado(inicioNs)) { eventos += it }
    for (bloco in gravacao.blocos) {
        leitor.ler(bloco.bytes, 0, bloco.bytes.size, bloco.instanteNs + inicioNs)
    }
    return eventos
}

/**
 * Grava uma execução a partir dos [BlocoRecebido] de **uma** fonte, e entrega os eventos de cada
 * bloco para a avaliação ao vivo.
 *
 * Os eventos vêm do leitor da própria gravação, criado com o estado que a porta tinha antes do
 * primeiro bloco: o que se avalia é exatamente o que se grava, e [reproduzir] dá os mesmos eventos
 * depois. Assim, recalcular uma execução com o mesmo algoritmo dá o mesmo resultado.
 *
 * [inicioNs] é o instante do início da execução (domínio de `System.nanoTime()`), a origem dos
 * instantes guardados. Uma instância por execução, chamada sempre pela mesma thread.
 */
class GravadorMidi(private val inicioNs: Long) {

    private val blocos = mutableListOf<BlocoMidi>()
    private var estadoInicial: EstadoDoLeitorMidi? = null
    private var leitor: LeitorMidi? = null
    private var ultimaSequencia: Long? = null
    private var concluido = false
    private val eventosDoBloco = mutableListOf<MidiEvent>()

    /**
     * Blocos que a fonte publicou e não chegaram até aqui, contados pelos buracos em
     * [BlocoRecebido.sequencia]. Um bloco com sequência que não avança (fora de ordem, de outra
     * conexão) é gravado e não conta como perda.
     */
    var blocosPerdidos: Long = 0
        private set

    /** Quantos blocos já foram gravados. */
    val quantidadeDeBlocos: Int get() = blocos.size

    /** Bytes dos blocos gravados no formato, sem o cabeçalho, e o instante (relativo) do último. */
    private var bytesDosBlocos = 0L
    private var instanteDoUltimoNs = 0L

    /**
     * O tamanho que a gravação teria agora, descomprimida, no [FormatoMidiBruto] (a mesma conta de
     * [FormatoMidiBruto.tamanhoDescomprimido]). A gravação acima de
     * [FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS] não é salva: quem grava encerra a execução
     * antes disso (docs/decisoes/0005-execucoes-salvas.md).
     */
    val bytesDescomprimidos: Long
        get() = FormatoMidiBruto.tamanhoDoCabecalho(
            estadoInicial ?: EstadoDoLeitorMidi.INICIAL,
            blocosPerdidos,
            blocos.size.toLong(),
        ) + bytesDosBlocos

    /**
     * Grava o bloco e devolve os eventos lidos dele (com os instantes absolutos do bloco), na ordem.
     * Depois de [concluir], é erro.
     */
    fun receber(recebido: BlocoRecebido): List<MidiEvent> {
        check(!concluido) { "A gravação já foi concluída" }
        val anterior = ultimaSequencia
        if (anterior != null && recebido.sequencia > anterior + 1) {
            blocosPerdidos += recebido.sequencia - anterior - 1
        }
        if (anterior == null || recebido.sequencia > anterior) ultimaSequencia = recebido.sequencia

        val leitorDaGravacao = leitor ?: LeitorMidi(recebido.estadoAntes) { eventosDoBloco += it }.also {
            leitor = it
            estadoInicial = recebido.estadoAntes.deslocado(-inicioNs)
        }
        val bloco = recebido.bloco
        val gravado = bloco.deslocado(-inicioNs)
        blocos += gravado
        bytesDosBlocos += FormatoMidiBruto.tamanhoDoBloco(gravado.instanteNs - instanteDoUltimoNs, gravado.bytes.size)
        instanteDoUltimoNs = gravado.instanteNs
        eventosDoBloco.clear()
        leitorDaGravacao.ler(bloco.bytes, 0, bloco.bytes.size, bloco.instanteNs)
        return eventosDoBloco.toList()
    }

    /** Encerra a gravação e a devolve. Uma vez só. */
    fun concluir(): GravacaoMidi {
        check(!concluido) { "A gravação já foi concluída" }
        concluido = true
        return GravacaoMidi(estadoInicial ?: EstadoDoLeitorMidi.INICIAL, blocos.toList(), blocosPerdidos)
    }
}
