package io.github.onofrematheus.piano.midi

import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.CONTROLE_PEDAL_DE_SUSTENTACAO
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.ReceptorMidi
import io.github.onofrematheus.piano.core.midi.bytesDoEvento
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Fonte de notas falsa, só da versão de teste: transforma os toques no teclado virtual em
 * [MidiEvent], com instantes de `System.nanoTime()`, como os do piano. Cada toque vira também um
 * bloco bruto (os bytes MIDI do evento, com o status completo), que passa pelo mesmo [ReceptorMidi]
 * do piano: uma execução gravada com o teclado virtual tem eventos brutos como a do piano.
 */
class FakeNoteSource : NoteSource {

    private val _eventos = MutableSharedFlow<MidiEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val eventos: SharedFlow<MidiEvent> = _eventos.asSharedFlow()

    private val _blocos = MutableSharedFlow<BlocoRecebido>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val blocos: SharedFlow<BlocoRecebido> = _blocos.asSharedFlow()

    // Só dentro de synchronized(this): o receptor tem estado e a sequência tem de avançar em ordem.
    private val receptor = ReceptorMidi { evento -> _eventos.tryEmit(evento) }
    private var proximaSequencia = 1L

    /** [instanteNs]: agora, como o piano; os testes podem dar outro (a calibração precisa de teclas no tempo dos cliques). */
    fun abaixar(nota: Int, instanteNs: Long = System.nanoTime()) =
        emitir(MidiEvent.NotaLigada(nota, VELOCIDADE, CANAL, instanteNs))

    fun soltar(nota: Int, instanteNs: Long = System.nanoTime()) =
        emitir(MidiEvent.NotaDesligada(nota, 0, CANAL, instanteNs))

    fun pedal(pressionado: Boolean) = emitir(
        MidiEvent.Controle(CONTROLE_PEDAL_DE_SUSTENTACAO, if (pressionado) 127 else 0, CANAL, System.nanoTime()),
    )

    private fun emitir(evento: MidiEvent) {
        val bytes = bytesDoEvento(evento)
        synchronized(this) {
            _blocos.tryEmit(receptor.receber(bytes, 0, bytes.size, evento.instanteNs, proximaSequencia++))
        }
    }

    private companion object {
        /** Força fixa: o teclado virtual não sabe a força do toque. */
        const val VELOCIDADE = 80
        const val CANAL = 0
    }
}
