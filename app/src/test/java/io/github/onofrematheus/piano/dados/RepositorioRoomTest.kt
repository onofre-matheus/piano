package io.github.onofrematheus.piano.dados

import android.app.Application
import androidx.room.Room
import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.execucao.Execucao
import io.github.onofrematheus.piano.core.execucao.execucaoDoModoEspera
import io.github.onofrematheus.piano.core.execucao.progressoDoMundo
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravadorMidi
import io.github.onofrematheus.piano.core.gravacao.reproduzir
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.ReceptorMidi
import io.github.onofrematheus.piano.core.midi.bytesDoEvento
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.NotaEsperada
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * O Room de verdade (SQLite do Android, pelo Robolectric), com o banco em memória: o que o
 * [RepositorioRoom] salva volta igual, na ordem, e a fase atual do mundo sai das execuções salvas.
 *
 * - `sdk = [35]`: no Robolectric, as APIs 36 e 37 exigem Java 21, e o CI roda com o JDK 17.
 * - `application = Application::class`: o `PianoCoachApp` abriria o MIDI ao iniciar; aqui não precisa.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RepositorioRoomTest {

    private lateinit var banco: BancoDoPianoCoach
    private lateinit var repositorio: RepositorioRoom

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val dados = DadosDoNucleo()

    @Before
    fun abrir() {
        banco = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BancoDoPianoCoach::class.java).build()
        repositorio = RepositorioRoom(banco.execucoes())
    }

    @After
    fun fechar() {
        banco.close()
    }

    /**
     * Uma execução da [fase] como o app a montaria: os bytes de cada toque passam pelo
     * [ReceptorMidi] e pelo [GravadorMidi], e os eventos da gravação, pelo alinhador. Cada nota da
     * lista [erradas] é tocada primeiro meio tom acima.
     */
    private fun tocar(fase: Fase, erradas: Set<Int> = emptySet(), inicioEpochMs: Long = 1_765_500_000_000): Execucao {
        val notas: List<NotaEsperada> = gerarNotas(hanon1, fase.trecho, fase.maos)
        val inicioNs = 1_000_000_000L
        val toques = notas.flatMapIndexed { i, nota ->
            val instante = inicioNs + (i + 1) * 250_000_000L
            val certa = listOf(MidiEvent.NotaLigada(nota.alturaMidi, 70 + i % 20, 0, instante))
            if (i in erradas) listOf(MidiEvent.NotaLigada(nota.alturaMidi + 1, 50, 0, instante - 100_000_000)) + certa else certa
        }
        val receptor = ReceptorMidi { }
        val gravador = GravadorMidi(inicioNs)
        val alinhador = AlinhadorModoEspera(notas)
        toques.forEachIndexed { i, toque ->
            val bytes = bytesDoEvento(toque)
            gravador.receber(receptor.receber(bytes, 0, bytes.size, toque.instanteNs, i + 1L)).forEach { alinhador.receber(it) }
        }
        assertTrue(alinhador.terminou)
        return execucaoDoModoEspera(
            exercicio = hanon1.id,
            fase = fase,
            inicioEpochMs = inicioEpochMs,
            resultado = alinhador.resultado(),
            gravacao = gravador.concluir(),
            versaoDoApp = "build-99",
            aparelhoMidi = null,
        )
    }

    @Test
    fun salvaEDevolveAExecucaoSemPerderNada() = runBlocking {
        val fase1 = dados.progressao().fase(1)
        val execucao = tocar(fase1, erradas = setOf(5))

        val id = repositorio.salvar(execucao)
        val historico = repositorio.historico("hanon-01", 1)

        assertEquals(1, historico.size)
        val salva = historico.single()
        assertEquals(id, salva.id)
        assertEquals(execucao.exercicio, salva.exercicio)
        assertEquals(execucao.fase, salva.fase)
        assertEquals(execucao.inicioEpochMs, salva.inicioEpochMs)
        assertEquals(execucao.aprovada, salva.aprovada)
        assertEquals(execucao.resumo, salva.resumo)
        assertEquals(execucao.metadados, salva.metadados)
        assertNull(salva.metadados.aparelhoMidi)
        assertEquals(31.0 / 32, salva.acertoPrimeira, 0.0)

        val brutos = repositorio.eventosBrutos(id)
        assertArrayEquals(execucao.eventosBrutos, brutos)
        // Os eventos brutos salvos reproduzem a execução: 32 notas certas e 1 errada.
        val reproduzidos = reproduzir(FormatoMidiBruto.decodificar(checkNotNull(brutos)))
        assertEquals(33, reproduzidos.size)
        assertNull(repositorio.eventosBrutos(id + 1))
    }

    @Test
    fun historicoNaOrdemEmQueFoiSalvoESoDaFase() = runBlocking {
        val progressao = dados.progressao()
        val ids = listOf(
            repositorio.salvar(tocar(progressao.fase(1), inicioEpochMs = 3_000)),
            repositorio.salvar(tocar(progressao.fase(2), inicioEpochMs = 2_000)),
            // O relógio de parede voltou: a ordem continua a do salvamento.
            repositorio.salvar(tocar(progressao.fase(1), erradas = setOf(1, 2), inicioEpochMs = 1_000)),
        )

        val historico = repositorio.historico("hanon-01", 1)
        assertEquals(listOf(ids[0], ids[2]), historico.map { it.id })
        assertEquals(listOf(true, false), historico.map { it.aprovada })
        assertEquals(listOf(3_000L, 1_000L), historico.map { it.inicioEpochMs })
        assertTrue(repositorio.historico("hanon-02", 1).isEmpty())
        assertEquals(mapOf(1 to listOf(true, false), 2 to listOf(true)), repositorio.aprovacoesPorFase("hanon-01"))
    }

    @Test
    fun faseAtualDoMundoVemDasExecucoesSalvas() = runBlocking {
        val progressao = dados.progressao()
        assertEquals(1, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)

        repeat(2) { repositorio.salvar(tocar(progressao.fase(1))) }
        val quase = repositorio.progressoDoMundo("hanon-01", progressao)
        assertEquals(1, quase.faseAtual.numero)
        assertEquals(2, quase.situacoes.getValue(1).aprovadasSeguidas)

        repositorio.salvar(tocar(progressao.fase(1)))
        val depois = repositorio.progressoDoMundo("hanon-01", progressao)
        assertEquals(2, depois.faseAtual.numero)
        assertFalse(depois.ultimaFaseConcluida)
    }
}
