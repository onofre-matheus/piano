package io.github.onofrematheus.piano

import android.app.Application
import io.github.onofrematheus.piano.midi.NoteSource
import io.github.onofrematheus.piano.midi.UsbMidiSource

/**
 * Monta as dependências do app, uma vez por processo (injeção manual, sem framework).
 * Registrada no AndroidManifest.xml (`android:name`).
 */
class PianoCoachApp : Application() {

    /** O piano pelo cabo USB. Única instância no processo: só ela abre o aparelho. */
    lateinit var piano: NoteSource
        private set

    override fun onCreate() {
        super.onCreate()
        piano = UsbMidiSource(this).also { it.iniciar() }
    }
}
