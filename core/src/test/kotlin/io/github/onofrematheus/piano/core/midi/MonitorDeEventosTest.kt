package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.MudancaDePedal
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.NotaSolta
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.NotaTocada
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.OutroControle
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.PianoConectado
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.PianoConectadoDeNovo
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor.PianoDesconectado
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

    /** Linha do pedal de sustentação. */
    private fun sustentacao(pressionado: Boolean) = MudancaDePedal(Pedal.SUSTENTACAO, pressionado)

    private val conectado = EstadoDoPiano.Conectado("Piano Digital")
    private val desconectado = EstadoDoPiano.Desconectado("Piano Digital")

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
    fun `na lista, o pedal esta pressionado com qualquer valor acima de 0`() {
        assertEquals(sustentacao(pressionado = false), linhaDoMonitor(pedal(0)))
        assertEquals(sustentacao(pressionado = true), linhaDoMonitor(pedal(1)))
        assertEquals(sustentacao(pressionado = true), linhaDoMonitor(pedal(63)))
        assertEquals(sustentacao(pressionado = true), linhaDoMonitor(pedal(127)))
    }

    @Test
    fun `pedais tonal e suave aparecem pelo nome, com a mesma regra`() {
        assertEquals(MudancaDePedal(Pedal.TONAL, pressionado = true), linhaDoMonitor(controle(66, 127)))
        assertEquals(MudancaDePedal(Pedal.TONAL, pressionado = false), linhaDoMonitor(controle(66, 0)))
        assertEquals(MudancaDePedal(Pedal.SUAVE, pressionado = true), linhaDoMonitor(controle(67, 30)))
        assertEquals(MudancaDePedal(Pedal.SUAVE, pressionado = false), linhaDoMonitor(controle(67, 0)))
    }

    @Test
    fun `outros controles viram uma linha generica`() {
        assertEquals(OutroControle(numero = 7, valor = 100), linhaDoMonitor(controle(7, 100))) // volume
        assertEquals(OutroControle(numero = 65, valor = 127), linhaDoMonitor(controle(65, 127))) // portamento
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
            pedal(0), // solto
            pedal(20), pedal(63), pedal(64), pedal(127), pedal(1), // pressionado
            ligada(60),
            pedal(80), pedal(0), pedal(0), // ainda pressionado; depois solto
        )

        assertEquals(
            listOf(sustentacao(false), NotaTocada(60, 64), sustentacao(true), sustentacao(false)),
            monitor.linhas,
        )
    }

    @Test
    fun `pedal liga-desliga mostra cada pisada`() {
        val monitor = MonitorDeEventos().comTodos(pedal(127), pedal(0), pedal(127), pedal(0))

        assertEquals(
            listOf<LinhaDoMonitor>(sustentacao(false), sustentacao(true), sustentacao(false), sustentacao(true)),
            monitor.linhas,
        )
    }

    @Test
    fun `cada pedal tem o seu proprio lado`() {
        val monitor = MonitorDeEventos().comTodos(
            pedal(127),
            controle(67, 127), // suave pressionado: aparece, mesmo com a sustentação pressionada
            pedal(100), // sustentação ainda pressionada: não aparece
            controle(67, 90), // suave ainda pressionado: não aparece
            controle(66, 0), // tonal: primeira vez, aparece
            controle(67, 0),
        )

        assertEquals(
            listOf(
                MudancaDePedal(Pedal.SUAVE, false),
                MudancaDePedal(Pedal.TONAL, false),
                MudancaDePedal(Pedal.SUAVE, true),
                sustentacao(true),
            ),
            monitor.linhas,
        )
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
        val monitor = MonitorDeEventos().comTodos(controle(7, 100), controle(7, 100))

        assertEquals(listOf<LinhaDoMonitor>(OutroControle(7, 100), OutroControle(7, 100)), monitor.linhas)
    }

    @Test
    fun `o primeiro estado so e guardado, sem marco`() {
        assertTrue(MonitorDeEventos().comEstado(conectado).linhas.isEmpty())
        assertTrue(MonitorDeEventos().comEstado(desconectado).linhas.isEmpty())
        assertTrue(MonitorDeEventos().comEstado(EstadoDoPiano.NenhumPiano).linhas.isEmpty())
    }

    @Test
    fun `piano conectado com a tela aberta vira marco`() {
        val monitor = MonitorDeEventos().comEstado(EstadoDoPiano.NenhumPiano).comEstado(conectado)

        assertEquals(listOf<LinhaDoMonitor>(PianoConectado), monitor.linhas)
    }

    @Test
    fun `desconectar e conectar de novo viram marcos entre os eventos`() {
        val monitor = MonitorDeEventos()
            .comEstado(conectado)
            .com(ligada(60))
            .comEstado(desconectado)
            .comEstado(conectado)
            .com(ligada(62))

        assertEquals(
            listOf(NotaTocada(62, 64), PianoConectadoDeNovo, PianoDesconectado, NotaTocada(60, 64)),
            monitor.linhas,
        )
    }

    @Test
    fun `tela aberta com o piano ja desconectado mostra conectado de novo quando ele volta`() {
        val monitor = MonitorDeEventos().comEstado(desconectado).comEstado(conectado)

        assertEquals(listOf<LinhaDoMonitor>(PianoConectadoDeNovo), monitor.linhas)
    }

    @Test
    fun `falha ao abrir e nova tentativa que da certo mostram so a conexao`() {
        val monitor = MonitorDeEventos()
            .comEstado(EstadoDoPiano.NenhumPiano)
            .comEstado(EstadoDoPiano.FalhaAoAbrir("Piano Digital"))
            .comEstado(conectado)

        assertEquals(listOf<LinhaDoMonitor>(PianoConectado), monitor.linhas)
    }

    @Test
    fun `o mesmo estado repetido nao muda nada`() {
        val monitor = MonitorDeEventos().comEstado(conectado)

        assertSame(monitor, monitor.comEstado(EstadoDoPiano.Conectado("Piano Digital")))
    }

    @Test
    fun `troca direta de um piano conectado por outro nao vira marco`() {
        val monitor = MonitorDeEventos().comEstado(conectado).comEstado(EstadoDoPiano.Conectado("Outro"))

        assertTrue(monitor.linhas.isEmpty())
    }

    @Test
    fun `marcos tambem respeitam o limite`() {
        val monitor = MonitorDeEventos(limite = 2)
            .comEstado(conectado)
            .com(ligada(60))
            .comEstado(desconectado)
            .comEstado(conectado)

        assertEquals(listOf<LinhaDoMonitor>(PianoConectadoDeNovo, PianoDesconectado), monitor.linhas)
    }

    @Test
    fun `rejeita limite zero`() {
        assertFailsWith<IllegalArgumentException> { MonitorDeEventos(limite = 0) }
    }
}
