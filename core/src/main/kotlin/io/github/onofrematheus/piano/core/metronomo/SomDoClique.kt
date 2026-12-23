package io.github.onofrematheus.piano.core.metronomo

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * O som do clique, gerado em código (sem arquivo de som), em PCM de 16 bits, mono, a [taxa] frames
 * por segundo (docs/decisoes/0008-metronomo-e-calibracao.md, §2): uma rajada curta, um seno com
 * ataque rápido e queda exponencial. O acento (1º tempo do compasso) é mais agudo e mais forte. O
 * primeiro frame de cada som é o instante do tempo.
 *
 * Criado uma vez, antes de tocar: [comum] e [acento] são lidos no laço do áudio, sem alocar.
 */
class SomDoClique(val taxa: Int) {

    init {
        require(taxa in GradeDoMetronomo.TAXA_MINIMA..GradeDoMetronomo.TAXA_MAXIMA) { "taxa de amostragem inválida: $taxa" }
    }

    /** Quantos frames tem cada clique. */
    val comprimento: Int = (taxa * DURACAO_S).roundToInt()

    /** O clique dos tempos comuns. Não altere: é compartilhado com o laço do áudio. */
    val comum: ShortArray = gerar(FREQUENCIA_COMUM_HZ, VOLUME_COMUM)

    /** O clique do 1º tempo do compasso. Não altere: é compartilhado com o laço do áudio. */
    val acento: ShortArray = gerar(FREQUENCIA_ACENTO_HZ, VOLUME_ACENTO)

    private fun gerar(frequenciaHz: Double, volume: Double): ShortArray = ShortArray(comprimento) { i ->
        val t = i.toDouble() / taxa
        val envelope = min(1.0, t / ATAQUE_S) * exp(-t / QUEDA_S)
        (volume * envelope * sin(2 * PI * frequenciaHz * t) * Short.MAX_VALUE).roundToInt().toShort()
    }

    companion object {
        const val DURACAO_S = 0.025
        const val ATAQUE_S = 0.0005
        const val QUEDA_S = 0.005
        const val FREQUENCIA_COMUM_HZ = 1000.0
        const val FREQUENCIA_ACENTO_HZ = 1500.0

        /** Frações do volume máximo: abaixo de 1, para dois cliques somados nunca saturarem feio. */
        const val VOLUME_COMUM = 0.5
        const val VOLUME_ACENTO = 0.65
    }
}
