package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.Conectado
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.Desconectado
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.NenhumPiano
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.SemSuporteMidi
import io.github.onofrematheus.piano.core.midi.EventoDeConexao.MidiIndisponivel
import io.github.onofrematheus.piano.core.midi.EventoDeConexao.PianoAberto
import io.github.onofrematheus.piano.core.midi.EventoDeConexao.PianoRemovido
import kotlin.test.Test
import kotlin.test.assertEquals

class EstadoDoPianoTest {

    private fun depoisDe(inicial: EstadoDoPiano, vararg eventos: EventoDeConexao) =
        eventos.fold(inicial, ::proximoEstado)

    @Test
    fun `piano aberto conecta, venha de onde vier`() {
        assertEquals(Conectado("P-125"), proximoEstado(NenhumPiano, PianoAberto("P-125")))
        assertEquals(Conectado("P-125"), proximoEstado(Desconectado("P-125"), PianoAberto("P-125")))
        assertEquals(Conectado("ES120"), proximoEstado(Conectado("P-125"), PianoAberto("ES120")))
    }

    @Test
    fun `remover o piano conectado avisa a desconexao com o nome dele`() {
        assertEquals(Desconectado("P-125"), proximoEstado(Conectado("P-125"), PianoRemovido))
    }

    @Test
    fun `o aviso de desconectado fica ate o piano voltar`() {
        assertEquals(Desconectado("P-125"), depoisDe(Conectado("P-125"), PianoRemovido, PianoRemovido))
        assertEquals(Conectado("P-125"), depoisDe(Conectado("P-125"), PianoRemovido, PianoAberto("P-125")))
    }

    @Test
    fun `remocao sem piano conectado nao muda nada`() {
        assertEquals(NenhumPiano, proximoEstado(NenhumPiano, PianoRemovido))
    }

    @Test
    fun `sem MIDI no celular e definitivo`() {
        assertEquals(SemSuporteMidi, proximoEstado(NenhumPiano, MidiIndisponivel))
        assertEquals(SemSuporteMidi, proximoEstado(Conectado("P-125"), MidiIndisponivel))
        assertEquals(SemSuporteMidi, depoisDe(SemSuporteMidi, PianoAberto("P-125"), PianoRemovido))
    }

    @Test
    fun `ciclo de uso, plugar, soltar o cabo e plugar de novo`() {
        val estados = listOf(PianoAberto("P-125"), PianoRemovido, PianoAberto("P-125"), PianoRemovido)
            .runningFold(NenhumPiano as EstadoDoPiano, ::proximoEstado)

        assertEquals(
            listOf(NenhumPiano, Conectado("P-125"), Desconectado("P-125"), Conectado("P-125"), Desconectado("P-125")),
            estados,
        )
    }
}
