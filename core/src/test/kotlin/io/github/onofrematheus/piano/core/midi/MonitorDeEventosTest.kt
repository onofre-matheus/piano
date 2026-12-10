package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.NotaSolta
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.NotaTocada
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.OutroControle
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.Pedal
import io.github.onofrematheus.piano.core.midi.MidiEvent.Controle
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaDesligada
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaLigada
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MonitorDeEventosTest {

    private var instante = 0L

    private fun ligada(nota: Int, velocidade: Int = 64) = NotaLigada(nota, velocidade, 0, ++instante)
    private fun desligada(nota: Int) = NotaDesligada(nota, 0, 0, ++instante)
    private fun controle(numero: Int, valor: Int) = Controle(numero, valor, 0, ++instante)
    private fun pedal(valor: Int) = controle(CONTROLE_PEDAL_DE_SUSTENTACAO, valor)

    private fun MonitorDeEventos.comTodos(vararg eventos: MidiEvent) = eventos.fold(this) { lista, e -> lista.com(e) }

    @Test
    fun `comeca vazia, com limite de 50 linhas`() {
        val monitor = MonitorDeEventos()

        assertTrue(monitor.linhas.isEmpty())
        assertEquals(50, monitor.limite)
    }

    @Test
    fun `nota tocada leva a forca, nota solta so a nota`() {
        assertEquals(NotaTocada(nota = 60, forca = 87), linhaDoMonitor(ligada(60, velocidade = 87)))
        assertEquals(NotaSolta(nota = 60), linhaDoMonitor(desligada(60)))
    }

    @Test
    fun `pedal de sustentacao pressionado a partir de 64`() {
        assertEquals(Pedal(pressionado = false), linhaDoMonitor(pedal(0)))
        assertEquals(Pedal(pressionado = false), linhaDoMonitor(pedal(63)))
        assertEquals(Pedal(pressionado = true), linhaDoMonitor(pedal(64)))
        assertEquals(Pedal(pressionado = true), linhaDoMonitor(pedal(127)))
    }

    @Test
    fun `outros controles viram uma linha generica`() {
        assertEquals(OutroControle(numero = 67, valor = 127), linhaDoMonitor(controle(67, 127))) // pedal suave
        assertEquals(OutroControle(numero = 7, valor = 100), linhaDoMonitor(controle(7, 100))) // volume
    }

    @Test
    fun `a linha mais recente fica em cima`() {
        val monitor = MonitorDeEventos().comTodos(ligada(60), desligada(60), ligada(62))

        assertEquals(listOf<LinhaDoMonitor>(NotaTocada(62, 64), NotaSolta(60), NotaTocada(60, 64)), monitor.linhas)
    }

    @Test
    fun `guarda so as ultimas linhas, ate o limite`() {
        var monitor = MonitorDeEventos()
        for (nota in 0..119) monitor = monitor.com(ligada(nota))

        assertEquals(50, monitor.linhas.size)
        assertEquals(NotaTocada(119, 64), monitor.linhas.first())
        assertEquals(NotaTocada(70, 64), monitor.linhas.last())
    }

    @Test
    fun `limite pequeno descarta as mais antigas`() {
        val monitor = MonitorDeEventos(limite = 2).comTodos(ligada(60), ligada(62), ligada(64))

        assertEquals(listOf<LinhaDoMonitor>(NotaTocada(64, 64), NotaTocada(62, 64)), monitor.linhas)
    }

    @Test
    fun `meio-pedal so mostra quando o pedal muda de lado`() {
        val monitor = MonitorDeEventos().comTodos(
            pedal(0), pedal(20), pedal(63), // solto
            pedal(64), pedal(90), pedal(127), pedal(100), // pressionado
            ligada(60),
            pedal(80), pedal(63), pedal(0), // ainda pressionado; depois solto
        )

        assertEquals(
            listOf(Pedal(false), NotaTocada(60, 64), Pedal(true), Pedal(false)),
            monitor.linhas,
        )
    }

    @Test
    fun `pedal liga-desliga mostra cada pisada`() {
        val monitor = MonitorDeEventos().comTodos(pedal(127), pedal(0), pedal(127), pedal(0))

        assertEquals(listOf<LinhaDoMonitor>(Pedal(false), Pedal(true), Pedal(false), Pedal(true)), monitor.linhas)
    }

    @Test
    fun `o lado do pedal e lembrado mesmo depois de sair da lista`() {
        val monitor = MonitorDeEventos(limite = 2).comTodos(pedal(127), ligada(60), ligada(62), pedal(100))

        assertEquals(listOf<LinhaDoMonitor>(NotaTocada(62, 64), NotaTocada(60, 64)), monitor.linhas)
    }

    @Test
    fun `evento que nao muda nada devolve a mesma lista`() {
        val pressionado = MonitorDeEventos().com(pedal(127))

        assertSame(pressionado, pressionado.com(pedal(110)))
    }

    @Test
    fun `outros controles repetidos aparecem todos`() {
        val monitor = MonitorDeEventos().comTodos(controle(67, 127), controle(67, 127))

        assertEquals(listOf<LinhaDoMonitor>(OutroControle(67, 127), OutroControle(67, 127)), monitor.linhas)
    }

    @Test
    fun `rejeita limite zero`() {
        assertFailsWith<IllegalArgumentException> { MonitorDeEventos(limite = 0) }
    }
}
