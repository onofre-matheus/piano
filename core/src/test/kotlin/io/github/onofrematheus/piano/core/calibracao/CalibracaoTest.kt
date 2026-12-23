package io.github.onofrematheus.piano.core.calibracao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.feedback.atrasoMedido
import io.github.onofrematheus.piano.core.feedback.lerTextosDeFeedback
import io.github.onofrematheus.piano.core.feedback.motivoDaRecusa
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica.Companion.RUIDO_DE_QUEM_TOCA_JUNTO
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica.Companion.RUIDO_ESPALHADO
import io.github.onofrematheus.piano.core.teste.REGRA_DA_CALIBRACAO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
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
        assertEquals(RegraDeCalibracao(60, 2, 2, 12, 9, 30, -80, 150, 50), regra)
        assertEquals(4, regra.grade().temposDeContagem)
        assertEquals(16, regra.grade().totalDeTempos)
        // 0,5 s de silêncio, 15 s do primeiro ao último clique e meio segundo depois dele.
        assertEquals(16, regra.duracaoS())
    }

    @Test
    fun `quem toca junto num celular com 42 ms de atraso`() {
        val resultado = aceita(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO))
        // A mediana de 42 + (3, −2, 1, −4, 2, 0, −1, 4, −3, 2, −1, 1): 42,5 ms; desvios em volta dela, 1,5 ms.
        assertMs(42.5, resultado.atrasoNs)
        assertMs(1.5, resultado.dispersaoNs)
        assertEquals(12, resultado.casados)
        assertEquals(12, resultado.cliques)
    }

    @Test
    fun `um aluno que chega sempre 120 ms depois tem o atraso de 120 ms`() {
        assertMs(120.0, aceita(sintetica.toques(120.0)).atrasoNs)
    }

    @Test
    fun `150 ms ainda e aceito, que e o teto para todas as saidas`() {
        assertMs(150.0, aceita(sintetica.toques(150.0)).atrasoNs)
        assertEquals(MotivoDaRecusa.AtrasoGrandeDemais(151_000_000, 150_000_000), recusada(sintetica.toques(151.0)))
    }

    @Test
    fun `quem espera ouvir o clique para tocar, 250 ms depois, e recusado`() {
        // O tempo de reação a um som fica por volta de 200 a 250 ms: não é atraso do celular.
        assertEquals(
            MotivoDaRecusa.AtrasoGrandeDemais(250_500_000, 150_000_000),
            recusada(sintetica.toques(250.0, RUIDO_DE_QUEM_TOCA_JUNTO)),
        )
    }

    @Test
    fun `quem antecipa um pouco tem atraso negativo, aceito`() {
        assertMs(-30.0, aceita(sintetica.toques(-30.0)).atrasoNs)
        assertMs(-80.0, aceita(sintetica.toques(-80.0)).atrasoNs)
    }

    @Test
    fun `teclas a mais nao mudam o resultado`() {
        val certas = sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO)
        val extras = buildList {
            // Tocou junto com a contagem.
            for (k in 0 until 4) add(sintetica.cliques[k] + 40_000_000)
            // Um acorde (duas teclas juntas) no 3º clique e um repique, 90 ms depois, no 5º.
            add(sintetica.cliqueAvaliado(2) + 43_000_000)
            add(sintetica.cliqueAvaliado(4) + 132_000_000)
            // Uma tecla esbarrada entre dois cliques, mais perto do seguinte.
            add(sintetica.cliqueAvaliado(5) + 600_000_000)
            // Uma tecla depois do último clique, longe dele.
            add(sintetica.cliqueAvaliado(11) + 700_000_000)
            // E antes de tudo.
            add(sintetica.cliques[0] - 2_000_000_000)
        }
        val sem = aceita(certas)
        val com = aceita(certas + extras)
        assertEquals(sem, com)
    }

    @Test
    fun `entrou no segundo clique e esqueceu dois no meio, 9 de 12, e aceito`() {
        val resultado = aceita(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO, faltando = setOf(0, 5, 9)))
        assertEquals(9, resultado.casados)
        assertEquals(12, resultado.cliques)
        assertMs(42.0, resultado.atrasoNs, toleranciaMs = 1.5)
    }

    @Test
    fun `com 4 cliques sem tecla, poucas teclas`() {
        assertEquals(
            MotivoDaRecusa.PoucasTeclas(casados = 8, cliques = 12, minimo = 9),
            recusada(sintetica.toques(42.0, faltando = setOf(0, 1, 7, 11))),
        )
        assertEquals(MotivoDaRecusa.PoucasTeclas(0, 12, 9), recusada(emptyList()))
    }

    @Test
    fun `tocar so junto com a contagem nao conta`() {
        val naContagem = sintetica.cliques.take(4).map { it + 42_000_000 }
        assertEquals(MotivoDaRecusa.PoucasTeclas(0, 12, 9), recusada(naContagem))
    }

    @Test
    fun `teclas espalhadas demais sao recusadas, com a dispersao`() {
        val motivo = assertIs<MotivoDaRecusa.Espalhado>(recusada(sintetica.toques(42.0, RUIDO_ESPALHADO)))
        assertTrue(motivo.dispersaoNs > 30_000_000, "dispersão ${motivo.dispersaoNs}")
        assertEquals(30_000_000, motivo.maximaNs)
    }

    @Test
    fun `a dispersao e comparada arredondada, como aparece no texto`() {
        // ±30,3 ms em volta de 42 ms: dispersão de 30,3 ms, que aparece como 30, e o app aceita até 30.
        val borda = aceita(sintetica.toques(42.0, listOf(30.3, -30.3)))
        assertMs(30.3, borda.dispersaoNs)
        // ±30,6 ms: aparece como 31, recusada.
        val motivo = assertIs<MotivoDaRecusa.Espalhado>(recusada(sintetica.toques(42.0, listOf(30.6, -30.6))))
        assertMs(30.6, motivo.dispersaoNs)
        val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))
        val texto = textos.motivoDaRecusa(motivo, SaidaDeAudio.ALTO_FALANTE)
        assertTrue("31 milésimos de segundo, e o app aceita até 30." in texto, texto)
        assertEquals(31, msArredondados(motivo.dispersaoNs))
    }

    @Test
    fun `o atraso e comparado arredondado, como aparece no texto`() {
        val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))
        // 150,4 ms aparece como 150, e o app aceita até 150.
        val depois = aceita(sintetica.toques(150.4))
        assertMs(150.4, depois.atrasoNs)
        assertEquals("Atraso calibrado: 150 ms depois do clique.", textos.atrasoMedido(depois, SaidaDeAudio.ALTO_FALANTE).atraso)
        // 150,6 ms aparece como 151: recusado.
        val tarde = assertIs<MotivoDaRecusa.AtrasoGrandeDemais>(recusada(sintetica.toques(150.6)))
        assertMs(150.6, tarde.atrasoNs)
        val textoTarde = textos.motivoDaRecusa(tarde, SaidaDeAudio.ALTO_FALANTE)
        assertTrue("151 milésimos de segundo depois" in textoTarde, textoTarde)
        // −80,4 ms aparece como "80 antes", e o app aceita até 80 antes.
        val antes = aceita(sintetica.toques(-80.4))
        assertMs(-80.4, antes.atrasoNs)
        assertEquals("Atraso calibrado: 80 ms antes do clique.", textos.atrasoMedido(antes, SaidaDeAudio.ALTO_FALANTE).atraso)
        // −80,6 ms aparece como "81 antes": recusado.
        val adiantado = assertIs<MotivoDaRecusa.AdiantadoDemais>(recusada(sintetica.toques(-80.6)))
        assertMs(-80.6, adiantado.atrasoNs)
        val textoAdiantado = textos.motivoDaRecusa(adiantado, SaidaDeAudio.ALTO_FALANTE)
        assertTrue("81 milésimos de segundo antes" in textoAdiantado, textoAdiantado)
    }

    @Test
    fun `o atraso fora da faixa vem antes do espalhado, porque trata a causa`() {
        // Quem espera ouvir o clique costuma também espalhar: o texto fala do atraso.
        assertEquals(
            MotivoDaRecusa.AtrasoGrandeDemais(230_000_000, 150_000_000),
            recusada(sintetica.toques(230.0, listOf(45.0, -45.0))),
        )
        assertEquals(
            MotivoDaRecusa.AdiantadoDemais(-120_000_000, -80_000_000),
            recusada(sintetica.toques(-120.0, listOf(45.0, -45.0))),
        )
        // Na faixa, os mesmos toques espalhados são recusados por espalhar.
        assertEquals(MotivoDaRecusa.Espalhado(45_000_000, 30_000_000), recusada(sintetica.toques(42.0, listOf(45.0, -45.0))))
    }

    @Test
    fun `ms arredondados como na tela, meio para longe do zero`() {
        assertEquals(30, msArredondados(30_400_000))
        assertEquals(31, msArredondados(30_500_000))
        assertEquals(-13, msArredondados(-12_500_000))
        assertEquals(-12, msArredondados(-12_400_000))
        assertEquals(0, msArredondados(-400_000))
        assertEquals(0, msArredondados(0))
    }

    @Test
    fun `atraso fora da faixa e recusado`() {
        assertEquals(MotivoDaRecusa.AtrasoGrandeDemais(200_000_000, 150_000_000), recusada(sintetica.toques(200.0)))
        assertEquals(MotivoDaRecusa.AdiantadoDemais(-100_000_000, -80_000_000), recusada(sintetica.toques(-100.0)))
    }

    @Test
    fun `sem o instante dos cliques, a recusa diz que o celular nao informou`() {
        val todos = (0 until 16).toSet()
        assertEquals(MotivoDaRecusa.SemHorarioDoSom(comHorario = 0, minimo = 9), recusada(sintetica.toques(42.0), semHorario = todos))
        // Quatro dos de tocar junto sem instante: sobram 8.
        assertEquals(MotivoDaRecusa.SemHorarioDoSom(8, 9), recusada(sintetica.toques(42.0), semHorario = setOf(4, 7, 10, 15)))
    }

    @Test
    fun `cliques da contagem sem instante nao atrapalham, e tres avaliados sem instante deixam 9`() {
        val resultado = aceita(sintetica.toques(42.0), semHorario = setOf(0, 1, 2, 3, 5, 9, 14))
        assertEquals(9, resultado.casados)
        assertMs(42.0, resultado.atrasoNs)
    }

    @Test
    fun `se a saida do som mudou no meio, a calibracao e recusada antes de tudo`() {
        val boa = sintetica.medicao(sintetica.toques(42.0))
        val mudou = boa.copy(saidaNoInicio = SaidaDeAudio.ALTO_FALANTE, saidaNoFim = SaidaDeAudio.BLUETOOTH)
        assertTrue(mudou.saidaMudou)
        assertEquals(ResultadoDaCalibracao.Recusada(MotivoDaRecusa.SaidaMudou), calibrar(mudou, regra))
        // Mesmo sem instante nenhum, a saída que mudou é o motivo.
        assertEquals(
            ResultadoDaCalibracao.Recusada(MotivoDaRecusa.SaidaMudou),
            calibrar(mudou.copy(cliquesNs = mudou.cliquesNs.map { null }), regra),
        )
    }

    @Test
    fun `saida desconhecida ou igual nao conta como mudanca`() {
        val boa = sintetica.medicao(sintetica.toques(42.0))
        for ((inicio, fim) in listOf(
            null to SaidaDeAudio.BLUETOOTH,
            SaidaDeAudio.DESCONHECIDA to SaidaDeAudio.BLUETOOTH,
            SaidaDeAudio.ALTO_FALANTE to SaidaDeAudio.DESCONHECIDA,
            SaidaDeAudio.FONE_COM_FIO to SaidaDeAudio.FONE_COM_FIO,
        )) {
            val medicao = boa.copy(saidaNoInicio = inicio, saidaNoFim = fim)
            assertFalse(medicao.saidaMudou, "$inicio → $fim")
            assertIs<ResultadoDaCalibracao.Aceita>(calibrar(medicao, regra))
        }
    }

    @Test
    fun `instantes que nao avancam sao impossiveis, e a funcao diz antes de montar a medicao`() {
        assertTrue(instantesAvancam(listOf(null, 10L, null, 20L, 30L)))
        assertTrue(instantesAvancam(listOf(null, null)))
        assertFalse(instantesAvancam(listOf(10L, null, 10L)))
        assertFalse(instantesAvancam(listOf(1_500_000_000L, 1_000_000_000L, 2_000_000_000L)))
        val cliques = sintetica.cliques.mapIndexed { k, instante -> if (k == 1) instante - 2_000_000_000 else instante }
        assertFailsWith<IllegalArgumentException> { sintetica.medicao(emptyList()).copy(cliquesNs = cliques) }
    }

    @Test
    fun `o volume de midia abaixo de metade do maximo e baixo`() {
        assertTrue(regra.volumeBaixo(VolumeDeMidia(0, 15)))
        assertTrue(regra.volumeBaixo(VolumeDeMidia(7, 15)), "7 de 15 é 46,7%")
        assertFalse(regra.volumeBaixo(VolumeDeMidia(8, 15)), "8 de 15 é 53,3%")
        assertTrue(regra.volumeBaixo(VolumeDeMidia(12, 25)), "48%")
        assertFalse(regra.volumeBaixo(VolumeDeMidia(5, 10)), "50% exatos bastam")
        assertFalse(regra.volumeBaixo(VolumeDeMidia(15, 15)))
        assertFalse(regra.copy(volumeMinimoPct = 0).volumeBaixo(VolumeDeMidia(0, 15)))
        assertFailsWith<IllegalArgumentException> { VolumeDeMidia(16, 15) }
        assertFailsWith<IllegalArgumentException> { VolumeDeMidia(0, 0) }
        assertFailsWith<IllegalArgumentException> { regra.copy(volumeMinimoPct = 101) }
    }

    @Test
    fun `a medicao relativa ao primeiro clique da o mesmo resultado, e volta igual do JSON`() {
        val medicao = sintetica.medicao(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO) + (sintetica.cliques[0] - 300_000_000), semHorario = setOf(1))
            .copy(saltosDoRelogio = 1, saidaNoInicio = SaidaDeAudio.FONE_COM_FIO, saidaNoFim = SaidaDeAudio.FONE_COM_FIO)
        val relativa = medicao.relativa()
        assertEquals(0L, relativa.cliquesNs[0])
        assertEquals(null, relativa.cliquesNs[1])
        assertEquals(-300_000_000L, relativa.toquesNs[0])
        assertEquals(calibrar(medicao, regra), calibrar(relativa, regra))
        val json = medicao.paraJson()
        assertTrue(json.startsWith("{\"versao\":2,"), json)
        assertTrue(
            "\"saltos_do_relogio\":1,\"cliques_com_instante\":15,\"saida_no_inicio\":\"fone_com_fio\",\"saida_no_fim\":\"fone_com_fio\"}" in json,
            json,
        )
        assertEquals(relativa, lerMedicaoDaCalibracao(json))
    }

    @Test
    fun `sem nenhum clique confirmado, a saida do inicio vai como null`() {
        val medicao = sintetica.medicao(emptyList(), semHorario = (0 until 16).toSet())
        val json = medicao.paraJson()
        assertTrue("\"cliques_com_instante\":0,\"saida_no_inicio\":null,\"saida_no_fim\":\"desconhecida\"" in json, json)
        assertEquals(medicao, lerMedicaoDaCalibracao(json))
    }

    @Test
    fun `a medicao da versao 1, sem o diagnostico do som, ainda e lida`() {
        val v1 = """{"versao":1,"bpm":60,"tempos_por_compasso":2,"tempos_de_contagem":2,""" +
            """"cliques_ns":[0,1000000000,null,3000000000],"toques_ns":[1042000000,3040000000]}"""
        val lida = lerMedicaoDaCalibracao(v1)
        assertEquals(listOf(0L, 1_000_000_000L, null, 3_000_000_000L), lida.cliquesNs)
        assertEquals(0, lida.saltosDoRelogio)
        assertNull(lida.saidaNoInicio)
        assertEquals(SaidaDeAudio.DESCONHECIDA, lida.saidaNoFim)
    }

    @Test
    fun `a medicao lida do banco recusa versao desconhecida e valores impossiveis`() {
        val json = sintetica.medicao(sintetica.toques(42.0)).paraJson()
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao(json.replace("\"versao\":2", "\"versao\":3")) }
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao(json.replace("\"tempos_de_contagem\":4", "\"tempos_de_contagem\":16")) }
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao(json.replace("\"saida_no_fim\":\"desconhecida\"", "\"saida_no_fim\":\"radio\"")) }
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao(json.replace("\"saltos_do_relogio\":0", "\"saltos_do_relogio\":-1")) }
        assertFailsWith<DadosInvalidosException> { lerMedicaoDaCalibracao("{}") }
    }

    @Test
    fun `o cliques_com_instante gravado e so para quem le o JSON, e nao derruba a leitura`() {
        val medicao = sintetica.medicao(sintetica.toques(42.0))
        val json = medicao.paraJson()
        val divergente = lerMedicaoDaCalibracao(json.replace("\"cliques_com_instante\":16", "\"cliques_com_instante\":15"))
        assertEquals(medicao.relativa(), divergente)
        assertEquals(16, divergente.cliquesComInstante)
    }

    @Test
    fun `a regra recusa numeros sem sentido`() {
        // A 240 BPM, meio intervalo é 125 ms: menor que os 150 ms aceitos.
        val erro = assertFailsWith<IllegalArgumentException> { regra.copy(bpm = 240) }
        assertTrue("meio intervalo" in erro.message.orEmpty(), erro.message)
        assertFailsWith<IllegalArgumentException> { regra.copy(atrasoMinimoMs = -600) }
        assertFailsWith<IllegalArgumentException> { regra.copy(minimoDeCliquesCasados = 13) }
        assertFailsWith<IllegalArgumentException> { regra.copy(minimoDeCliquesCasados = 0) }
        assertFailsWith<IllegalArgumentException> { regra.copy(dispersaoMaximaMs = 0) }
        assertFailsWith<IllegalArgumentException> { regra.copy(atrasoMinimoMs = 150) }
        assertFailsWith<IllegalArgumentException> { regra.copy(cliques = 1, minimoDeCliquesCasados = 1) }
        assertFailsWith<IllegalArgumentException> { regra.copy(volumeMinimoPct = -1) }
    }
}
