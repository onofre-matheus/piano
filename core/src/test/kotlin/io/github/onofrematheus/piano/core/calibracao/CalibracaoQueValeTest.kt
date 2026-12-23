package io.github.onofrematheus.piano.core.calibracao

import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Qual calibração vale para a saída do som de agora: a última dela (docs/decisoes/0008-metronomo-e-calibracao.md, §6). */
class CalibracaoQueValeTest {

    private val sintetica = CalibracaoSintetica()

    private fun salva(
        id: Long,
        saida: SaidaDeAudio,
        atrasoMs: Long = 42,
        versaoDasRegras: Int = VERSAO_DAS_REGRAS_DA_CALIBRACAO,
    ): CalibracaoSalva = Calibracao(
        inicioEpochMs = 1_766_000_000_000 + id,
        atrasoNs = atrasoMs * 1_000_000,
        dispersaoNs = 2_000_000,
        cliquesCasados = 12,
        cliques = 12,
        saida = saida,
        versaoDoApp = "build-70",
        versaoDasRegras = versaoDasRegras,
        medicao = sintetica.medicao(sintetica.toques(atrasoMs.toDouble())).relativa(),
    ).salva(id)

    private val altoFalante = salva(1, SaidaDeAudio.ALTO_FALANTE, 40)
    private val bluetooth = salva(2, SaidaDeAudio.BLUETOOTH, 140)
    private val altoFalanteDeNovo = salva(3, SaidaDeAudio.ALTO_FALANTE, 38)

    @Test
    fun `vale a ultima da saida de agora, mesmo que outra saida tenha uma mais nova`() {
        val todas = listOf(altoFalante, bluetooth, altoFalanteDeNovo)
        assertEquals(altoFalanteDeNovo, calibracaoQueVale(todas, SaidaDeAudio.ALTO_FALANTE))
        assertEquals(bluetooth, calibracaoQueVale(todas, SaidaDeAudio.BLUETOOTH))
        assertEquals(altoFalante, calibracaoQueVale(listOf(altoFalante, bluetooth), SaidaDeAudio.ALTO_FALANTE))
    }

    @Test
    fun `a ordem da lista nao importa, so o id`() {
        assertEquals(altoFalanteDeNovo, calibracaoQueVale(listOf(altoFalanteDeNovo, bluetooth, altoFalante), SaidaDeAudio.ALTO_FALANTE))
    }

    @Test
    fun `saida sem calibracao nenhuma nao herda a de outra`() {
        val todas = listOf(altoFalante, bluetooth)
        assertNull(calibracaoQueVale(todas, SaidaDeAudio.FONE_COM_FIO))
        assertNull(calibracaoQueVale(todas, SaidaDeAudio.USB))
        assertNull(calibracaoQueVale(todas, SaidaDeAudio.OUTRA))
        assertNull(calibracaoQueVale(emptyList(), SaidaDeAudio.ALTO_FALANTE))
        assertNull(calibracaoQueVale(listOf(salva(4, SaidaDeAudio.DESCONHECIDA)), SaidaDeAudio.ALTO_FALANTE))
    }

    @Test
    fun `sem saber a saida de agora, vale a mais nova de todas`() {
        assertEquals(altoFalanteDeNovo, calibracaoQueVale(listOf(altoFalante, bluetooth, altoFalanteDeNovo), SaidaDeAudio.DESCONHECIDA))
        assertEquals(bluetooth, calibracaoQueVale(listOf(altoFalante, bluetooth), SaidaDeAudio.DESCONHECIDA))
        assertNull(calibracaoQueVale(emptyList(), SaidaDeAudio.DESCONHECIDA))
    }

    @Test
    fun `uma calibracao de regras antigas nao vale, e a saida fica sem calibracao`() {
        // A versão 1 aceitava até 400 ms: um atraso de reação ao clique não pode valer nas regras de hoje.
        val antiga = salva(5, SaidaDeAudio.ALTO_FALANTE, 300, versaoDasRegras = 1)
        assertEquals(false, antiga.valeNasRegrasDeHoje)
        assertNull(calibracaoQueVale(listOf(antiga), SaidaDeAudio.ALTO_FALANTE))
        assertNull(calibracaoQueVale(listOf(antiga), SaidaDeAudio.DESCONHECIDA))
        // Sem saber a saída: vale a mais nova entre as das regras de hoje.
        assertEquals(bluetooth, calibracaoQueVale(listOf(bluetooth, antiga), SaidaDeAudio.DESCONHECIDA))
        assertEquals(altoFalanteDeNovo, calibracaoQueVale(listOf(altoFalanteDeNovo, salva(6, SaidaDeAudio.ALTO_FALANTE, 300, 1)), SaidaDeAudio.ALTO_FALANTE))
    }
}
