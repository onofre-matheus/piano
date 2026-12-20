package io.github.onofrematheus.piano.core.calibracao

import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica.Companion.RUIDO_DE_QUEM_TOCA_JUNTO
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica.Companion.RUIDO_ESPALHADO
import io.github.onofrematheus.piano.core.teste.REGRA_DA_CALIBRACAO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CalibracaoTest {

    private val sintetica = CalibracaoSintetica()
    private val regra = REGRA_DA_CALIBRACAO

    private fun aceita(teclas: List<Long>, semHorario: Set<Int> = emptySet()): ResultadoDaCalibracao.Aceita =
        assertIs<ResultadoDaCalibracao.Aceita>(calibrar(sintetica.medicao(teclas, semHorario), regra))

    private fun recusada(teclas: List<Long>, semHorario: Set<Int> = emptySet()): MotivoDaRecusa =
        assertIs<ResultadoDaCalibracao.Recusada>(calibrar(sintetica.medicao(teclas, semHorario), regra)).motivo

    private fun assertMs(esperadoMs: Double, ns: Long, toleranciaMs: Double = 0.001) {
        assertTrue(abs(ns / 1e6 - esperadoMs) <= toleranciaMs, "esperava $esperadoMs ms, veio ${ns / 1e6} ms")
    }

    @Test
    fun `a regra do progression json`() {
        assertEquals(RegraDeCalibracao(60, 2, 1, 8, 6, 30, -100, 400), regra)
        assertEquals(2, regra.grade().temposDeContagem)
        assertEquals(10, regra.grade().totalDeTempos)
    }

    @Test
    fun `quem toca junto num celular com 42 ms de atraso`() {
        val resultado = aceita(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO))
        // A mediana de 42 + (3, −2, 1, −4, 2, 0, −1, 4): 42,5 ms.
        assertMs(42.5, resultado.atrasoNs)
        assertMs(2.0, resultado.dispersaoNs)
        assertEquals(8, resultado.casados)
        assertEquals(8, resultado.cliques)
    }

    @Test
    fun `um aluno que chega sempre 120 ms depois tem o atraso de 120 ms`() {
        assertMs(120.0, aceita(sintetica.toques(120.0)).atrasoNs)
    }

    @Test
    fun `com fone Bluetooth, 250 ms de atraso sao aceitos`() {
        val resultado = aceita(sintetica.toques(250.0, RUIDO_DE_QUEM_TOCA_JUNTO))
        assertMs(250.5, resultado.atrasoNs)
    }

    @Test
    fun `quem antecipa um pouco tem atraso negativo, aceito`() {
        assertMs(-30.0, aceita(sintetica.toques(-30.0)).atrasoNs)
        assertMs(-100.0, aceita(sintetica.toques(-100.0)).atrasoNs)
    }

    @Test
    fun `teclas a mais nao mudam o resultado`() {
        val certas = sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO)
        val extras = buildList {
            // Tocou junto com a contagem.
            add(sintetica.cliques[0] + 40_000_000)
            add(sintetica.cliques[1] + 45_000_000)
            // Um acorde (duas teclas juntas) no 3º clique e um repique, 90 ms depois, no 5º.
            add(sintetica.cliqueAvaliado(2) + 43_000_000)
            add(sintetica.cliqueAvaliado(4) + 132_000_000)
            // Uma tecla esbarrada entre dois cliques, mais perto do seguinte.
            add(sintetica.cliqueAvaliado(5) + 600_000_000)
            // Uma tecla depois do último clique, longe dele.
            add(sintetica.cliqueAvaliado(7) + 700_000_000)
            // E antes de tudo.
            add(sintetica.cliques[0] - 2_000_000_000)
        }
        val sem = aceita(certas)
        val com = aceita(certas + extras)
        assertEquals(sem, com)
    }

    @Test
    fun `entrou no segundo clique e esqueceu um no meio, 6 de 8, e aceito`() {
        val resultado = aceita(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO, faltando = setOf(0, 5)))
        assertEquals(6, resultado.casados)
        assertEquals(8, resultado.cliques)
        assertMs(42.0, resultado.atrasoNs, toleranciaMs = 1.5)
    }

    @Test
    fun `com 3 cliques sem tecla, poucas teclas`() {
        assertEquals(
            MotivoDaRecusa.PoucasTeclas(casados = 5, cliques = 8, minimo = 6),
            recusada(sintetica.toques(42.0, faltando = setOf(0, 1, 7))),
        )
        assertEquals(MotivoDaRecusa.PoucasTeclas(0, 8, 6), recusada(emptyList()))
    }

    @Test
    fun `tocar so junto com a contagem nao conta`() {
        val naContagem = sintetica.cliques.take(2).map { it + 42_000_000 }
        assertEquals(MotivoDaRecusa.PoucasTeclas(0, 8, 6), recusada(naContagem))
    }

    @Test
    fun `teclas espalhadas demais sao recusadas, com a dispersao`() {
        val motivo = assertIs<MotivoDaRecusa.Espalhado>(recusada(sintetica.toques(42.0, RUIDO_ESPALHADO)))
        assertTrue(motivo.dispersaoNs > 30_000_000, "dispersão ${motivo.dispersaoNs}")
        assertEquals(30_000_000, motivo.maximaNs)
    }

    @Test
    fun `atraso fora da faixa e recusado`() {
        assertEquals(MotivoDaRecusa.AtrasoGrandeDemais(450_000_000, 400_000_000), recusada(sintetica.toques(450.0)))
        assertEquals(MotivoDaRecusa.AdiantadoDemais(-150_000_000, -100_000_000), recusada(sintetica.toques(-150.0)))
        // 400 ms ainda é aceito.
        assertMs(400.0, aceita(sintetica.toques(400.0)).atrasoNs)
    }

    @Test
    fun `sem o instante dos cliques, a recusa diz que o celular nao informou`() {
        val todos = (0 until 10).toSet()
        assertEquals(MotivoDaRecusa.SemHorarioDoSom(comHorario = 0, minimo = 6), recusada(sintetica.toques(42.0), semHorario = todos))
        // Três dos de tocar junto sem instante: sobram 5.
        assertEquals(MotivoDaRecusa.SemHorarioDoSom(5, 6), recusada(sintetica.toques(42.0), semHorario = setOf(3, 6, 9)))
    }

    @Test
    fun `cliques da contagem sem instante nao atrapalham, e dois avaliados sem instante deixam 6`() {
        val resultado = aceita(sintetica.toques(42.0), semHorario = setOf(0, 1, 4, 8))
        assertEquals(6, resultado.casados)
        assertMs(42.0, resultado.atrasoNs)
    }

    @Test
    fun `a medicao relativa ao primeiro clique da o mesmo resultado, e volta igual do JSON`() {
        val medicao = sintetica.medicao(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO) + (sintetica.cliques[0] - 300_000_000), semHorario = setOf(1))
        val relativa = medicao.relativa()
        assertEquals(0L, relativa.cliquesNs[0])
        assertEquals(null, relativa.cliquesNs[1])
        assertEquals(-300_000_000L, relativa.toquesNs[0])
        assertEquals(calibrar(medicao, regra), calibrar(relativa, regra))
        val json = medicao.paraJson()
        assertTrue(json.startsWith("{\"versao\":1,"), json)
        assertEquals(relativa, lerMedicaoDaCalibracao(json))
    }

    @Test
    fun `a medicao lida do banco recusa versao desconhecida e valores impossiveis`() {
        val json = sintetica.medicao(sintetica.toques(42.0)).paraJson()
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao(json.replace("\"versao\":1", "\"versao\":2")) }
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao(json.replace("\"tempos_de_contagem\":2", "\"tempos_de_contagem\":10")) }
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao("{}") }
    }

    @Test
    fun `a regra recusa numeros sem sentido`() {
        // A 80 BPM, meio intervalo é 375 ms: menor que os 400 ms aceitos.
        val erro = assertFailsWith<IllegalArgumentException> { regra.copy(bpm = 80) }
        assertTrue("meio intervalo" in erro.message.orEmpty(), erro.message)
        assertFailsWith<IllegalArgumentException> { regra.copy(atrasoMinimoMs = -600) }
        assertFailsWith<IllegalArgumentException> { regra.copy(minimoDeCliquesCasados = 9) }
        assertFailsWith<IllegalArgumentException> { regra.copy(minimoDeCliquesCasados = 0) }
        assertFailsWith<IllegalArgumentException> { regra.copy(dispersaoMaximaMs = 0) }
        assertFailsWith<IllegalArgumentException> { regra.copy(atrasoMinimoMs = 400) }
        assertFailsWith<IllegalArgumentException> { regra.copy(cliques = 1, minimoDeCliquesCasados = 1) }
    }
}
