package io.github.onofrematheus.piano.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.fases.RepositorioDeTeste
import io.github.onofrematheus.piano.fases.TelaDasFases
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A tela Início enquanto o bloco "Hoje" carrega e quando os exercícios não abrem. */
@RunWith(RobolectricTestRunner::class)
class TelaInicioTest {

    @get:Rule
    val regra = createComposeRule()

    private var inicio by mutableStateOf(TelaDasFases.Inicio(hoje = null))

    @Test
    fun `o titulo Hoje so aparece com o bloco, e nao aparece se os exercicios nao abrirem`() {
        regra.setContent {
            TelaInicio(EstadoDoPiano.Conectado("Piano de teste"), inicio, "build-42", aoAbrirFase = {}, aoTestarPiano = {}, aoCalibrar = {})
        }
        // Carregando: ainda não se sabe se é "Hoje" ou "Revisão".
        regra.onNodeWithText("Hoje").assertDoesNotExist()
        regra.onNodeWithText("Revisão").assertDoesNotExist()
        regra.onNodeWithText("Testar o piano").assertExists()

        inicio = TelaDasFases.Inicio(hoje = null, falhou = true)
        regra.waitForIdle()
        regra.onNodeWithText("Não foi possível abrir os exercícios. Feche o app e abra de novo.").assertExists()
        regra.onNodeWithText("Hoje").assertDoesNotExist()

        val mundo = Mundo.primeiro()
        inicio = TelaDasFases.Inicio(hoje = mundo.inicio(runBlocking { mundo.progresso(RepositorioDeTeste()) }))
        regra.waitForIdle()
        regra.onNodeWithText("Hoje").assertExists()
        regra.onNodeWithText("Fase 1 · Reconhecimento").assertExists()
    }
}
