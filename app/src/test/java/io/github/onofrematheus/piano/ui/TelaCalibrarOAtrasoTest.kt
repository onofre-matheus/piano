package io.github.onofrematheus.piano.ui

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import io.github.onofrematheus.piano.ExtrasDeTeste
import io.github.onofrematheus.piano.calibracao.CalibracoesDeTeste
import io.github.onofrematheus.piano.calibracao.MetronomoDeTeste
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.fases.PianoDeTeste
import io.github.onofrematheus.piano.fases.RepositorioDeTeste
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A tela Calibrar o atraso de verdade (Compose, no Robolectric), a partir do Início: o metrônomo é o
 * [MetronomoDeTeste] (sem som), as teclas vêm do `FakeNoteSource` e as calibrações ficam em memória.
 * Os textos conferidos são os do `ux/telas.md`.
 */
@RunWith(RobolectricTestRunner::class)
class TelaCalibrarOAtrasoTest {

    @get:Rule
    val regra = createAndroidComposeRule<ComponentActivity>()

    private val mundo = Mundo.primeiro()
    private val piano = PianoDeTeste()
    private val metronomo = MetronomoDeTeste()
    private val calibracoes = CalibracoesDeTeste()

    /** A vista da interface, para saber se a tela fica acesa. */
    private lateinit var vista: View

    private object SemExtras : ExtrasDeTeste {
        override val eventos: Flow<MidiEvent> = emptyFlow()

        @Composable
        override fun Conteudo() {
            // Nada: a calibração não usa os extras.
        }
    }

    private val paraQue = "O som do celular sai com um pequeno atraso, e o piano leva um instante para avisar o app. " +
        "Medindo esse atraso, o app sabe se você tocou no tempo do metrônomo."

    private fun abrir() {
        regra.setContent {
            vista = LocalView.current
            PianoCoachUi(
                piano = piano,
                extrasDeTeste = SemExtras,
                versao = "build-42",
                execucoes = RepositorioDeTeste(),
                calibracoes = calibracoes,
                metronomo = metronomo,
                carregarMundo = { mundo },
            )
        }
    }

    private fun esperar(texto: String) {
        regra.waitUntil(timeoutMillis = 5_000) { regra.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tocarEm(botao: String) {
        regra.onNodeWithText(botao).performScrollTo().performClick()
        regra.waitForIdle()
    }

    /** Do Início às instruções da calibração. */
    private fun abrirACalibracao() {
        abrir()
        esperar("Atraso ainda não calibrado.")
        regra.onNodeWithText("Testar o piano").assertExists()
        tocarEm("Calibrar o atraso")
        esperar(paraQue)
    }

    @Test
    fun `do Inicio a calibracao medida, e o Inicio mostra o atraso`() {
        abrirACalibracao()
        regra.onNodeWithText("Atraso ainda não calibrado.").assertExists()
        regra.onNodeWithText(
            "Com fone ou caixa Bluetooth, o atraso é maior e muda de um aparelho para outro. " +
                "Sempre que trocar de fone, caixa ou alto-falante, calibre de novo.",
        ).performScrollTo()
        regra.onNodeWithText("Começar").performScrollTo().assertIsEnabled()
        assertFalse("antes de começar, a tela não precisa ficar acesa", vista.keepScreenOn)

        tocarEm("Começar")
        esperar("Contagem: só ouça.")
        regra.onNodeWithText("Qualquer tecla serve, uma vez a cada clique, até o último.").assertExists()
        regra.onNodeWithText("Parar").assertExists()
        assertTrue("durante a calibração, a tela fica acesa", vista.keepScreenOn)

        val sessao = metronomo.ultima
        sessao.avaliados()
        esperar("Agora toque junto com cada clique.")
        regra.onNodeWithText("Contagem: só ouça.").assertDoesNotExist()

        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        for (i in 2 until cliques.size) {
            piano.teclado.abaixar(60, cliques[i] + 42_000_000)
            regra.waitForIdle()
            piano.teclado.soltar(60, cliques[i] + 142_000_000)
            regra.waitForIdle()
        }
        sessao.terminar(cliques, SaidaDeAudio.FONE_COM_FIO)
        esperar("Atraso do seu celular: 42 ms.")
        regra.onNodeWithText("Saída do som: fone ou caixa com fio.").assertExists()
        regra.onNodeWithText("Variação dos seus toques: 0 ms (o app aceita até 30 ms).").assertExists()
        regra.onNodeWithText("Guardado. O app vai descontar esse atraso nas fases com metrônomo.").assertExists()
        regra.onNodeWithText("Calibrar de novo").performScrollTo().assertIsEnabled()
        assertFalse("com o resultado na tela, ela pode apagar", vista.keepScreenOn)
        assertEquals(42_000_000L, calibracoes.todas.single().calibracao.atrasoNs)

        tocarEm("Voltar")
        esperar("Atraso calibrado: 42 ms (fone ou caixa com fio).")
        regra.onNodeWithText("Calibrar o atraso").assertExists()
    }

    @Test
    fun `Comecar so com o piano conectado, e o piano desconectar no meio diz o que fazer`() {
        piano.desconectar()
        abrirACalibracao()
        regra.onNodeWithText("Começar").performScrollTo().assertIsNotEnabled()
        piano.conectar()
        regra.waitForIdle()
        regra.onNodeWithText("Começar").performScrollTo().assertIsEnabled()

        tocarEm("Começar")
        esperar("Contagem: só ouça.")
        piano.desconectar()
        esperar("O piano desconectou durante a calibração. Quando ele voltar, toque em Calibrar de novo.")
        regra.onNodeWithText("Não foi possível medir o atraso.").assertExists()
        assertTrue(metronomo.ultima.parada)
        regra.onNodeWithText("Calibrar de novo").performScrollTo().assertIsNotEnabled()
        piano.conectar()
        regra.waitForIdle()
        tocarEm("Calibrar de novo")
        esperar("Contagem: só ouça.")
        assertEquals(2, metronomo.sessoes.size)
    }

    @Test
    fun `o voltar do sistema durante a calibracao e o Parar, e depois volta ao Inicio`() {
        abrirACalibracao()
        tocarEm("Começar")
        esperar("Contagem: só ouça.")
        regra.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        esperar(paraQue)
        assertTrue(metronomo.ultima.parada)
        regra.onNodeWithText("A calibração parou", substring = true).assertDoesNotExist()

        regra.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        esperar("Atraso ainda não calibrado.")
        assertTrue(calibracoes.todas.isEmpty())
    }

    @Test
    fun `ir para o segundo plano para o metronomo, e a tela diz por que`() {
        abrirACalibracao()
        tocarEm("Começar")
        esperar("Contagem: só ouça.")
        regra.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertTrue("o som não continua sem a tela", metronomo.ultima.parada)
        regra.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        esperar("A calibração parou porque o app saiu da tela. Quando quiser, toque em Começar.")
        regra.onNodeWithText("Começar").performScrollTo().assertIsEnabled()
    }
}
