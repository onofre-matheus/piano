package io.github.onofrematheus.piano.core.teste

import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.ReceptorMidi
import io.github.onofrematheus.piano.core.midi.bytesDoEvento

/**
 * Transforma eventos (por exemplo, do [PerformanceSynth]) nos blocos de bytes que um piano mandaria,
 * com o que torna a leitura difícil: *running status* (um `0x90` e depois só pares de dados, soltando
 * a tecla com velocidade 0), *active sensing* (`0xFE`) a cada 300 ms, inclusive no meio de uma
 * mensagem, e mensagens divididas entre dois blocos. Determinístico.
 *
 * - [dividir]: índices (em [eventos]) cujas mensagens chegam divididas: o status (ou o primeiro dado)
 *   num bloco e o resto meio milissegundo depois.
 * - [comPitchBendESysEx]: antes do primeiro evento, um SysEx e um pitch bend, que o leitor descarta e
 *   que cancelam ou trocam o running status.
 */
fun blocosDoPiano(
    eventos: List<MidiEvent>,
    dividir: Set<Int> = emptySet(),
    comPitchBendESysEx: Boolean = true,
): List<BlocoMidi> {
    val blocos = mutableListOf<BlocoMidi>()
    val primeiro = eventos.firstOrNull()?.instanteNs ?: 0L
    if (comPitchBendESysEx) {
        blocos += BlocoMidi(byteArrayOf(0xF0.toByte(), 0x43, 0x10, 0x4C, 0xF7.toByte()), primeiro - 2_000_000)
        blocos += BlocoMidi(byteArrayOf(0xE0.toByte(), 0x00, 0x40), primeiro - 1_000_000)
    }
    var proximoActiveSensing = primeiro - 250_000_000
    var status = -1
    eventos.forEachIndexed { indice, evento ->
        while (proximoActiveSensing < evento.instanteNs) {
            blocos += BlocoMidi(byteArrayOf(ACTIVE_SENSING), proximoActiveSensing)
            proximoActiveSensing += 300_000_000
        }
        val completa = bytesDoEvento(evento).let {
            // Pianos soltam a tecla com "nota ligada, velocidade 0", que mantém o running status.
            if (evento is MidiEvent.NotaDesligada && evento.velocidade == 0) byteArrayOf((0x90 or evento.canal).toByte(), it[1], 0) else it
        }
        val statusDaMensagem = completa[0].toInt() and 0xFF
        val mensagem = if (statusDaMensagem == status) completa.copyOfRange(1, completa.size) else completa
        status = statusDaMensagem
        if (indice in dividir) {
            // O começo agora; o resto depois, com um active sensing no meio da mensagem.
            blocos += BlocoMidi(mensagem.copyOfRange(0, 1), evento.instanteNs)
            blocos += BlocoMidi(byteArrayOf(ACTIVE_SENSING) + mensagem.copyOfRange(1, mensagem.size), evento.instanteNs + 500_000)
        } else {
            blocos += BlocoMidi(mensagem, evento.instanteNs)
        }
    }
    return blocos
}

/**
 * Passa os [blocos] por um [ReceptorMidi], como a thread do MIDI do app: devolve os blocos recebidos
 * (com sequência a partir de 1 e o estado do leitor antes de cada um) e, para cada bloco, os eventos
 * que o app leu dele.
 */
fun receberComoOApp(blocos: List<BlocoMidi>): Pair<List<BlocoRecebido>, List<List<MidiEvent>>> {
    val doBloco = mutableListOf<MidiEvent>()
    val receptor = ReceptorMidi { doBloco += it }
    val recebidos = mutableListOf<BlocoRecebido>()
    val eventos = mutableListOf<List<MidiEvent>>()
    blocos.forEachIndexed { i, bloco ->
        doBloco.clear()
        // Um trecho maior, com lixo antes e depois, como o buffer do onSend.
        val buffer = byteArrayOf(0x55) + bloco.bytes + byteArrayOf(0x66)
        recebidos += receptor.receber(buffer, 1, bloco.bytes.size, bloco.instanteNs, sequencia = i + 1L)
        eventos += doBloco.toList()
    }
    return recebidos to eventos
}

private const val ACTIVE_SENSING = 0xFE.toByte()
