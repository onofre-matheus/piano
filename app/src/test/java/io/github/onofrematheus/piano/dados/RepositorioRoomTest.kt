@file:OptIn(MontagemManualDaExecucao::class)

package io.github.onofrematheus.piano.dados

import android.database.sqlite.SQLiteBlobTooBigException
import androidx.room.Room
import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.execucao.Execucao
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.MontagemManualDaExecucao
import io.github.onofrematheus.piano.core.execucao.execucaoDoModoEspera
import io.github.onofrematheus.piano.core.execucao.progressoDoMundo
import io.github.onofrematheus.piano.core.execucao.salvarDoModoEspera
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravacaoMidi
import io.github.onofrematheus.piano.core.gravacao.GravadorMidi
import io.github.onofrematheus.piano.core.gravacao.reproduzir
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.ReceptorMidi
import io.github.onofrematheus.piano.core.midi.bytesDoEvento
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import kotlin.random.Random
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

/**
 * O Room de verdade (SQLite do Android, pelo Robolectric), com o banco em memória: o que o
 * [RepositorioRoom] salva volta igual, na ordem, e a fase atual do mundo sai das execuções salvas.
 * A configuração do Robolectric (API 35 e sem o `PianoCoachApp`) está em
 * `src/test/resources/robolectric.properties`.
 */
@RunWith(RobolectricTestRunner::class)
class RepositorioRoomTest {

    private lateinit var banco: BancoDoPianoCoach
    private lateinit var repositorio: RepositorioRoom

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val ressincronia = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO)).ressincronia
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

    /** O que uma tentativa da fase produz no app: o resultado do alinhador ao vivo e a gravação. */
    private class Tentativa(val resultado: ResultadoModoEspera, val gravacao: GravacaoMidi)

    /**
     * Uma tentativa da [fase] como o app a faria: os bytes de cada toque passam pelo [ReceptorMidi] e
     * pelo [GravadorMidi], e os eventos da gravação, pelo alinhador. Cada nota da lista [erradas] é
     * tocada primeiro meio tom acima. Com [perderUmBloco], a sequência dos blocos pula um número.
     */
    private fun tentativa(fase: Fase, erradas: Set<Int> = emptySet(), perderUmBloco: Boolean = false): Tentativa {
        val notas: List<NotaEsperada> = gerarNotas(hanon1, fase.trecho, fase.maos)
        val inicioNs = 1_000_000_000L
        val toques = notas.flatMapIndexed { i, nota ->
            val instante = inicioNs + (i + 1) * 250_000_000L
            val certa = listOf(MidiEvent.NotaLigada(nota.alturaMidi, 70 + i % 20, 0, instante))
            if (i in erradas) listOf(MidiEvent.NotaLigada(nota.alturaMidi + 1, 50, 0, instante - 100_000_000)) + certa else certa
        }
        val receptor = ReceptorMidi { }
        val gravador = GravadorMidi(inicioNs)
        val alinhador = AlinhadorModoEspera(notas, ressincronia)
        toques.forEachIndexed { i, toque ->
            val bytes = bytesDoEvento(toque)
            val sequencia = if (perderUmBloco && i >= 5) i + 2L else i + 1L
            gravador.receber(receptor.receber(bytes, 0, bytes.size, toque.instanteNs, sequencia)).forEach { alinhador.receber(it) }
        }
        assertTrue(alinhador.terminou)
        return Tentativa(alinhador.resultado(), gravador.concluir())
    }

    /** A execução montada de uma [tentativa] da [fase], sem histórico. */
    private fun tocar(
        fase: Fase,
        erradas: Set<Int> = emptySet(),
        inicioEpochMs: Long = 1_765_500_000_000,
        perderUmBloco: Boolean = false,
        pianoDesconectou: Boolean = false,
    ): Execucao {
        val tentativa = tentativa(fase, erradas, perderUmBloco)
        return execucaoDoModoEspera(
            exercicio = hanon1.id,
            fase = fase,
            inicioEpochMs = inicioEpochMs,
            resultado = tentativa.resultado,
            gravacao = tentativa.gravacao,
            versaoDoApp = "build-99",
            aparelhoMidi = null,
            pianoDesconectou = pianoDesconectou,
            historicoDaFase = emptyList(),
        )
    }

    /** Toca e salva pelo repositório, como a parte C fará (o histórico da fase vem do banco). */
    private suspend fun tocarESalvar(fase: Fase, erradas: Set<Int> = emptySet(), pianoDesconectou: Boolean = false): ExecucaoSalva {
        val tentativa = tentativa(fase, erradas)
        return repositorio.salvarDoModoEspera(
            exercicio = hanon1.id,
            fase = fase,
            inicioEpochMs = 1_765_500_000_000,
            resultado = tentativa.resultado,
            gravacao = tentativa.gravacao,
            versaoDoApp = "build-99",
            aparelhoMidi = "Digital Piano",
            pianoDesconectou = pianoDesconectou,
        )
    }

    @Test
    fun salvaEDevolveAExecucaoSemPerderNada() = runBlocking {
        val fase1 = dados.progressao().fase(1)
        val execucao = tocar(fase1, erradas = setOf(5))

        val id = repositorio.salvar(execucao)
        val historico = repositorio.historico("hanon-01", 1)

        assertEquals(listOf(execucao.salva(id)), historico)
        val salva = historico.single()
        assertEquals(SituacaoDaExecucao.Aprovada, salva.situacao)
        assertFalse(salva.concluiuAFase)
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
    fun eventosBrutosAteOLimiteVoltamDoBancoEAcimaDeleNaoSaoSalvos() = runBlocking {
        val execucao = tocar(dados.progressao().fase(1))
        val limite = RepositorioRoom.MAXIMO_DE_BYTES_DOS_EVENTOS_BRUTOS

        // No limite, a linha ainda cabe na CursorWindow: os eventos brutos voltam inteiros.
        val noLimite = execucao.copy(eventosBrutos = Random(3).nextBytes(limite))
        val id = repositorio.salvar(noLimite)
        assertArrayEquals(noLimite.eventosBrutos, repositorio.eventosBrutos(id))

        // Acima dele, a execução é recusada com o motivo, e nada é salvo.
        val erro = runCatching { repositorio.salvar(execucao.copy(eventosBrutos = ByteArray(limite + 1))) }.exceptionOrNull()
        assertTrue(erro is IllegalArgumentException)
        assertTrue(erro?.message.orEmpty().contains("$limite"))
        assertEquals(listOf(id), repositorio.historico("hanon-01", 1).map { it.id })
    }

    /**
     * A contraprova do limite: uma linha com eventos brutos de cerca de 2,2 MB, posta direto pelo DAO
     * (o repositório a recusaria), não volta do banco. Mostra que o Robolectric aplica o limite da
     * CursorWindow do Android, e que o teste acima mede algo de verdade.
     */
    @Test
    fun eventosBrutosAcimaDaCursorWindowNaoVoltamDoBanco() = runBlocking {
        val execucao = tocar(dados.progressao().fase(1))
        val id = banco.execucoes().inserir(
            ExecucaoEntidade(
                exercicio = execucao.exercicio,
                fase = execucao.fase,
                inicioEpochMs = execucao.inicioEpochMs,
                situacao = execucao.situacao.codigo,
                concluiuAFase = execucao.concluiuAFase,
                resumoJson = execucao.resumo.paraJson(),
                eventosBrutos = Random(4).nextBytes(2_200_000),
                versaoDoApp = execucao.metadados.versaoDoApp,
                aparelhoMidi = execucao.metadados.aparelhoMidi,
                versaoDoFormato = execucao.metadados.versaoDoFormato,
                versaoDasRegras = execucao.metadados.versaoDasRegras,
                blocosPerdidos = execucao.metadados.blocosPerdidos,
            ),
        )
        val erro = runCatching { repositorio.eventosBrutos(id) }.exceptionOrNull()
        assertTrue("veio $erro", erro is SQLiteBlobTooBigException)
    }

    @Test
    fun cadaSituacaoVoltaIgualDoBanco() = runBlocking {
        val fase1 = dados.progressao().fase(1)
        val execucoes = listOf(
            tocar(fase1),
            tocar(fase1, erradas = setOf(1, 2)),
            tocar(fase1, perderUmBloco = true),
            tocar(fase1, pianoDesconectou = true),
        )
        assertEquals(
            listOf(
                SituacaoDaExecucao.Aprovada,
                SituacaoDaExecucao.Reprovada,
                SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS),
                SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO),
            ),
            execucoes.map { it.situacao },
        )
        val ids = execucoes.map { repositorio.salvar(it) }
        assertEquals(execucoes.zip(ids) { e, id -> e.salva(id) }, repositorio.historico("hanon-01", 1))
        assertEquals(1L, repositorio.historico("hanon-01", 1)[2].metadados.blocosPerdidos)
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
        assertEquals(listOf(SituacaoDaExecucao.Aprovada, SituacaoDaExecucao.Reprovada), historico.map { it.situacao })
        assertEquals(listOf(3_000L, 1_000L), historico.map { it.inicioEpochMs })
        assertTrue(repositorio.historico("hanon-02", 1).isEmpty())
        val aprovada = RegistroDeExecucao(SituacaoDaExecucao.Aprovada)
        assertEquals(
            mapOf(1 to listOf(aprovada, RegistroDeExecucao(SituacaoDaExecucao.Reprovada)), 2 to listOf(aprovada)),
            repositorio.registrosPorFase("hanon-01"),
        )
    }

    @Test
    fun faseAtualDoMundoVemDasExecucoesSalvas() = runBlocking {
        val progressao = dados.progressao()
        val fase1 = progressao.fase(1)
        assertEquals(1, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)

        tocarESalvar(fase1)
        tocarESalvar(fase1, pianoDesconectou = true) // não conta: não zera nem soma
        tocarESalvar(fase1)
        val quase = repositorio.progressoDoMundo("hanon-01", progressao)
        assertEquals(1, quase.faseAtual.numero)
        assertEquals(2, quase.situacoes.getValue(1).aprovadasSeguidas)

        val terceira = tocarESalvar(fase1)
        assertTrue(terceira.concluiuAFase)
        assertEquals(terceira, repositorio.historico("hanon-01", 1).last())
        val depois = repositorio.progressoDoMundo("hanon-01", progressao)
        assertEquals(2, depois.faseAtual.numero)
        assertFalse(depois.ultimaFaseConcluida)
    }
}
