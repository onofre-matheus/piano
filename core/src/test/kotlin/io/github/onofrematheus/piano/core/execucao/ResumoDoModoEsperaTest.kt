package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.MudancaDeOitava
import io.github.onofrematheus.piano.core.alinhamento.Ressincronia
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.alinhamento.ResumoDaSincronia
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao
import io.github.onofrematheus.piano.core.teste.Perturbacao.DedoFraco
import io.github.onofrematheus.piano.core.teste.Perturbacao.ErraESegue
import io.github.onofrematheus.piano.core.teste.Perturbacao.MaosDesencontradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.OitavaDeslocada
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResumoDoModoEsperaTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))

    private fun resultado(fase: Fase, vararg perturbacoes: Perturbacao): ResultadoModoEspera {
        val notas = gerarNotas(hanon1, fase.trecho, fase.maos)
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
        PerformanceSynth().tocar(notas, *perturbacoes).forEach { alinhador.receber(it) }
        return alinhador.resultado()
    }

    @Test
    fun `fase 1 com o 4o dedo da mao direita fraco e duas notas erradas`() {
        val fase1 = progressao.fase(1)
        val resultado = resultado(fase1, DedoFraco(Mao.DIREITA, dedo = 4, fator = 0.75), NotasErradas(setOf(9, 26)))
        val resumo = resumir(resultado, fase1)

        assertEquals(32, resumo.notas)
        assertEquals(30, resumo.acertadasNaPrimeira)
        assertEquals(resultado.acertoPrimeira, resumo.acertoPrimeira)
        assertEquals(mapOf(Mao.DIREITA to 30.0 / 32), resumo.acertoPrimeiraPorMao)
        assertEquals(mapOf(1 to 1.0, 2 to 7.0 / 8, 3 to 1.0, 4 to 7.0 / 8), resumo.acertoPrimeiraPorGrupo)
        assertEquals(2, resumo.notasErradas)
        assertEquals(60.0, resumo.forcaMediaPorDedo.getValue(Mao.DIREITA).getValue(4))
        assertEquals(80.0, resumo.forcaMediaPorDedo.getValue(Mao.DIREITA).getValue(3))
        assertEquals(resultado.coeficienteDeVariacaoDaForca, resumo.coeficienteDeVariacaoDaForca)
        assertNull(resumo.sincronia, "a fase 1 não informa a sincronia")

        assertEquals(resumo, lerResumoDoModoEspera(resumo.paraJson()))
    }

    @Test
    fun `fase 3 com as maos desencontradas leva a sincronia com alerta`() {
        val fase3 = progressao.fase(3)
        val resultado = resultado(fase3, MaosDesencontradas(atrasoMs = 200), OitavaDeslocada(Mao.ESQUERDA, -1))
        val resumo = resumir(resultado, fase3)

        val sincronia = assertNotNull(resumo.sincronia)
        assertEquals(32, sincronia.passosMedidos)
        assertEquals(200.0, sincronia.medianaMs)
        assertTrue(sincronia.alerta)
        assertEquals(setOf(Mao.DIREITA, Mao.ESQUERDA), resumo.forcaMediaPorDedo.keys)

        assertEquals(resumo, lerResumoDoModoEspera(resumo.paraJson()))
    }

    @Test
    fun `ida e volta com tudo preenchido nas duas maos`() {
        val resumo = ResumoDoModoEspera(
            notas = 65,
            acertadasNaPrimeira = 60,
            acertoPrimeiraPorMao = mapOf(Mao.DIREITA to 31.0 / 32, Mao.ESQUERDA to 29.0 / 33),
            acertoPrimeiraPorGrupo = mapOf(1 to 1.0, 2 to 0.75, 29 to 0.5),
            notasErradas = 7,
            teclasAntesDeComecar = 2,
            repeticoesIgnoradas = 3,
            mudancasDeOitava = listOf(MudancaDeOitava(Mao.ESQUERDA, 1, -1), MudancaDeOitava(Mao.DIREITA, 3, 2)),
            forcaMediaPorDedo = mapOf(Mao.DIREITA to mapOf(1 to 81.5, 4 to 60.25), Mao.ESQUERDA to mapOf(5 to 70.0)),
            coeficienteDeVariacaoDaForca = mapOf(Mao.DIREITA to 0.125, Mao.ESQUERDA to 0.0),
            sincronia = ResumoDaSincronia(passosMedidos = 17, medianaMs = 151.5, fracaoJuntos = 0.1, alerta = true),
        )
        assertEquals(resumo, lerResumoDoModoEspera(resumo.paraJson()))
        assertEquals(60.0 / 65, resumo.acertoPrimeira)
    }

    @Test
    fun `o json e versionado e legivel`() {
        val fase1 = progressao.fase(1)
        val json = resumir(resultado(fase1, NotasErradas(setOf(1))), fase1).paraJson()

        assertTrue(json.startsWith("{\"versao\":2,\"modo\":\"espera\",\"notas\":32,\"acertadas_na_primeira\":31,"), json)
        assertTrue("\"acerto_primeira_por_mao\":{\"direita\":0.96875}" in json, json)
        assertTrue("\"sincronia\":null" in json, json)
        assertTrue(json.endsWith(",\"ressincronias\":[]}"), json)
    }

    @Test
    fun `o resumo guarda cada ressincronia, com o passo, a repeticao e as notas perdidas`() {
        val fase1 = progressao.fase(1)
        // Dó, ré no lugar do mi, e segue (1ª repetição); na 3ª, erra o lá e pula o sol seguinte.
        val resultado = resultado(fase1, ErraESegue(setOf(1), desvioSemitons = -2), ErraESegue(setOf(20), pulaAsSeguintes = 1))
        val resumo = resumir(resultado, fase1)

        assertEquals(listOf(Ressincronia(grupo = 1, passo = 2, passosPerdidos = 1, notasPerdidas = 1), Ressincronia(3, 5, 2, 2)), resumo.ressincronias)
        assertEquals(32, resumo.notas)
        assertEquals(29, resumo.acertadasNaPrimeira)
        assertEquals(2, resumo.notasErradas)
        val json = resumo.paraJson()
        assertTrue(
            json.endsWith(
                "\"ressincronias\":[{\"grupo\":1,\"passo\":2,\"passos_perdidos\":1,\"notas_perdidas\":1}," +
                    "{\"grupo\":3,\"passo\":5,\"passos_perdidos\":2,\"notas_perdidas\":2}]}",
            ),
            json,
        )
        assertEquals(resumo, lerResumoDoModoEspera(json))
    }

    @Test
    fun `o resumo da versao 1, sem ressincronias, ainda e lido`() {
        val fase1 = progressao.fase(1)
        val resumo = resumir(resultado(fase1, NotasErradas(setOf(1))), fase1)
        val versao1 = resumo.paraJson().replace("\"versao\":2", "\"versao\":1").replace(",\"ressincronias\":[]", "")

        assertEquals(resumo, lerResumoDoModoEspera(versao1))
        // Na versão 1 o campo não existe; na 2, é obrigatório.
        assertFailsWith<DadosInvalidosException> { lerResumoDoModoEspera(resumo.paraJson().replace("\"versao\":2", "\"versao\":1")) }
        assertFailsWith<DadosInvalidosException> { lerResumoDoModoEspera(resumo.paraJson().replace(",\"ressincronias\":[]", "")) }
    }

    @Test
    fun `resumo de outra versao ou malformado e recusado`() {
        val fase1 = progressao.fase(1)
        val json = resumir(resultado(fase1), fase1).paraJson()

        val outraVersao = assertFailsWith<DadosInvalidosException> {
            lerResumoDoModoEspera(json.replace("\"versao\":2", "\"versao\":3").replace("\"notas\":32", "\"outro_campo\":32"))
        }
        assertEquals("Resumo da execução na versão 3; esta versão do app lê da 1 à 2", outraVersao.message)

        val faltando = assertFailsWith<DadosInvalidosException> { lerResumoDoModoEspera(json.replace(",\"notas_erradas\":0", "")) }
        assertTrue(faltando.message.orEmpty().startsWith("Resumo da execução inválido:"), faltando.message)

        val maoDesconhecida = assertFailsWith<DadosInvalidosException> { lerResumoDoModoEspera(json.replace("\"direita\"", "\"terceira\"")) }
        assertTrue("mão \"terceira\" desconhecida" in maoDesconhecida.message.orEmpty(), maoDesconhecida.message)

        val acertadasDemais = assertFailsWith<DadosInvalidosException> {
            lerResumoDoModoEspera(json.replace("\"acertadas_na_primeira\":32", "\"acertadas_na_primeira\":33"))
        }
        assertTrue("Acertadas na primeira fora de 0..32: 33" in acertadasDemais.message.orEmpty(), acertadasDemais.message)

        assertFailsWith<DadosInvalidosException> { lerResumoDoModoEspera("não é json") }
        assertFailsWith<DadosInvalidosException> { lerResumoDoModoEspera("{}") }
    }
}
