package io.github.onofrematheus.piano.core.metronomo

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GradeDoMetronomoTest {

    /** A grade da calibração: 60 BPM, 2/4, um compasso de contagem e 8 cliques. */
    private val calibracao = GradeDoMetronomo(bpm = 60, temposPorCompasso = 2, compassosDeContagem = 1, temposAvaliados = 8)

    @Test
    fun `um compasso de contagem em 2 por 4 sao dois cliques, e o acento cai no primeiro tempo`() {
        assertEquals(2, calibracao.temposDeContagem)
        assertEquals(10, calibracao.totalDeTempos)
        assertEquals(2, calibracao.primeiroTempoAvaliado)
        assertEquals(listOf(true, true, false, false, false, false, false, false, false, false), (0 until 10).map(calibracao::eContagem))
        assertEquals(listOf(0, 2, 4, 6, 8), (0 until 10).filter(calibracao::acentuado))
        assertEquals(1_000_000_000L, calibracao.intervaloNs)
    }

    @Test
    fun `em 3 por 4 com dois compassos de contagem`() {
        val grade = GradeDoMetronomo(bpm = 90, temposPorCompasso = 3, compassosDeContagem = 2, temposAvaliados = 6)
        assertEquals(6, grade.temposDeContagem)
        assertEquals(listOf(0, 3, 6, 9), (0 until grade.totalDeTempos).filter(grade::acentuado))
        assertTrue(grade.eContagem(5))
        assertFalse(grade.eContagem(6))
    }

    @Test
    fun `os frames e os instantes da calibracao sao um segundo cada`() {
        assertEquals((0L until 10).map { it * 48_000 }, (0 until 10).map { calibracao.frameDoTempo(it, 48_000) })
        assertEquals((0L until 10).map { it * 44_100 }, (0 until 10).map { calibracao.frameDoTempo(it, 44_100) })
        assertEquals((0L until 10).map { it * 1_000_000_000 }, (0 until 10).map(calibracao::nsDoTempo))
    }

    @Test
    fun `10 minutos a 108 BPM sem deriva acumulada, a 44100 e a 48000 Hz`() {
        val grade = GradeDoMetronomo(bpm = 108, temposPorCompasso = 2, compassosDeContagem = 1, temposAvaliados = 1_080)
        for (taxa in listOf(44_100, 48_000)) {
            for (k in 0 until grade.totalDeTempos) {
                // O instante exato, em frames: k × 60 × taxa / 108, sem arredondar.
                val exato = BigDecimal(k.toLong() * 60 * taxa).divide(BigDecimal(108), 6, RoundingMode.HALF_EVEN)
                val erro = (BigDecimal(grade.frameDoTempo(k, taxa)) - exato).abs()
                assertTrue(erro <= BigDecimal("0.5"), "tempo $k a $taxa Hz: ${grade.frameDoTempo(k, taxa)} contra $exato")
            }
        }
        // O último tempo cai exatamente em 1081 × 60 / 108 s depois do primeiro.
        val ultimo = grade.totalDeTempos - 1
        assertEquals(BigDecimal(ultimo.toLong() * 60 * 48_000).divide(BigDecimal(108), 0, RoundingMode.HALF_UP).toLong(), grade.frameDoTempo(ultimo, 48_000))
        // Somar o intervalo arredondado (26 667 frames a 48 kHz) erraria mais de 300 frames (7 ms) no fim.
        val somando = ultimo.toLong() * grade.frameDoTempo(1, 48_000)
        assertTrue(somando - grade.frameDoTempo(ultimo, 48_000) > 300)
        // Em ns: o tempo 1080 cai exatamente 600 s depois do primeiro clique.
        assertEquals(555_555_556L, grade.nsDoTempo(1))
        assertEquals(600_000_000_000L, grade.nsDoTempo(1_080))
        assertNotEquals(1_080 * grade.nsDoTempo(1), grade.nsDoTempo(1_080))
    }

    @Test
    fun `valores fora do permitido sao recusados`() {
        assertFailsWith<IllegalArgumentException> { GradeDoMetronomo(0, 2, 1, 8) }
        assertFailsWith<IllegalArgumentException> { GradeDoMetronomo(500, 2, 1, 8) }
        assertFailsWith<IllegalArgumentException> { GradeDoMetronomo(60, 0, 1, 8) }
        assertFailsWith<IllegalArgumentException> { GradeDoMetronomo(60, 2, -1, 8) }
        assertFailsWith<IllegalArgumentException> { GradeDoMetronomo(60, 2, 1, 0) }
        assertFailsWith<IllegalArgumentException> { calibracao.frameDoTempo(10, 48_000) }
        assertFailsWith<IllegalArgumentException> { calibracao.frameDoTempo(-1, 48_000) }
        assertFailsWith<IllegalArgumentException> { calibracao.frameDoTempo(1, 100) }
        assertFailsWith<IllegalArgumentException> { calibracao.acentuado(10) }
    }
}
