package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.Recursos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A fase atual de um mundo, calculada a partir das execuções (sem tabela de progresso). */
class ProgressoDoMundoTest {

    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))

    private val A = RegistroDeExecucao(SituacaoDaExecucao.Aprovada)
    private val R = RegistroDeExecucao(SituacaoDaExecucao.Reprovada)
    private val PERDEU = RegistroDeExecucao(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS))
    private val CONCLUIU = RegistroDeExecucao(SituacaoDaExecucao.Aprovada, concluiuAFase = true)
    private val concluida = listOf(A, A, CONCLUIU)

    private fun faseAtual(vararg historico: Pair<Int, List<RegistroDeExecucao>>): Int =
        progressao.progresso(mapOf(*historico)).faseAtual.numero

    @Test
    fun `sem execucoes, a fase 1`() {
        val progresso = progressao.progresso(emptyMap())
        assertEquals(progressao.fase(1), progresso.faseAtual)
        assertEquals((1..3).associateWith { SituacaoDaFase(0, 0, 3, false) }, progresso.situacoes)
        assertFalse(progresso.ultimaFaseConcluida)
    }

    @Test
    fun `a execucao com a marca de concluida passa para a fase seguinte`() {
        assertEquals(1, faseAtual(1 to listOf(A, A)))
        assertEquals(1, faseAtual(1 to listOf(A, A, A)), "sem a marca, não concluiu")
        assertEquals(2, faseAtual(1 to concluida))
        assertEquals(2, faseAtual(1 to listOf(A, A, PERDEU, CONCLUIU)))
        assertEquals(3, faseAtual(1 to concluida, 2 to listOf(R, R, A, A, CONCLUIU)))
    }

    @Test
    fun `fase concluida continua concluida mesmo reprovando depois`() {
        // O aluno voltou à fase 1 para consolidar e errou: continua na fase 2.
        val progresso = progressao.progresso(mapOf(1 to concluida + listOf(R, R), 2 to listOf(A)))
        assertEquals(2, progresso.faseAtual.numero)
        assertEquals(SituacaoDaFase(aprovadasSeguidas = 0, reprovadasSeguidas = 2, exigidas = 3, concluida = true), progresso.situacoes[1])
        assertEquals(SituacaoDaFase(aprovadasSeguidas = 1, reprovadasSeguidas = 0, exigidas = 3, concluida = false), progresso.situacoes[2])
    }

    @Test
    fun `a ultima fase concluida fica como atual`() {
        val progresso = progressao.progresso(mapOf(1 to concluida, 2 to concluida, 3 to concluida))
        assertEquals(3, progresso.faseAtual.numero)
        assertTrue(progresso.ultimaFaseConcluida)
    }

    @Test
    fun `a fase atual e a seguinte a maior fase concluida`() {
        // A regra só olha a maior fase concluída. Hoje não se chega à fase 2 sem concluir a 1;
        // nivelamento e recuo vão precisar de registro próprio.
        assertEquals(3, faseAtual(2 to concluida))
        assertEquals(3, faseAtual(1 to listOf(R), 2 to concluida))
    }

    @Test
    fun `fases que nao existem na progressao sao ignoradas`() {
        assertEquals(2, faseAtual(1 to concluida, 7 to concluida, 0 to concluida))
    }
}
