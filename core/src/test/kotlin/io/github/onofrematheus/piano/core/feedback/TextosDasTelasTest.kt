package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.model.Trecho
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao.Aprovada
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.progressao.progresso
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Os textos das telas Início e Preparação, e as linhas de fase e progresso. */
class TextosDasTelasTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))
    private val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))

    private val concluiu = RegistroDeExecucao(Aprovada, concluiuAFase = true)

    @Test
    fun `o bloco Hoje do Inicio mostra a fase atual e as aprovadas seguidas`() {
        val nenhuma = textos.inicio(1, hanon1, progressao.progresso(emptyMap()), progressao.fases)
        assertEquals(
            TextoDoInicio(
                mundo = "Mundo 1 · Hanon nº 1",
                faseAtual = OpcaoDeFase(1, "Fase 1 · Reconhecimento"),
                maos = "Mão direita",
                progresso = "Aprovadas seguidas: 0 de 3",
                todasConcluidas = null,
                revisar = emptyList(),
            ),
            nenhuma,
        )

        val naFase3 = progressao.progresso(mapOf(1 to listOf(concluiu), 2 to listOf(concluiu), 3 to listOf(RegistroDeExecucao(Aprovada))))
        val inicio = textos.inicio(1, hanon1, naFase3, progressao.fases)
        assertEquals(OpcaoDeFase(3, "Fase 3 · Encaixe"), inicio.faseAtual)
        assertEquals("Mãos juntas", inicio.maos)
        assertEquals("Aprovadas seguidas: 1 de 3", inicio.progresso)
    }

    @Test
    fun `com as fases todas concluidas, o Inicio oferece revisar cada uma`() {
        val todas = progressao.progresso(mapOf(1 to listOf(concluiu), 2 to listOf(concluiu), 3 to listOf(concluiu)))
        val inicio = textos.inicio(1, hanon1, todas, progressao.fases)
        assertNull(inicio.faseAtual)
        assertNull(inicio.maos)
        assertNull(inicio.progresso)
        assertEquals("Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta.", inicio.todasConcluidas)
        assertEquals(listOf(1, 2, 3), inicio.revisar)
    }

    @Test
    fun `a linha do progresso`() {
        assertEquals("Aprovadas seguidas: 2 de 3", textos.linhaDoProgresso(SituacaoDaFase(2, 0, 3, concluida = false)))
        // A regra mudou (execucoes_seguidas baixou) e a fase ainda não foi concluída: a próxima conclui.
        assertEquals(
            "Você tem 3 aprovadas seguidas e a fase agora pede 2: a próxima aprovada conclui a fase.",
            textos.linhaDoProgresso(SituacaoDaFase(3, 0, 2, concluida = false)),
        )
        assertEquals("Revisão: esta fase já está concluída.", textos.linhaDoProgresso(SituacaoDaFase(1, 0, 3, concluida = true)))
    }

    @Test
    fun `a Preparacao diz o que tocar no livro, como aprovar, sem metronomo, o que fazer ao errar e como tocar`() {
        val fase1 = progressao.fase(1)
        val notas = gerarNotas(hanon1, fase1.trecho, fase1.maos)
        assertEquals(
            TextoDaPreparacao(
                titulo = "Fase 1 · Reconhecimento",
                maos = "Mão direita",
                revisao = null,
                oQueTocar = "No livro: só as 8 primeiras notas, 4 vezes seguidas. Depois da 8ª, volte à primeira, sem seguir para as " +
                    "próximas notas do livro.",
                paraAprovar = "Aprovada: pelo menos 31 das 32 notas certas de primeira. Para passar de fase: 3 aprovadas seguidas.",
                semMetronomo = "Sem metrônomo: o app espera cada nota.",
                seErrar = "Se errar, siga em frente, sem voltar: o app acompanha você.",
                contraTensao = "Devagar, sem pressa. Dedos perto das teclas, punho e ombros soltos. Depois de tocar, deixe a " +
                    "tecla subir; não precisa apertar o fundo.",
                quandoPronto = "Quando estiver pronto, toque em Começar.",
            ),
            textos.preparacao(fase1, hanon1, notas, SituacaoDaFase(0, 0, 3, concluida = false)),
        )
        val fase3 = progressao.fase(3)
        val notas3 = gerarNotas(hanon1, fase3.trecho, fase3.maos)
        assertEquals(
            "Aprovada: pelo menos 61 das 64 notas certas de primeira, somando as duas mãos. Para passar de fase: 3 aprovadas seguidas.",
            textos.preparacao(fase3, hanon1, notas3, SituacaoDaFase(1, 0, 3, concluida = false)).paraAprovar,
        )
        val revisao = textos.preparacao(fase3, hanon1, notas3, SituacaoDaFase(0, 0, 3, concluida = true))
        assertEquals("Fase 3 · Encaixe", revisao.titulo)
        assertEquals("Mãos juntas", revisao.maos)
        assertEquals("Revisão: esta fase já está concluída.", revisao.revisao)
        assertNull(revisao.paraAprovar, "na revisão não há fase a passar")
        assertEquals(CabecalhoDaFase("Fase 3 · Encaixe", "Mãos juntas"), textos.cabecalho(fase3))
        assertEquals(CabecalhoDaFase("Fase 2 · Espelho", "Mão esquerda"), textos.cabecalho(progressao.fase(2)))
        assertEquals("Comece quando quiser, pelo dó.", textos.comece(notas))
    }

    @Test
    fun `os textos do modo espera so existem para o trecho do primeiro grupo`() {
        val subida = progressao.fase(1).copy(trecho = Trecho.Subida)
        val erro = assertFailsWith<IllegalArgumentException> {
            textos.preparacao(subida, hanon1, gerarNotas(hanon1, subida.trecho, subida.maos), SituacaoDaFase(0, 0, 3, false))
        }
        assertEquals(true, erro.message?.contains("primeiro_grupo"))
    }
}
