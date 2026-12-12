package io.github.onofrematheus.piano.core.midi

/**
 * Lê o fluxo de bytes MIDI 1.0 de uma porta e entrega a [destino] cada [MidiEvent] reconhecido.
 *
 * Tem estado (running status, mensagem incompleta, SysEx em andamento; ver [EstadoDoLeitorMidi]):
 * use **uma instância por porta**, chamada sempre pela mesma thread. Fora os eventos entregues, não
 * aloca nada, para poder rodar na thread que recebe o MIDI.
 *
 * O que ele trata:
 * - **running status:** bytes de dados sem status repetem o último status de canal;
 * - **nota ligada com velocidade 0** vira [MidiEvent.NotaDesligada] com velocidade 0 ("não
 *   informada");
 * - várias mensagens num mesmo trecho, e mensagens divididas entre dois trechos;
 * - **tempo real** (`0xF8`–`0xFF`, como o *active sensing* `0xFE`, que muitos pianos mandam a
 *   cada 300 ms): ignorados em qualquer posição, inclusive no meio de uma mensagem, sem afetá-la;
 * - **SysEx** (`0xF0` … `0xF7`) e mensagens comuns do sistema (`0xF1`–`0xF7`, inclusive as
 *   indefinidas `0xF4`/`0xF5` e um `0xF7` solto): ignorados por inteiro, com os seus bytes de
 *   dados; eles cancelam o running status, como manda o padrão. Um SysEx sem `0xF7` termina no
 *   próximo status;
 * - byte de dados sem status em vigor: descartado.
 *
 * Mensagens de canal que o app não usa (aftertouch, troca de timbre, pitch bend) são lidas até o
 * fim e descartadas, sem desalinhar as seguintes.
 *
 * Para ler um fluxo a partir do meio (por exemplo, reproduzir uma execução gravada com o piano já em
 * running status), crie o leitor com o [estadoInicial] que outro leitor tinha naquele ponto
 * ([estado]).
 */
class LeitorMidi(
    estadoInicial: EstadoDoLeitorMidi = EstadoDoLeitorMidi.INICIAL,
    private val destino: (MidiEvent) -> Unit,
) {

    /** Status de canal em vigor (`0x80`–`0xEF`), ou [NENHUM] se não há running status. */
    private var status = estadoInicial.statusEmVigor ?: NENHUM

    /** Primeiro byte de dados da mensagem em andamento, ou [NENHUM]. */
    private var primeiroDado = estadoInicial.primeiroDado ?: NENHUM

    /** Bytes de dados de uma mensagem comum do sistema que ainda faltam descartar. */
    private var dadosADescartar = estadoInicial.dadosADescartar

    private var dentroDeSysEx = estadoInicial.dentroDeSysEx

    /** Se a mensagem em andamento já começou (pelo status ou, em running status, pelo 1º dado). */
    private var mensagemComecou = estadoInicial.inicioDaMensagemNs != null

    /** Instante do trecho em que a mensagem em andamento começou. */
    private var instanteDaMensagem = estadoInicial.inicioDaMensagemNs ?: 0L

    /**
     * O estado da leitura agora, entre dois trechos: um leitor criado com ele lê os trechos
     * seguintes exatamente como este. No caso comum (só o running status, ou nada em andamento),
     * não aloca nada.
     */
    fun estado(): EstadoDoLeitorMidi {
        val statusEmVigor = if (status == NENHUM) null else status
        if (!mensagemComecou && dadosADescartar == 0 && !dentroDeSysEx) return EstadoDoLeitorMidi.soStatus(statusEmVigor)
        return EstadoDoLeitorMidi(
            statusEmVigor = statusEmVigor,
            inicioDaMensagemNs = if (mensagemComecou) instanteDaMensagem else null,
            primeiroDado = if (primeiroDado == NENHUM) null else primeiroDado,
            dadosADescartar = dadosADescartar,
            dentroDeSysEx = dentroDeSysEx,
        )
    }

    /**
     * Lê [quantidade] bytes de [bytes] a partir de [inicio], recebidos no instante [instanteNs]
     * (nanossegundos, domínio de `System.nanoTime()`).
     *
     * Cada evento leva o instante do trecho em que a sua mensagem **começou**: se a mensagem vier
     * dividida entre dois trechos, vale o instante do primeiro.
     */
    fun ler(bytes: ByteArray, inicio: Int, quantidade: Int, instanteNs: Long) {
        for (i in inicio until inicio + quantidade) {
            val byte = bytes[i].toInt() and 0xFF
            when {
                byte >= 0xF8 -> Unit // tempo real: não interrompe nada
                byte >= 0x80 -> lerStatus(byte, instanteNs)
                else -> lerDado(byte, instanteNs)
            }
        }
    }

    private fun lerStatus(byte: Int, instanteNs: Long) {
        // Qualquer status (fora os de tempo real) encerra um SysEx e abandona a mensagem
        // incompleta, se houver.
        dentroDeSysEx = byte == 0xF0
        primeiroDado = NENHUM
        dadosADescartar = 0
        if (byte < 0xF0) {
            status = byte
            mensagemComecou = true
            instanteDaMensagem = instanteNs
        } else {
            // SysEx e mensagens comuns do sistema cancelam o running status.
            status = NENHUM
            mensagemComecou = false
            dadosADescartar = when (byte) {
                0xF1, 0xF3 -> 1 // quarter frame do MTC; seleção de música
                0xF2 -> 2 // posição na música
                else -> 0 // 0xF0 (os dados vão até o 0xF7), 0xF4, 0xF5, 0xF6, 0xF7
            }
        }
    }

    private fun lerDado(dado: Int, instanteNs: Long) {
        if (dentroDeSysEx) return
        if (dadosADescartar > 0) {
            dadosADescartar--
            return
        }
        if (status == NENHUM) return

        if (!mensagemComecou) {
            // Running status: a mensagem começa no primeiro byte de dados.
            mensagemComecou = true
            instanteDaMensagem = instanteNs
        }
        val tipo = status and 0xF0
        if (tipo == TROCA_DE_TIMBRE || tipo == PRESSAO_DO_CANAL) {
            // Um único byte de dados; o app não usa essas mensagens.
            mensagemComecou = false
            return
        }
        if (primeiroDado == NENHUM) {
            primeiroDado = dado
            return
        }
        emitir(tipo, canal = status and 0x0F, dado1 = primeiroDado, dado2 = dado)
        primeiroDado = NENHUM
        mensagemComecou = false
    }

    private fun emitir(tipo: Int, canal: Int, dado1: Int, dado2: Int) {
        val instante = instanteDaMensagem
        val evento = when (tipo) {
            NOTA_DESLIGADA -> MidiEvent.NotaDesligada(dado1, dado2, canal, instante)
            NOTA_LIGADA ->
                if (dado2 == 0) {
                    MidiEvent.NotaDesligada(dado1, 0, canal, instante)
                } else {
                    MidiEvent.NotaLigada(dado1, dado2, canal, instante)
                }
            CONTROLE -> MidiEvent.Controle(dado1, dado2, canal, instante)
            else -> return // aftertouch polifônico (0xA0) e pitch bend (0xE0)
        }
        destino(evento)
    }

    private companion object {
        const val NENHUM = -1
        const val NOTA_DESLIGADA = 0x80
        const val NOTA_LIGADA = 0x90
        const val CONTROLE = 0xB0
        const val TROCA_DE_TIMBRE = 0xC0
        const val PRESSAO_DO_CANAL = 0xD0
    }
}
