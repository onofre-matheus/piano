package io.github.onofrematheus.piano.ui

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.onofrematheus.piano.ExtrasDeTeste
import io.github.onofrematheus.piano.calibracao.CalibracoesDeTeste
import io.github.onofrematheus.piano.calibracao.MetronomoDeTeste
import io.github.onofrematheus.piano.calibracao.SomDeTeste
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.fases.PianoDeTeste
import io.github.onofrematheus.piano.fases.RepositorioDeTeste
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * As telas das fases de verdade (Compose, no Robolectric), do Início ao Relatório, com o teclado de
 * teste no lugar do piano e as execuções em memória. Os textos conferidos são os do `ux/telas.md`.
 */
@RunWith(RobolectricTestRunner::class)
class TelasDasFasesTest {

    @get:Rule
    val regra = createComposeRule()

    private val mundo = Mundo.primeiro()
    private val piano = PianoDeTeste()
    private val repositorio = RepositorioDeTeste()
    private val calibracoes = CalibracoesDeTeste()
    private val metronomo = MetronomoDeTeste()

    /** Tirar e pôr de volta a interface, com o mesmo ViewModel: o que acontece ao girar o celular. */
    private var naTela by mutableStateOf(true)

    /** A vista da interface, para saber se a tela fica acesa. */
    private lateinit var vista: View

    private object SemExtras : ExtrasDeTeste {
        override val eventos: Flow<MidiEvent> = emptyFlow()

        @Composable
        override fun Conteudo() {
            // Nada: as telas das fases não usam os extras.
        }
    }

    @Before
    fun abrir() {
        regra.setContent {
            vista = LocalView.current
            if (naTela) {
                PianoCoachUi(
                    piano = piano,
                    extrasDeTeste = SemExtras,
                    versao = "build-42",
                    execucoes = repositorio,
                    calibracoes = calibracoes,
                    metronomo = metronomo,
                    som = SomDeTeste(),
                    carregarMundo = { mundo },
                )
            }
        }
    }

    private fun esperar(texto: String) {
        regra.waitUntil(timeoutMillis = 5_000) { regra.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tocar(numero: Int, de: Int = 0, ate: Int = Int.MAX_VALUE) {
        val notas = mundo.notas(mundo.progressao.fase(numero))
        for (nota in notas.subList(de, minOf(ate, notas.size))) piano.tocar(nota.alturaMidi) { regra.waitForIdle() }
    }

    private fun tocarEm(botao: String) {
        regra.onNodeWithText(botao).performScrollTo().performClick()
        regra.waitForIdle()
    }

    /** Do Início até o Tocando da fase 1. */
    private fun comecarFase1() {
        esperar("Aprovadas seguidas: 0 de 3")
        regra.onNodeWithText("Hoje").assertExists()
        regra.onNodeWithText("Mundo 1 · Hanon nº 1").assertExists()
        regra.onNodeWithText("Fase 1 · Reconhecimento").assertExists()
        tocarEm("Abrir a fase 1")
        esperar("Quando estiver pronto, toque em Começar.")
        regra.onNodeWithText(
            "No livro: só as 8 primeiras notas, 4 vezes seguidas. Depois da 8ª, volte à primeira, sem seguir para as próximas notas do livro.",
        ).assertExists()
        regra.onNodeWithText("Aprovada: pelo menos 31 das 32 notas certas de primeira. Para passar de fase: 3 aprovadas seguidas.").assertExists()
        regra.onNodeWithText("Sem metrônomo: o app espera cada nota.").assertExists()
        regra.onNodeWithText("Se errar, siga em frente, sem voltar: o app acompanha você.").assertExists()
        regra.onNodeWithText("Comece quando quiser, pelo dó.").assertDoesNotExist()
        tocarEm("Começar")
        esperar("Repetição 1 de 4")
        regra.onNodeWithText("Fase 1 · Reconhecimento").assertExists()
        regra.onNodeWithText("Mão direita").assertExists()
        regra.onNodeWithText("Nota 1 de 8").assertExists()
        regra.onNodeWithText("Comece quando quiser, pelo dó.").assertExists()
    }

    @Test
    fun `do Inicio ao Relatorio, girando o celular no meio, aprovada e 1 de 3`() {
        comecarFase1()
        tocar(1, ate = 12)
        regra.onNodeWithText("Repetição 2 de 4").assertExists()
        regra.onNodeWithText("Nota 5 de 8").assertExists()

        // "Gira o celular": a interface sai e, enquanto está fora, o aluno continua tocando; a
        // execução segue no ViewModel, com um só coletor dos blocos.
        naTela = false
        regra.waitForIdle()
        tocar(1, de = 12, ate = 20)
        naTela = true
        regra.waitForIdle()
        regra.onNodeWithText("Repetição 3 de 4").assertExists()
        regra.onNodeWithText("Nota 5 de 8").assertExists()

        tocar(1, de = 20)
        esperar("Aprovada")
        // 32 de 32: nenhuma nota se perdeu nem chegou em dobro com o giro.
        regra.onNodeWithText("32 de 32 notas certas de primeira.").assertExists()
        assertTrue("o Relatório mantém a tela acesa: o aluno está ao piano", vista.keepScreenOn)
        regra.onAllNodesWithText("Algumas notas foram tocadas de novo", substring = true).assertCountEquals(0)
        regra.onNodeWithText("Aprovadas seguidas: 1 de 3").performScrollTo()
        val salva = repositorio.execucoes.single()
        assertEquals(SituacaoDaExecucao.Aprovada, salva.situacao)
        assertEquals(0, salva.resumo.repeticoesIgnoradas)
        // Cada tecla é um bloco ao abaixar e outro ao soltar; a gravação para na última nota certa,
        // antes de a última tecla subir: 63 blocos, nenhum em dobro.
        val brutos = checkNotNull(runBlocking { repositorio.eventosBrutos(salva.id) })
        assertEquals(63, FormatoMidiBruto.decodificar(brutos).blocos.size)

        // Fase não concluída: De novo (direto no Tocando da mesma fase) e Voltar ao Início.
        regra.onNodeWithText("Voltar ao Início").assertExists()
        tocarEm("De novo")
        esperar("Repetição 1 de 4")
    }

    @Test
    fun `o piano desconecta no meio, e Comecar de novo so com ele de volta`() {
        comecarFase1()
        tocar(1, ate = 12)
        piano.desconectar()
        esperar(
            "O piano desconectou na 2ª repetição. Esta execução não conta, nem a favor nem contra. " +
                "Quando ele voltar, toque em Começar de novo.",
        )
        regra.onNodeWithText("Começar de novo").performScrollTo().assertIsNotEnabled()
        regra.onNodeWithText("Voltar ao Início").assertExists()
        // Só a linha do estado do piano, sem a ajuda do cabo.
        regra.onNodeWithText("Se o piano não aparecer:").assertDoesNotExist()
        regra.waitUntil(timeoutMillis = 5_000) { repositorio.execucoes.isNotEmpty() }
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), repositorio.execucoes.single().situacao)

        piano.conectar()
        regra.waitForIdle()
        regra.onNodeWithText("Começar de novo").performScrollTo().assertIsEnabled()
        tocarEm("Começar de novo")
        esperar("Repetição 1 de 4")
    }

    @Test
    fun `Parar descarta e volta para a Preparacao, e Voltar leva ao Inicio`() {
        comecarFase1()
        tocar(1, ate = 5)
        tocarEm("Parar")
        esperar("Quando estiver pronto, toque em Começar.")
        regra.onNodeWithText("Repetição 1 de 4").assertDoesNotExist()
        tocarEm("Voltar")
        esperar("Aprovadas seguidas: 0 de 3")
        assertEquals(0, repositorio.execucoes.size)
    }
}
