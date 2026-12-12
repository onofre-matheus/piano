package io.github.onofrematheus.piano.fases

import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.midi.FakeNoteSource
import io.github.onofrematheus.piano.midi.FonteComConexao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Um piano para os testes do `:app`: as teclas do [FakeNoteSource] (o do teclado virtual, com os
 * mesmos blocos brutos do piano) e uma conexão que o teste liga e desliga.
 */
class PianoDeTeste : FonteComConexao {

    val teclado = FakeNoteSource()

    override val eventos: SharedFlow<MidiEvent> get() = teclado.eventos
    override val blocos: SharedFlow<BlocoRecebido> get() = teclado.blocos
    override val estado = MutableStateFlow<EstadoDoPiano>(EstadoDoPiano.Conectado("Piano de teste"))

    fun desconectar() {
        estado.value = EstadoDoPiano.Desconectado("Piano de teste")
    }

    fun conectar() {
        estado.value = EstadoDoPiano.Conectado("Piano de teste")
    }

    /** Abaixa e solta a [nota]; [depois] roda entre um evento e outro (para o app receber cada um). */
    fun tocar(nota: Int, depois: () -> Unit) {
        teclado.abaixar(nota)
        depois()
        teclado.soltar(nota)
        depois()
    }
}
