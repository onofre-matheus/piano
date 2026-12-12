package io.github.onofrematheus.piano.core.midi

/**
 * Um bloco de bytes MIDI como chegou do aparelho, de uma vez (no `:app`, uma chamada do
 * `MidiReceiver.onSend`), no instante [instanteNs]. É o "evento bruto" da regra 5 do CLAUDE.md: os
 * bytes originais, sem interpretação, inclusive o que o [LeitorMidi] descarta (pitch bend,
 * aftertouch, SysEx, *active sensing*). Ver docs/decisoes/0005-execucoes-salvas.md.
 *
 * O instante está em nanossegundos no domínio de `System.nanoTime()` ou, numa gravação, contado a
 * partir do início da execução (ver `GravacaoMidi`).
 *
 * Os [bytes] são uma cópia só deste bloco e não devem ser alterados. A igualdade compara o conteúdo.
 */
class BlocoMidi(val bytes: ByteArray, val instanteNs: Long) {
    init {
        require(bytes.isNotEmpty()) { "Bloco MIDI sem bytes" }
    }

    /** O mesmo bloco, com o instante somado a [deslocamentoNs]. */
    fun deslocado(deslocamentoNs: Long): BlocoMidi = BlocoMidi(bytes, instanteNs + deslocamentoNs)

    override fun equals(other: Any?): Boolean =
        other is BlocoMidi && instanteNs == other.instanteNs && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + instanteNs.hashCode()

    override fun toString(): String =
        "BlocoMidi(${bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }} @ $instanteNs ns)"
}

/**
 * Um [bloco] recebido de uma porta, como a fonte de notas o publica para quem grava uma execução.
 *
 * - [sequencia]: o número do bloco na fonte, de 1 em 1. Quem coleta vê um buraco na contagem quando
 *   perdeu blocos (o buffer da fonte descarta os mais antigos para nunca travar a thread do MIDI):
 *   é assim que a gravação conta as perdas, em vez de perdê-las em silêncio.
 * - [estadoAntes]: o estado do [LeitorMidi] da porta logo antes deste bloco. Quem começa a gravar no
 *   meio do fluxo usa o do primeiro bloco para ler os seguintes como a porta os leu (running status,
 *   mensagem dividida entre blocos).
 */
data class BlocoRecebido(val sequencia: Long, val bloco: BlocoMidi, val estadoAntes: EstadoDoLeitorMidi)

/**
 * A leitura de uma porta, na thread que recebe o MIDI: copia cada bloco, lê os eventos com um
 * [LeitorMidi] (entregues a [aoLerEvento]) e devolve o [BlocoRecebido] para publicar.
 *
 * Tem estado: uma instância por porta, chamada sempre pela mesma thread. A cópia dos bytes é a
 * única alocação por bloco, além dos eventos e do [BlocoRecebido].
 */
class ReceptorMidi(aoLerEvento: (MidiEvent) -> Unit) {

    private val leitor = LeitorMidi(destino = aoLerEvento)

    /**
     * Lê [quantidade] bytes de [bytes] a partir de [inicio], recebidos no instante [instanteNs]
     * (domínio de `System.nanoTime()`), e devolve o bloco com a [sequencia] dada pela fonte.
     */
    fun receber(bytes: ByteArray, inicio: Int, quantidade: Int, instanteNs: Long, sequencia: Long): BlocoRecebido {
        val antes = leitor.estado()
        val copia = bytes.copyOfRange(inicio, inicio + quantidade)
        leitor.ler(copia, 0, copia.size, instanteNs)
        return BlocoRecebido(sequencia, BlocoMidi(copia, instanteNs), antes)
    }
}

/**
 * Os bytes MIDI 1.0 de [evento], com o status completo (sem running status): o caminho inverso do
 * [LeitorMidi]. Serve à fonte falsa da versão de teste, que gera blocos brutos como os do piano.
 *
 * Uma [MidiEvent.NotaDesligada] vira `0x8n` com a velocidade de soltura; lida de volta, dá o mesmo
 * evento (inclusive a velocidade 0, "não informada").
 */
fun bytesDoEvento(evento: MidiEvent): ByteArray {
    val (tipo, dado1, dado2) = when (evento) {
        is MidiEvent.NotaLigada -> Triple(0x90, evento.nota, evento.velocidade)
        is MidiEvent.NotaDesligada -> Triple(0x80, evento.nota, evento.velocidade)
        is MidiEvent.Controle -> Triple(0xB0, evento.numero, evento.valor)
    }
    return byteArrayOf((tipo or evento.canal).toByte(), dado1.toByte(), dado2.toByte())
}
