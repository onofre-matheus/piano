package io.github.onofrematheus.piano.core.midi

import kotlin.test.Test
import kotlin.test.assertEquals

class EstadoDoPianoTest {

    private val todos = listOf(
        EstadoDoPiano.NenhumPiano,
        EstadoDoPiano.Conectado("Piano Digital"),
        EstadoDoPiano.Desconectado("Piano Digital"),
        EstadoDoPiano.FalhaAoAbrir("Piano Digital"),
        EstadoDoPiano.SemSuporteMidi,
    )

    @Test
    fun `desconectado, falha ao abrir e sem suporte sao problemas`() {
        assertEquals(
            listOf(false, false, true, true, true),
            todos.map { it.eProblema() },
        )
    }

    @Test
    fun `ajuda com o cabo quando o piano nao chega, menos sem suporte a MIDI`() {
        assertEquals(
            listOf(true, false, true, true, false),
            todos.map { it.precisaDeAjudaComOCabo() },
        )
    }

    @Test
    fun `aparelho sem nome continua com estado`() {
        assertEquals(true, EstadoDoPiano.FalhaAoAbrir(null).eProblema())
        assertEquals(false, EstadoDoPiano.Conectado(null).eProblema())
    }
}
