package io.github.onofrematheus.piano.core.metronomo

import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio.ALTO_FALANTE
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio.BLUETOOTH
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio.DESCONHECIDA
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio.FONE_COM_FIO
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio.OUTRA
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio.USB
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class SaidaDeAudioTest {

    @Test
    fun `o codigo do banco vai e volta`() {
        for (saida in SaidaDeAudio.entries) assertEquals(saida, SaidaDeAudio.doCodigo(saida.codigo))
        assertFailsWith<IllegalArgumentException> { SaidaDeAudio.doCodigo("radio") }
    }

    @Test
    fun `a saida provavel, sem o Android dizer qual e`() {
        assertEquals(ALTO_FALANTE, SaidaDeAudio.provavel(setOf(ALTO_FALANTE)))
        assertEquals(FONE_COM_FIO, SaidaDeAudio.provavel(setOf(ALTO_FALANTE, FONE_COM_FIO)))
        assertEquals(BLUETOOTH, SaidaDeAudio.provavel(setOf(ALTO_FALANTE, FONE_COM_FIO, BLUETOOTH)))
        assertEquals(USB, SaidaDeAudio.provavel(listOf(ALTO_FALANTE, USB)))
        assertEquals(FONE_COM_FIO, SaidaDeAudio.provavel(setOf(USB, FONE_COM_FIO, ALTO_FALANTE)))
        // Só saídas que não se sabe ordenar: desconhecida.
        assertEquals(DESCONHECIDA, SaidaDeAudio.provavel(setOf(OUTRA)))
        assertEquals(DESCONHECIDA, SaidaDeAudio.provavel(emptySet()))
    }

    @Test
    fun `a primeira saida conhecida, na ordem`() {
        assertEquals(BLUETOOTH, SaidaDeAudio.conhecida(BLUETOOTH, ALTO_FALANTE, FONE_COM_FIO))
        assertEquals(ALTO_FALANTE, SaidaDeAudio.conhecida(DESCONHECIDA, ALTO_FALANTE, FONE_COM_FIO))
        assertEquals(FONE_COM_FIO, SaidaDeAudio.conhecida(DESCONHECIDA, null, FONE_COM_FIO))
        assertEquals(OUTRA, SaidaDeAudio.conhecida(OUTRA, USB))
        assertEquals(DESCONHECIDA, SaidaDeAudio.conhecida(DESCONHECIDA, null, DESCONHECIDA))
        assertEquals(DESCONHECIDA, SaidaDeAudio.conhecida())
    }

    @Test
    fun `a saida mudou so entre duas conhecidas e diferentes`() {
        assertTrue(SaidaDeAudio.mudou(ALTO_FALANTE, BLUETOOTH))
        assertTrue(SaidaDeAudio.mudou(FONE_COM_FIO, ALTO_FALANTE))
        assertFalse(SaidaDeAudio.mudou(ALTO_FALANTE, ALTO_FALANTE))
        assertFalse(SaidaDeAudio.mudou(ALTO_FALANTE, DESCONHECIDA))
        assertFalse(SaidaDeAudio.mudou(DESCONHECIDA, BLUETOOTH))
        assertFalse(SaidaDeAudio.mudou(null, BLUETOOTH))
        assertFalse(SaidaDeAudio.mudou(BLUETOOTH, null))
    }
}
