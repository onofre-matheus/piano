package io.github.onofrematheus.piano.core.metronomo

/**
 * Os tempos que o metrônomo toca: um compasso de contagem (ou mais) e depois os tempos avaliados
 * (docs/decisoes/0008-metronomo-e-calibracao.md, §4). Não conhece relógio nenhum: devolve o frame de
 * cada tempo, a partir do primeiro clique, ou o instante relativo em nanossegundos.
 *
 * O tempo `k` (0 = o primeiro clique da contagem) é [acentuado] se é o 1º tempo do compasso, e é de
 * [contagem][eContagem] se vem antes do primeiro tempo avaliado. Cada frame e cada instante é
 * calculado do índice, nunca somando intervalos: não há deriva acumulada, nem em 10 minutos.
 */
class GradeDoMetronomo(
    val bpm: Int,
    /** 2 no Hanon (2/4). */
    val temposPorCompasso: Int,
    val compassosDeContagem: Int,
    /** Os tempos depois da contagem: na calibração, os cliques para tocar junto. */
    val temposAvaliados: Int,
) {
    init {
        require(bpm in BPM_MINIMO..BPM_MAXIMO) { "BPM fora de $BPM_MINIMO a $BPM_MAXIMO: $bpm" }
        require(temposPorCompasso in 1..16) { "tempos por compasso fora de 1 a 16: $temposPorCompasso" }
        require(compassosDeContagem in 0..4) { "compassos de contagem fora de 0 a 4: $compassosDeContagem" }
        require(temposAvaliados in 1..TEMPOS_AVALIADOS_MAXIMO) {
            "tempos avaliados fora de 1 a $TEMPOS_AVALIADOS_MAXIMO: $temposAvaliados"
        }
    }

    /** Quantos cliques de contagem vêm antes do primeiro tempo avaliado. */
    val temposDeContagem: Int = temposPorCompasso * compassosDeContagem

    /** Todos os cliques: contagem mais avaliados. */
    val totalDeTempos: Int = temposDeContagem + temposAvaliados

    /** O índice do primeiro tempo avaliado (onde a grade do PLANO §7 começa). */
    val primeiroTempoAvaliado: Int get() = temposDeContagem

    /** O intervalo entre dois cliques, em ns, arredondado (só para janelas; a posição de cada clique vem de [nsDoTempo]). */
    val intervaloNs: Long = arredondar(NS_POR_MINUTO, bpm.toLong())

    fun acentuado(indice: Int): Boolean {
        exigirIndice(indice)
        return indice % temposPorCompasso == 0
    }

    fun eContagem(indice: Int): Boolean {
        exigirIndice(indice)
        return indice < temposDeContagem
    }

    /** O frame em que começa o clique do tempo [indice], contado a partir do primeiro clique, a [taxa] frames por segundo. */
    fun frameDoTempo(indice: Int, taxa: Int): Long {
        exigirIndice(indice)
        require(taxa in TAXA_MINIMA..TAXA_MAXIMA) { "taxa de amostragem fora de $TAXA_MINIMA a $TAXA_MAXIMA: $taxa" }
        return arredondar(indice.toLong() * SEGUNDOS_POR_MINUTO * taxa, bpm.toLong())
    }

    /** O instante do tempo [indice], em ns a partir do primeiro clique. */
    fun nsDoTempo(indice: Int): Long {
        exigirIndice(indice)
        return arredondar(indice.toLong() * NS_POR_MINUTO, bpm.toLong())
    }

    private fun exigirIndice(indice: Int) {
        require(indice in 0 until totalDeTempos) { "tempo $indice fora da grade (0 a ${totalDeTempos - 1})" }
    }

    companion object {
        const val BPM_MINIMO = 20
        const val BPM_MAXIMO = 400

        /** 10 minutos a 400 BPM: acima do teto de duração de uma execução (ADR 0005). */
        const val TEMPOS_AVALIADOS_MAXIMO = 4_000

        const val TAXA_MINIMA = 8_000
        const val TAXA_MAXIMA = 192_000

        private const val SEGUNDOS_POR_MINUTO = 60L
        private const val NS_POR_MINUTO = 60_000_000_000L

        /** [numerador] / [denominador], arredondado para o inteiro mais perto (meio para cima); os dois positivos. */
        internal fun arredondar(numerador: Long, denominador: Long): Long = (2 * numerador + denominador) / (2 * denominador)
    }
}
