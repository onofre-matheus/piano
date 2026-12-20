package io.github.onofrematheus.piano.core.teste

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import kotlin.math.roundToLong

/** A regra da calibração do `progression.json` de verdade. */
val REGRA_DA_CALIBRACAO: RegraDeCalibracao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO)).calibracao

/**
 * Uma calibração sintética, como o [PerformanceSynth] para as execuções: os cliques da grade da
 * [regra], a partir de [inicioNs], como o metrônomo os informaria, e as teclas de um aluno com o jeito
 * que o teste quiser (atrasado, adiantado, com teclas a mais, faltando, espalhado). Determinístico.
 */
class CalibracaoSintetica(val regra: RegraDeCalibracao = REGRA_DA_CALIBRACAO, val inicioNs: Long = 9_000_000_000L) {

    val grade = regra.grade()

    /** O instante de cada clique da grade (contagem primeiro). */
    val cliques: List<Long> = (0 until grade.totalDeTempos).map { inicioNs + grade.nsDoTempo(it) }

    /** O clique [n] dos de tocar junto (0 = o primeiro depois da contagem). */
    fun cliqueAvaliado(n: Int): Long = cliques[grade.temposDeContagem + n]

    /**
     * Uma tecla em cada clique de tocar junto, [atrasoMs] depois dele, mais o desvio [ruidoMs] da
     * tecla (em rodízio, se a lista for menor), menos as dos cliques [faltando] (contados de 0).
     */
    fun toques(atrasoMs: Double, ruidoMs: List<Double> = listOf(0.0), faltando: Set<Int> = emptySet()): List<Long> =
        (0 until grade.temposAvaliados).filter { it !in faltando }.map { n ->
            cliqueAvaliado(n) + ((atrasoMs + ruidoMs[n % ruidoMs.size]) * 1_000_000).roundToLong()
        }

    /** A medição com as [teclas] (postas em ordem) e os cliques de [semHorario] (índices da grade) sem instante. */
    fun medicao(teclas: List<Long>, semHorario: Set<Int> = emptySet()): MedicaoDaCalibracao = MedicaoDaCalibracao(
        bpm = grade.bpm,
        temposPorCompasso = grade.temposPorCompasso,
        temposDeContagem = grade.temposDeContagem,
        cliquesNs = cliques.mapIndexed { indice, instante -> instante.takeUnless { indice in semHorario } },
        toquesNs = teclas.sorted(),
    )

    companion object {
        /** Um aluno que toca junto, com a variação de quem toca no tempo: alguns ms para cá e para lá (um por clique). */
        val RUIDO_DE_QUEM_TOCA_JUNTO = listOf(3.0, -2.0, 1.0, -4.0, 2.0, 0.0, -1.0, 4.0, -3.0, 2.0, -1.0, 1.0)

        /** Um aluno que não segue os cliques: até 90 ms para cá e para lá. */
        val RUIDO_ESPALHADO = listOf(60.0, -70.0, 10.0, 90.0, -40.0, 80.0, -90.0, 30.0, -60.0, 70.0, -10.0, 40.0)
    }
}
