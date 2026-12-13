package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.model.LimitesDeSincronia
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.NotaEsperada
import kotlin.math.sqrt

/**
 * Como foi tocada uma nota [esperada] no modo espera.
 *
 * - [acertouNaPrimeira]: tocada sem nenhuma tecla errada que tenha tirado o acerto dela antes.
 * - [teclaTocada]: a nota MIDI aceita, que pode estar em outra oitava.
 * - [forca]: a velocidade (1 a 127) do toque certo.
 * - [instanteNs]: o instante do toque certo, no domínio de `System.nanoTime()`.
 * - [reposicionada]: depois de tocá-la, a mão se reposicionou e a nota passou a ter a tecla da
 *   oitava nova ([teclaTocada]); [forca] e [instanteNs] continuam os do toque, mas a nota fica fora
 *   da força.
 */
data class NotaAvaliada(
    val esperada: NotaEsperada,
    val acertouNaPrimeira: Boolean,
    val teclaTocada: Int,
    val forca: Int,
    val instanteNs: Long,
    val reposicionada: Boolean = false,
) {
    init {
        require(teclaTocada in 0..127) { "Tecla fora do MIDI (0..127): $teclaTocada" }
        require(forca in 1..127) { "Força fora de 1..127: $forca" }
    }
}

/**
 * A [mao] passou a tocar [oitavas] oitavas acima (abaixo, se negativo) de onde estava, no [grupo]:
 * tocando a nota numa oitava nova (regra B) ou se reposicionando. Não é erro: só informa
 * (docs/decisoes/0004-alinhamento-modo-espera.md).
 */
data class MudancaDeOitava(val mao: Mao, val grupo: Int, val oitavas: Int) {
    init {
        require(grupo >= 1) { "Grupo deve ser contado a partir de 1: $grupo" }
        require(oitavas != 0) { "Mudança de oitava sem mudança" }
    }
}

/**
 * A sincronia das mãos numa execução de mãos juntas, para o relatório (PLANO §7). **Não conta para
 * a aprovação.**
 *
 * - [passosMedidos]: os passos limpos com as duas mãos (ver [ResultadoModoEspera.diferencasEntreAsMaosNs]).
 * - [medianaMs]: a mediana da diferença entre as mãos nesses passos, em milissegundos.
 * - [fracaoJuntos]: a fração (0 a 1) desses passos com diferença de até `juntosAteMs`.
 * - [alerta]: a mediana passou de `alertaSeMedianaAcimaDeMs`, com pelo menos `minimoDePassos`
 *   passos medidos.
 */
data class ResumoDaSincronia(
    val passosMedidos: Int,
    val medianaMs: Double,
    val fracaoJuntos: Double,
    val alerta: Boolean,
)

/**
 * O resultado de uma execução no modo espera (ver [AlinhadorModoEspera]). As frações vão de 0 a 1.
 *
 * Só [acertoPrimeira] conta para a aprovação. Força, sincronia, repetições, teclas antes de começar
 * e mudanças de oitava (inclusive os reposicionamentos) só informam (PLANO §7).
 */
data class ResultadoModoEspera(
    /** Uma por nota esperada, na ordem em que o alinhador as recebeu. */
    val notas: List<NotaAvaliada>,
    /** Teclas erradas depois de a execução começar (cada tecla conta uma vez). */
    val notasErradas: Int,
    /** Teclas erradas antes da primeira nota certa: não custam nada, só são contadas. */
    val teclasAntesDeComecar: Int = 0,
    /** Vezes em que a última tecla aceita de uma mão foi tocada de novo e ignorada. */
    val repeticoesIgnoradas: Int = 0,
    /** Cada vez que uma mão passou a tocar em outra oitava (nota numa oitava nova ou reposicionamento), em ordem. */
    val mudancasDeOitava: List<MudancaDeOitava> = emptyList(),
    /**
     * Nos passos limpos com as duas mãos, a diferença entre os instantes da mão direita e da
     * esquerda, em nanossegundos, na ordem dos passos. Limpo: as duas notas acertadas na primeira
     * tentativa, sem tecla errada nem reposicionamento entre o fim do passo anterior e o fim dele, e
     * sem reposicionamento das notas dele depois.
     */
    val diferencasEntreAsMaosNs: List<Long> = emptyList(),
) {
    init {
        require(notas.isNotEmpty()) { "Resultado sem notas" }
        require(notasErradas >= 0) { "Total de notas erradas negativo: $notasErradas" }
        require(teclasAntesDeComecar >= 0) { "Total de teclas antes de começar negativo: $teclasAntesDeComecar" }
        require(repeticoesIgnoradas >= 0) { "Total de repetições negativo: $repeticoesIgnoradas" }
        require(diferencasEntreAsMaosNs.all { it >= 0 }) { "Diferença entre as mãos negativa: $diferencasEntreAsMaosNs" }
    }

    /** Fração das notas tocadas na primeira tentativa: o que a aprovação compara com o limiar. */
    val acertoPrimeira: Double = notas.fracaoNaPrimeira()

    /** [acertoPrimeira] de cada mão que tocou. */
    val acertoPrimeiraPorMao: Map<Mao, Double> = notas.porMao().mapValues { it.value.fracaoNaPrimeira() }

    /** [acertoPrimeira] de cada grupo (no trecho "primeiro grupo × N", de cada repetição), em ordem. */
    val acertoPrimeiraPorGrupo: Map<Int, Double> =
        notas.groupBy { it.esperada.grupo }.toSortedMap().mapValues { it.value.fracaoNaPrimeira() }

    /**
     * As notas que entram na força: acertadas na primeira tentativa, com dedo e sem reposicionamento.
     * Uma nota corrigida foi tocada de outro jeito (depois de errar), a nota final não tem dedo, e a
     * reposicionada foi um toque de teste ou de ajuste.
     */
    private val paraAForca: Map<Mao, List<NotaAvaliada>> =
        notas.filter { it.acertouNaPrimeira && it.esperada.dedo != null && !it.reposicionada }.porMao()

    /**
     * Força média de cada dedo, por mão, com os dedos em ordem, só com as notas acertadas na
     * primeira tentativa e não reposicionadas (sem a nota final, que não tem dedo). Um dedo sem
     * nenhuma dessas notas fica de fora; uma mão sem nenhuma, também.
     */
    val forcaMediaPorDedo: Map<Mao, Map<Int, Double>> = paraAForca.mapValues { (_, daMao) ->
        daMao.groupBy { checkNotNull(it.esperada.dedo) }
            .toSortedMap()
            .mapValues { (_, doDedo) -> doDedo.map { it.forca }.average() }
    }

    /**
     * Coeficiente de variação da força de cada mão: desvio padrão (populacional) dividido pela
     * média, nas mesmas notas de [forcaMediaPorDedo]. 0 é força igual em todas; o "bom" do PLANO §7
     * é até 0,12. Mãos com menos de duas dessas notas ficam de fora.
     */
    val coeficienteDeVariacaoDaForca: Map<Mao, Double> = paraAForca.filterValues { it.size >= 2 }.mapValues { (_, daMao) ->
        val forcas = daMao.map { it.forca.toDouble() }
        val media = forcas.average()
        sqrt(forcas.sumOf { (it - media) * (it - media) } / forcas.size) / media
    }

    /**
     * A sincronia das mãos com os [limites] da fase (`limites_informativos.sincronia` do
     * `progression.json`); `null` se nenhum passo foi medido (por exemplo, numa mão só).
     */
    fun sincronia(limites: LimitesDeSincronia): ResumoDaSincronia? {
        if (diferencasEntreAsMaosNs.isEmpty()) return null
        val ordenadas = diferencasEntreAsMaosNs.sorted()
        val meio = ordenadas.size / 2
        val medianaNs = if (ordenadas.size % 2 == 1) ordenadas[meio].toDouble() else (ordenadas[meio - 1] + ordenadas[meio]) / 2.0
        val medianaMs = medianaNs / NS_POR_MS
        val juntos = ordenadas.count { it <= limites.juntosAteMs * NS_POR_MS }
        return ResumoDaSincronia(
            passosMedidos = ordenadas.size,
            medianaMs = medianaMs,
            fracaoJuntos = juntos.toDouble() / ordenadas.size,
            alerta = ordenadas.size >= limites.minimoDePassos && medianaMs > limites.alertaSeMedianaAcimaDeMs,
        )
    }

    private companion object {
        const val NS_POR_MS = 1_000_000L
    }
}

private fun List<NotaAvaliada>.fracaoNaPrimeira(): Double = count { it.acertouNaPrimeira }.toDouble() / size

private fun List<NotaAvaliada>.porMao(): Map<Mao, List<NotaAvaliada>> = groupBy { it.esperada.mao }.toSortedMap()
