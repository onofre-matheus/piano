package io.github.onofrematheus.piano.midi

import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MidiEvent
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** De onde vêm as notas: o piano pelo USB ([UsbMidiSource]) ou, na versão de teste, o teclado virtual. */
interface NoteSource {

    /**
     * Eventos em tempo real, com instantes em nanossegundos no domínio de `System.nanoTime()`.
     * Sem replay: quem começa a coletar recebe só os eventos seguintes.
     */
    val eventos: SharedFlow<MidiEvent>

    /** Estado da conexão, para mostrar ao aluno. */
    val estado: StateFlow<EstadoDoPiano>
}
