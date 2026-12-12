package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.Recursos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A fase atual de um mundo, calculada a partir das execuções (sem tabela de progresso). */
class ProgressoDoMundoTest {

    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))

    private fun faseAtual(vararg historico: Pair<Int, List<Boolean>>): Int = progressao.progresso(mapOf(*historico)).faseAtual.numero

    private val aprovadas3 = listOf(true, true, true)

    @Test
    fun `sem execucoes, a fase 1`() {
        val progresso = progressao.progresso(emptyMap())
        assertEquals(progressao.fase(1), progresso.faseAtual)
        assertEquals((1..3).associateWith { SituacaoDaFase(0, 3, false) }, progresso.situacoes)
        assertFalse(progresso.ultimaFaseConcluida)
    }

    @Test
    fun `tres aprovadas seguidas passam para a fase seguinte`() {
        assertEquals(1, faseAtual(1 to listOf(true, true)))
        assertEquals(1, faseAtual(1 to listOf(true, true, false, true, true)))
        assertEquals(2, faseAtual(1 to listOf(false, true, true, true)))
        assertEquals(3, faseAtual(1 to aprovadas3, 2 to listOf(false, false, true, true, true)))
    }

    @Test
    fun `fase concluida continua concluida mesmo reprovando depois`() {
        // O aluno voltou à fase 1 para consolidar e errou: continua na fase 2.
        val progresso = progressao.progresso(mapOf(1 to aprovadas3 + listOf(false, false), 2 to listOf(true)))
        assertEquals(2, progresso.faseAtual.numero)
        assertEquals(SituacaoDaFase(aprovadasSeguidas = 0, exigidas = 3, concluida = true), progresso.situacoes[1])
        assertEquals(SituacaoDaFase(aprovadasSeguidas = 1, exigidas = 3, concluida = false), progresso.situacoes[2])
    }

    @Test
    fun `a ultima fase concluida fica como atual`() {
        val progresso = progressao.progresso(mapOf(1 to aprovadas3, 2 to aprovadas3, 3 to aprovadas3))
        assertEquals(3, progresso.faseAtual.numero)
        assertTrue(progresso.ultimaFaseConcluida)
    }

    @Test
    fun `conta a partir da maior fase concluida`() {
        // Pular fases (nivelamento, transferência entre mundos) não prende o aluno na fase 1.
        assertEquals(3, faseAtual(2 to aprovadas3))
        assertEquals(3, faseAtual(1 to listOf(false), 2 to aprovadas3))
    }

    @Test
    fun `fases que nao existem na progressao sao ignoradas`() {
        assertEquals(2, faseAtual(1 to aprovadas3, 7 to aprovadas3, 0 to aprovadas3))
    }
}
