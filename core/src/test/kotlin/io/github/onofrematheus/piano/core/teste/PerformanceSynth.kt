package io.github.onofrematheus.piano.core.teste

import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.NotaEsperada
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Uma perturbação da execução sintética. Só as que os testes do modo espera usam; as de tempo
 * (atraso, aceleração, staccato) chegam na Iteração 3, com o metrônomo.
 */
sealed interface Perturbacao {

    /**
     * Nas notas de índice [indices] (na lista recebida), o aluno primeiro erra a tecla
     * ([desvioSemitons] da certa) e, um quarto de batida depois, toca a certa, como no modo espera.
     */
    data class NotasErradas(val indices: Set<Int>, val desvioSemitons: Int = 1) : Perturbacao

    /**
     * Erra e segue: nas notas de índice [indices] (na lista recebida), o aluno toca a tecla errada
     * ([desvioSemitons] da certa) no lugar da certa e continua lendo, sem voltar. Com
     * [pulaAsSeguintes], ele também não toca as notas logo depois de cada uma (a partir de
     * `indice + 1`, na ordem da lista).
     */
    data class ErraESegue(val indices: Set<Int>, val desvioSemitons: Int = 1, val pulaAsSeguintes: Int = 0) : Perturbacao

    /** Logo depois (1 ms) de começar a nota de índice [depoisDoIndice], uma tecla a mais: [tecla]. */
    data class NotaExtra(val depoisDoIndice: Int, val tecla: Int) : Perturbacao

    /** Todas as notas da [mao] [oitavas] oitavas acima (abaixo, se negativo). */
    data class OitavaDeslocada(val mao: Mao, val oitavas: Int) : Perturbacao

    /** O [dedo] da [mao] toca com a força multiplicada por [fator] (0,75 = 25% mais fraco). */
    data class DedoFraco(val mao: Mao, val dedo: Int, val fator: Double) : Perturbacao

    /** As notas de índice [indices] (na lista recebida) com a força [forca] (1 a 127), em vez da padrão. */
    data class ForcaDiferente(val indices: Set<Int>, val forca: Int) : Perturbacao

    /** Nas notas simultâneas, a mão esquerda chega antes da direita. */
    data object EsquerdaAntes : Perturbacao

    /**
     * Nas notas simultâneas dos passos [passos] (contados a partir de 0, um por tempo distinto;
     * `null` = todos), a segunda mão chega [atrasoMs] milissegundos depois da primeira, em vez de
     * [PerformanceSynth.ESPACO_ENTRE_AS_MAOS_NS].
     */
    data class MaosDesencontradas(val atrasoMs: Int, val passos: Set<Int>? = null) : Perturbacao
}

/**
 * Gera uma execução sintética, como se o aluno tocasse as [NotaEsperada] no piano: os
 * [MidiEvent] (nota ligada e desligada, com `instanteNs`), em ordem de tempo. Serve para testar o
 * alinhamento e, depois, as métricas (PLANO §9). É determinístico: nada aleatório.
 *
 * Sem perturbações, é uma execução perfeita no andamento [bpm]: cada nota começa no seu tempo, a
 * partir de [inicioNs], com a força [forca], e é solta aos 90% da duração. Nas notas simultâneas,
 * a mão direita chega [ESPACO_ENTRE_AS_MAOS_NS] antes da esquerda.
 */
class PerformanceSynth(
    private val bpm: Double = 60.0,
    private val forca: Int = 80,
    private val inicioNs: Long = 5_000_000_000L,
) {
    fun tocar(notas: List<NotaEsperada>, vararg perturbacoes: Perturbacao): List<MidiEvent> {
        val nsPorBatida = 60_000_000_000.0 / bpm
        val deslocamento = perturbacoes.filterIsInstance<Perturbacao.OitavaDeslocada>().associate { it.mao to 12 * it.oitavas }
        val dedosFracos = perturbacoes.filterIsInstance<Perturbacao.DedoFraco>()
        val erros = perturbacoes.filterIsInstance<Perturbacao.NotasErradas>()
        val errosQueSeguem = perturbacoes.filterIsInstance<Perturbacao.ErraESegue>()
        val puladas = errosQueSeguem.flatMap { erro -> erro.indices.flatMap { it + 1..it + erro.pulaAsSeguintes } }.toSet()
        val extras = perturbacoes.filterIsInstance<Perturbacao.NotaExtra>()
        val forcasDiferentes = perturbacoes.filterIsInstance<Perturbacao.ForcaDiferente>()
        val desencontros = perturbacoes.filterIsInstance<Perturbacao.MaosDesencontradas>()
        val primeiraMao = if (Perturbacao.EsquerdaAntes in perturbacoes) Mao.ESQUERDA else Mao.DIREITA
        val passoDoTempo = notas.map { it.tempoEmBatidas }.distinct().sorted().withIndex().associate { (passo, tempo) -> tempo to passo }

        val eventos = mutableListOf<MidiEvent>()
        fun tecla(nota: Int, velocidade: Int, de: Long, ate: Long) {
            eventos += MidiEvent.NotaLigada(nota, velocidade, CANAL, de)
            eventos += MidiEvent.NotaDesligada(nota, 0, CANAL, ate)
        }

        notas.forEachIndexed { indice, nota ->
            val passo = passoDoTempo.getValue(nota.tempoEmBatidas)
            val desencontro = desencontros.lastOrNull { it.passos == null || passo in it.passos }
            val espaco = desencontro?.let { it.atrasoMs * UM_MS } ?: ESPACO_ENTRE_AS_MAOS_NS
            val atrasoDaMao = if (nota.mao == primeiraMao) 0L else espaco
            val inicio = inicioNs + (nota.tempoEmBatidas * nsPorBatida).roundToLong() + atrasoDaMao
            val fim = inicio + (nota.duracaoBatidas * nsPorBatida * FRACAO_SEGURADA).roundToLong()
            val altura = nota.alturaMidi + (deslocamento[nota.mao] ?: 0)
            val fator = dedosFracos.filter { it.mao == nota.mao && it.dedo == nota.dedo }.fold(1.0) { f, d -> f * d.fator }
            val forcaDaNota = forcasDiferentes.lastOrNull { indice in it.indices }?.forca ?: forca
            val velocidade = (forcaDaNota * fator).roundToInt().coerceIn(1, 127)

            val erro = erros.firstOrNull { indice in it.indices }
            val erroQueSegue = errosQueSeguem.firstOrNull { indice in it.indices }
            if (erroQueSegue != null) {
                tecla(altura + erroQueSegue.desvioSemitons, velocidade, inicio, fim)
            } else if (indice in puladas) {
                // O aluno pulou esta nota.
            } else if (erro == null) {
                tecla(altura, velocidade, inicio, fim)
            } else {
                val correcao = inicio + (nsPorBatida * ATRASO_DA_CORRECAO_EM_BATIDAS).roundToLong()
                tecla(altura + erro.desvioSemitons, velocidade, inicio, correcao - UM_MS)
                tecla(altura, velocidade, correcao, fim)
            }
            for (extra in extras.filter { it.depoisDoIndice == indice }) {
                tecla(extra.tecla, forca, inicio + UM_MS, inicio + UM_MS + (nsPorBatida * 0.1).roundToLong())
            }
        }
        return eventos.sortedBy { it.instanteNs }
    }

    companion object {
        /** Nas notas simultâneas, quanto a segunda mão chega depois da primeira. */
        const val ESPACO_ENTRE_AS_MAOS_NS = 3_000_000L

        private const val UM_MS = 1_000_000L
        private const val FRACAO_SEGURADA = 0.9
        private const val ATRASO_DA_CORRECAO_EM_BATIDAS = 0.25
        private const val CANAL = 0
    }
}
