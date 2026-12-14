package io.github.onofrematheus.piano.fases

import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.sessao.Mundo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * As telas das fases ligadas ao `:core` e ao piano, sem a interface: Início, Preparação, Tocando e
 * Relatório, com o teclado de teste e as execuções salvas em memória.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FluxoDasFasesTest {

    private val mundo = Mundo.primeiro()
    private val piano = PianoDeTeste()
    private val repositorio = RepositorioDeTeste()

    /** O relógio de verdade (os blocos do teclado usam `System.nanoTime()`), que o teste pode adiantar. */
    private class RelogioAdiantavel : Relogio {
        var adiantadoNs = 0L
        override fun agoraNs(): Long = System.nanoTime() + adiantadoNs
        override fun agoraEpochMs(): Long = 1_765_500_000_000
    }

    private val relogio = RelogioAdiantavel()

    private fun TestScope.fluxo(): FluxoDasFases = FluxoDasFases(
        escopo = backgroundScope,
        piano = piano,
        repositorio = repositorio,
        carregarMundo = { mundo },
        versaoDoApp = "build-42",
        relogio = relogio,
        io = StandardTestDispatcher(testScheduler),
    ).also { runCurrent() }

    /** Toca as notas [de] até [ate] (exclusive) da fase [numero], deixando o app receber cada evento. */
    private fun TestScope.tocar(numero: Int, de: Int = 0, ate: Int = Int.MAX_VALUE) {
        val notas = mundo.notas(mundo.progressao.fase(numero))
        for (nota in notas.subList(de, minOf(ate, notas.size))) piano.tocar(nota.alturaMidi) { runCurrent() }
    }

    private inline fun <reified T : TelaDasFases> FluxoDasFases.tela(): T {
        val tela = tela.value
        assertTrue("esperava ${T::class.simpleName}, veio $tela", tela is T)
        return tela as T
    }

    @Test
    fun `do Inicio ao Relatorio com 32 notas certas, aprovada e 1 de 3`() = runTest {
        val fluxo = fluxo()
        val hoje = checkNotNull(fluxo.tela<TelaDasFases.Inicio>().hoje)
        assertEquals("Fase 1 · Reconhecimento", hoje.faseAtual?.texto)
        assertEquals("Aprovadas seguidas: 0 de 3", hoje.progresso)

        fluxo.prepararFase(1)
        runCurrent()
        val preparacao = fluxo.tela<TelaDasFases.Preparacao>()
        assertEquals("Comece quando quiser, pelo dó.", preparacao.texto.comece)

        fluxo.comecar()
        assertEquals(TelaDasFases.Tocando(1, "Fase 1 · Mão direita", "Repetição 1 de 4", "Comece quando quiser, pelo dó."), fluxo.tela.value)
        tocar(1, ate = 9)
        assertEquals(TelaDasFases.Tocando(1, "Fase 1 · Mão direita", "Repetição 2 de 4", null), fluxo.tela.value)
        tocar(1, de = 9)
        runCurrent()

        val relatorio = fluxo.tela<TelaDasFases.Relatorio>().relatorio
        assertEquals("Aprovada", relatorio.titulo)
        assertEquals(listOf("32 de 32 notas de primeira."), relatorio.resumo)
        assertEquals(listOf("Aprovadas seguidas: 1 de 3"), relatorio.progresso)
        assertEquals(listOf<SituacaoDaExecucao>(SituacaoDaExecucao.Aprovada), repositorio.execucoes.map { it.situacao })
        assertEquals("build-42", repositorio.execucoes.single().metadados.versaoDoApp)
        assertEquals("Piano de teste", repositorio.execucoes.single().metadados.aparelhoMidi)

        // Continuar: a Preparação da fase atual, ainda a 1. Voltar: o Início com o 1 de 3.
        fluxo.continuar()
        runCurrent()
        assertEquals(1, fluxo.tela<TelaDasFases.Preparacao>().fase)
        fluxo.voltar()
        runCurrent()
        assertEquals("Aprovadas seguidas: 1 de 3", fluxo.tela<TelaDasFases.Inicio>().hoje?.progresso)
    }

    @Test
    fun `De novo vai direto ao Tocando, e a terceira aprovada leva o Continuar a fase 2`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        repeat(3) { vez ->
            if (vez > 0) {
                fluxo.deNovo()
                assertEquals("Repetição 1 de 4", fluxo.tela<TelaDasFases.Tocando>().repeticao)
            }
            tocar(1)
            runCurrent()
        }
        assertEquals(listOf("Fase 1 concluída. Próxima: Fase 2 · Espelho."), fluxo.tela<TelaDasFases.Relatorio>().relatorio.progresso)
        fluxo.continuar()
        runCurrent()
        val fase2 = fluxo.tela<TelaDasFases.Preparacao>()
        assertEquals(2, fase2.fase)
        assertEquals("Fase 2 · Espelho", fase2.texto.titulo)
    }

    @Test
    fun `o piano desconecta no meio, a execucao nao conta, e Comecar de novo so com o piano de volta`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 12)
        piano.desconectar()
        runCurrent()
        assertEquals(
            TelaDasFases.Interrompida(
                1,
                "Fase 1 · Mão direita",
                "O piano desconectou na 2ª repetição. Esta execução não conta, nem a favor nem contra. " +
                    "Quando ele voltar, toque em Começar de novo.",
            ),
            fluxo.tela.value,
        )
        val salva = repositorio.execucoes.single()
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), salva.situacao)
        assertEquals(12, salva.resumo.notas)

        fluxo.comecarDeNovo()
        fluxo.tela<TelaDasFases.Interrompida>()
        piano.conectar()
        fluxo.comecarDeNovo()
        assertEquals("Repetição 1 de 4", fluxo.tela<TelaDasFases.Tocando>().repeticao)
        tocar(1)
        runCurrent()
        assertEquals(listOf("Aprovadas seguidas: 1 de 3"), fluxo.tela<TelaDasFases.Relatorio>().relatorio.progresso)
    }

    @Test
    fun `blocos que nao chegam interrompem na hora`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 3)
        // 80 blocos de uma vez: o buffer do teclado (64) transborda antes de o app ler.
        repeat(40) { piano.tocar(60) {} }
        runCurrent()
        assertEquals(
            "Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra: " +
                "você continua com 0 de 3. Quando quiser, toque em Começar de novo.",
            fluxo.tela<TelaDasFases.Interrompida>().texto,
        )
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS), repositorio.execucoes.single().situacao)
    }

    @Test
    fun `Parar descarta sem salvar e volta para a Preparacao`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 20)
        fluxo.parar()
        assertEquals(null, fluxo.tela<TelaDasFases.Preparacao>().aviso)
        tocar(1, de = 20)
        runCurrent()
        fluxo.tela<TelaDasFases.Preparacao>()
        assertTrue(repositorio.execucoes.isEmpty())

        // O voltar do sistema no Tocando também é Parar.
        fluxo.comecar()
        fluxo.voltar()
        fluxo.tela<TelaDasFases.Preparacao>()
    }

    @Test
    fun `passou de 10 minutos, encerra, descarta e volta para a Preparacao com o aviso`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 5)
        relogio.adiantadoNs = 10 * 60_000_000_000L
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(
            "A execução passou de 10 minutos e foi encerrada. Faça uma pausa e comece de novo quando quiser.",
            fluxo.tela<TelaDasFases.Preparacao>().aviso,
        )
        assertTrue(repositorio.execucoes.isEmpty())
    }

    @Test
    fun `sem piano, Comecar nao faz nada`() = runTest {
        piano.desconectar()
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        fluxo.tela<TelaDasFases.Preparacao>()
    }

    @Test
    fun `se salvar falhar, a tela diz que nao salvou`() = runTest {
        repositorio.falhar = true
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1)
        runCurrent()
        assertEquals(TelaDasFases.NaoSalvou(1, "Fase 1 · Mão direita"), fluxo.tela.value)
        fluxo.voltar()
        runCurrent()
        fluxo.tela<TelaDasFases.Inicio>()
    }

    @Test
    fun `com as tres fases concluidas, o Inicio oferece revisar e o Continuar volta ao Inicio`() = runTest {
        val fluxo = fluxo()
        for (numero in 1..3) {
            fluxo.prepararFase(numero)
            runCurrent()
            fluxo.comecar()
            tocar(numero)
            runCurrent()
            repeat(2) {
                fluxo.deNovo()
                tocar(numero)
                runCurrent()
            }
        }
        assertEquals(
            listOf("Fase 3 concluída.", "Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta."),
            fluxo.tela<TelaDasFases.Relatorio>().relatorio.progresso,
        )
        fluxo.continuar()
        runCurrent()
        val hoje = checkNotNull(fluxo.tela<TelaDasFases.Inicio>().hoje)
        assertEquals(null, hoje.faseAtual)
        assertEquals(listOf(1, 2, 3), hoje.revisar.map { it.numero })
    }
}
