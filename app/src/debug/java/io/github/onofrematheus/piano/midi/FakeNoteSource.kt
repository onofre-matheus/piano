package io.github.onofrematheus.piano.midi

import io.github.onofrematheus.piano.core.midi.CONTROLE_PEDAL_DE_SUSTENTACAO
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MidiEvent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fonte de notas falsa, só da versão de teste: transforma os toques no teclado virtual em
 * [MidiEvent], com instantes de `System.nanoTime()`, como os do piano.
 */
class FakeNoteSource(nome: String) : NoteSource {

    private val _eventos = MutableSharedFlow<MidiEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val eventos: SharedFlow<MidiEvent> = _eventos.asSharedFlow()

    /** Sempre "conectado": o teclado virtual está sempre à mão. */
    override val estado: StateFlow<EstadoDoPiano> = MutableStateFlow(EstadoDoPiano.Conectado(nome)).asStateFlow()

    fun abaixar(nota: Int) = emitir(MidiEvent.NotaLigada(nota, VELOCIDADE, CANAL, System.nanoTime()))

    fun soltar(nota: Int) = emitir(MidiEvent.NotaDesligada(nota, 0, CANAL, System.nanoTime()))

    fun pedal(pressionado: Boolean) = emitir(
        MidiEvent.Controle(CONTROLE_PEDAL_DE_SUSTENTACAO, if (pressionado) 127 else 0, CANAL, System.nanoTime()),
    )

    private fun emitir(evento: MidiEvent) {
        _eventos.tryEmit(evento)
    }

    private companion object {
        /** Força fixa: o teclado virtual não sabe a força do toque. */
        const val VELOCIDADE = 80
        const val CANAL = 0
    }
}
