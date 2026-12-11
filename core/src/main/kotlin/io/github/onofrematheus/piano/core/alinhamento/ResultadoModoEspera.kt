package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.NotaEsperada
import kotlin.math.sqrt

/**
 * Como foi tocada uma nota [esperada] no modo espera.
 *
 * - [acertouNaPrimeira]: tocada sem nenhuma nota errada atribuída a ela antes.
 * - [teclaTocada]: a nota MIDI aceita, que pode estar em outra oitava (oitava tolerante).
 * - [forca]: a velocidade (1 a 127) do toque certo.
 * - [instanteNs]: o instante do toque certo, no domínio de `System.nanoTime()`.
 */
data class NotaAvaliada(
    val esperada: NotaEsperada,
    val acertouNaPrimeira: Boolean,
    val teclaTocada: Int,
    val forca: Int,
    val instanteNs: Long,
)

/**
 * O resultado de uma execução no modo espera (ver [AlinhadorModoEspera]). As frações vão de 0 a 1.
 *
 * Os agregados de força usam o toque certo de cada nota, mesmo as que não saíram na primeira
 * tentativa. No modo espera eles só informam (PLANO §7); não contam para a aprovação.
 */
data class ResultadoModoEspera(
    /** Uma por nota esperada, na ordem em que o alinhador as recebeu. */
    val notas: List<NotaAvaliada>,
    /** Total de notas erradas tocadas na execução (cada tecla errada conta uma vez). */
    val notasErradas: Int,
) {
    init {
        require(notas.isNotEmpty()) { "Resultado sem notas" }
        require(notasErradas >= 0) { "Total de notas erradas negativo: $notasErradas" }
    }

    /** Fração das notas tocadas na primeira tentativa: o que a aprovação compara com o limiar. */
    val acertoPrimeira: Double = notas.fracaoNaPrimeira()

    /** [acertoPrimeira] de cada mão que tocou. */
    val acertoPrimeiraPorMao: Map<Mao, Double> = notas.porMao().mapValues { it.value.fracaoNaPrimeira() }

    /** [acertoPrimeira] de cada grupo (no trecho "primeiro grupo × N", de cada repetição), em ordem. */
    val acertoPrimeiraPorGrupo: Map<Int, Double> =
        notas.groupBy { it.esperada.grupo }.toSortedMap().mapValues { it.value.fracaoNaPrimeira() }

    /** Força média de cada dedo, por mão, com os dedos em ordem. Notas sem dedo (a final) ficam de fora. */
    val forcaMediaPorDedo: Map<Mao, Map<Int, Double>> = notas.porMao().mapValues { (_, daMao) ->
        daMao.filter { it.esperada.dedo != null }
            .groupBy { checkNotNull(it.esperada.dedo) }
            .toSortedMap()
            .mapValues { (_, doDedo) -> doDedo.map { it.forca }.average() }
    }

    /**
     * Coeficiente de variação da força de cada mão: desvio padrão (populacional) dividido pela média,
     * em todas as notas da mão. 0 é força igual em todas; o "bom" do PLANO §7 é até 0,12.
     */
    val coeficienteDeVariacaoDaForca: Map<Mao, Double> = notas.porMao().mapValues { (_, daMao) ->
        val forcas = daMao.map { it.forca.toDouble() }
        val media = forcas.average()
        sqrt(forcas.sumOf { (it - media) * (it - media) } / forcas.size) / media
    }
}

private fun List<NotaAvaliada>.fracaoNaPrimeira(): Double = count { it.acertouNaPrimeira }.toDouble() / size

private fun List<NotaAvaliada>.porMao(): Map<Mao, List<NotaAvaliada>> = groupBy { it.esperada.mao }.toSortedMap()
