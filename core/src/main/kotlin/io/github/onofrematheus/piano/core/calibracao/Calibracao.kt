package io.github.onofrematheus.piano.core.calibracao

import io.github.onofrematheus.piano.core.metronomo.GradeDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.MotorDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Os números da calibração do atraso, do bloco `calibracao` do `progression.json`
 * (docs/decisoes/0008-metronomo-e-calibracao.md, §5).
 *
 * A grade: [bpm], [temposPorCompasso], [compassosDeContagem] e [cliques] (os cliques para tocar
 * junto, depois da contagem). A aceitação: pelo menos [minimoDeCliquesCasados] cliques com uma tecla,
 * atraso entre [atrasoMinimoMs] e [atrasoMaximoMs] e dispersão (desvio absoluto mediano) até
 * [dispersaoMaximaMs], os dois arredondados em ms como aparecem na tela. Meio intervalo entre cliques tem
 * de ser maior que o maior atraso aceito, para cá e para lá: senão a tecla de um clique cairia na janela
 * do seguinte.
 *
 * Antes de começar: o volume de mídia abaixo de [volumeMinimoPct] % do máximo ganha um aviso ([volumeBaixo]).
 */
data class RegraDeCalibracao(
    val bpm: Int,
    val temposPorCompasso: Int,
    val compassosDeContagem: Int,
    val cliques: Int,
    val minimoDeCliquesCasados: Int,
    val dispersaoMaximaMs: Int,
    val atrasoMinimoMs: Int,
    val atrasoMaximoMs: Int,
    val volumeMinimoPct: Int,
) {
    init {
        require(bpm in GradeDoMetronomo.BPM_MINIMO..GradeDoMetronomo.BPM_MAXIMO) {
            "bpm deve estar entre ${GradeDoMetronomo.BPM_MINIMO} e ${GradeDoMetronomo.BPM_MAXIMO}: $bpm"
        }
        require(temposPorCompasso in 1..16) { "tempos_por_compasso deve estar entre 1 e 16: $temposPorCompasso" }
        require(compassosDeContagem in 0..4) { "compassos_de_contagem deve estar entre 0 e 4: $compassosDeContagem" }
        require(cliques in 2..CLIQUES_MAXIMO) { "cliques deve estar entre 2 e $CLIQUES_MAXIMO: $cliques" }
        require(minimoDeCliquesCasados in 1..cliques) {
            "minimo_de_cliques_casados deve estar entre 1 e cliques ($cliques): $minimoDeCliquesCasados"
        }
        require(dispersaoMaximaMs >= 1) { "dispersao_maxima_ms deve ser pelo menos 1: $dispersaoMaximaMs" }
        require(atrasoMinimoMs < atrasoMaximoMs) {
            "atraso_minimo_ms ($atrasoMinimoMs) deve ser menor que atraso_maximo_ms ($atrasoMaximoMs)"
        }
        require(volumeMinimoPct in 0..100) { "volume_minimo_pct deve estar entre 0 e 100: $volumeMinimoPct" }
        val meioIntervaloMs = MS_POR_MINUTO / bpm / 2
        require(atrasoMaximoMs < meioIntervaloMs && -atrasoMinimoMs < meioIntervaloMs) {
            "a $bpm BPM, meio intervalo entre cliques ($meioIntervaloMs ms) tem de ser maior que o atraso aceito, " +
                "para os dois lados ($atrasoMinimoMs a $atrasoMaximoMs ms): baixe o bpm ou a faixa"
        }
    }

    /** A grade que o metrônomo toca na calibração. */
    fun grade(): GradeDoMetronomo = GradeDoMetronomo(bpm, temposPorCompasso, compassosDeContagem, cliques)

    val dispersaoMaximaNs: Long get() = dispersaoMaximaMs * NS_POR_MS
    val atrasoMinimoNs: Long get() = atrasoMinimoMs * NS_POR_MS
    val atrasoMaximoNs: Long get() = atrasoMaximoMs * NS_POR_MS

    /**
     * Quanto dura a calibração, do Começar até a tela mostrar o resultado, em segundos inteiros
     * arredondados para cima: o silêncio antes do primeiro clique, os cliques e o meio intervalo
     * depois do último (para a tecla dele chegar).
     */
    fun duracaoS(): Int {
        val grade = grade()
        val ultimoNs = grade.nsDoTempo(grade.totalDeTempos - 1)
        return ceil(MotorDoMetronomo.SILENCIO_ANTES_S + (ultimoNs + grade.intervaloNs / 2) / NS_POR_S).toInt()
    }

    /** O volume de mídia está abaixo do mínimo para ouvir bem os cliques com o piano soando. */
    fun volumeBaixo(volume: VolumeDeMidia): Boolean = volume.atual.toLong() * 100 < volumeMinimoPct.toLong() * volume.maximo

    private companion object {
        const val CLIQUES_MAXIMO = 64
        const val MS_POR_MINUTO = 60_000
        const val NS_POR_S = 1_000_000_000.0
    }
}

/** O volume de mídia do celular: [atual] de 0 a [maximo] (os passos do botão de volume). */
data class VolumeDeMidia(val atual: Int, val maximo: Int) {
    init {
        require(maximo >= 1) { "volume máximo inválido: $maximo" }
        require(atual in 0..maximo) { "volume fora de 0 a $maximo: $atual" }
    }
}

/**
 * O que a calibração mediu, sem interpretação: o bruto que se guarda (regra 5), para recalcular se o
 * algoritmo melhorar.
 *
 * - [cliquesNs]: o instante em que cada clique da grade soou, na ordem (contagem primeiro), ou
 *   `null` se o celular não informou.
 * - [toquesNs]: o instante de cada tecla abaixada (nota ligada), na ordem em que chegaram.
 * - Diagnóstico do som: [saltosDoRelogio] (quantas vezes o relógio do áudio adotou um salto) e a
 *   saída do som quando o primeiro clique foi confirmado ([saidaNoInicio], `null` se nenhum foi) e
 *   no fim ([saidaNoFim]). Se as duas são conhecidas e diferentes, a saída mudou no meio.
 *
 * Todos no mesmo relógio: ao medir, o de `System.nanoTime()`; lida do banco, a medição vem com os
 * instantes relativos ao primeiro clique com instante ([relativa]). Só as diferenças importam.
 */
data class MedicaoDaCalibracao(
    val bpm: Int,
    val temposPorCompasso: Int,
    val temposDeContagem: Int,
    val cliquesNs: List<Long?>,
    val toquesNs: List<Long>,
    val saltosDoRelogio: Int = 0,
    val saidaNoInicio: SaidaDeAudio? = null,
    val saidaNoFim: SaidaDeAudio = SaidaDeAudio.DESCONHECIDA,
) {
    init {
        require(bpm in GradeDoMetronomo.BPM_MINIMO..GradeDoMetronomo.BPM_MAXIMO) { "bpm inválido: $bpm" }
        require(temposPorCompasso >= 1) { "tempos por compasso inválido: $temposPorCompasso" }
        require(temposDeContagem in 0 until cliquesNs.size) {
            "a contagem ($temposDeContagem) tem de deixar cliques para tocar junto (${cliquesNs.size} no total)"
        }
        require(instantesAvancam(cliquesNs)) { "os instantes dos cliques têm de avançar" }
        require(saltosDoRelogio >= 0) { "saltos do relógio negativos: $saltosDoRelogio" }
    }

    /** Os cliques depois da contagem (os de tocar junto). */
    val cliquesAvaliados: Int get() = cliquesNs.size - temposDeContagem

    /** Quantos cliques (contagem incluída) têm o instante em que soaram. */
    val cliquesComInstante: Int get() = cliquesNs.count { it != null }

    /** A saída do som mudou entre o primeiro clique confirmado e o fim (as duas conhecidas e diferentes). */
    val saidaMudou: Boolean get() = SaidaDeAudio.mudou(saidaNoInicio, saidaNoFim)

    /** A mesma medição com os instantes relativos ao primeiro clique com instante (ou como está, se não houver nenhum). */
    fun relativa(): MedicaoDaCalibracao {
        val origem = cliquesNs.firstOrNull { it != null } ?: return this
        return copy(cliquesNs = cliquesNs.map { it?.minus(origem) }, toquesNs = toquesNs.map { it - origem })
    }
}

/**
 * Um intervalo em ns, em milissegundos inteiros, arredondado como aparece na tela (meio para longe do
 * zero): 30,4 ms dá 30; 30,5 ms dá 31; −12,5 ms dá −13; −0,4 ms dá 0.
 */
fun msArredondados(ns: Long): Long {
    val ms = (abs(ns) + NS_POR_MS / 2) / NS_POR_MS
    return if (ns < 0) -ms else ms
}

/**
 * Os instantes conhecidos (os que não são `null`) avançam, um depois do outro. Uma medição cujos
 * cliques não avançam é impossível: quem recebe instantes do metrônomo confere isto antes de montar a
 * [MedicaoDaCalibracao] e trata como "sem horário do som", em vez de deixar o app fechar.
 */
fun instantesAvancam(cliquesNs: List<Long?>): Boolean {
    var anterior: Long? = null
    for (instante in cliquesNs) {
        if (instante == null) continue
        if (anterior != null && instante <= anterior) return false
        anterior = instante
    }
    return true
}

/** O resultado de [calibrar]. */
sealed interface ResultadoDaCalibracao {

    /**
     * Medida: o [atrasoNs] (mediana de tecla − clique; pode ser um pouco negativo, se o aluno antecipa),
     * a [dispersaoNs] (desvio absoluto mediano) e quantos cliques tiveram tecla ([casados] de [cliques]).
     */
    data class Aceita(val atrasoNs: Long, val dispersaoNs: Long, val casados: Int, val cliques: Int) : ResultadoDaCalibracao

    data class Recusada(val motivo: MotivoDaRecusa) : ResultadoDaCalibracao
}

/** Por que a calibração não mediu o atraso. */
sealed interface MotivoDaRecusa {
    /** O celular não informou o instante de cliques suficientes ([comHorario] dos de tocar junto). */
    data class SemHorarioDoSom(val comHorario: Int, val minimo: Int) : MotivoDaRecusa

    data class PoucasTeclas(val casados: Int, val cliques: Int, val minimo: Int) : MotivoDaRecusa

    data class Espalhado(val dispersaoNs: Long, val maximaNs: Long) : MotivoDaRecusa

    data class AtrasoGrandeDemais(val atrasoNs: Long, val maximoNs: Long) : MotivoDaRecusa

    data class AdiantadoDemais(val atrasoNs: Long, val minimoNs: Long) : MotivoDaRecusa

    /** A saída do som mudou no meio (o fone ou a caixa Bluetooth conectou ou desconectou). */
    data object SaidaMudou : MotivoDaRecusa
}

/** A versão das regras de [calibrar]: suba sempre que a mesma medição passar a dar outro resultado. */
const val VERSAO_DAS_REGRAS_DA_CALIBRACAO = 2

/**
 * O atraso a partir da [medicao], pelos limites da [regra] (docs/decisoes/0008-metronomo-e-calibracao.md, §5):
 *
 * 1. Cada tecla vai para o clique com instante mais perto dela (os da contagem também), se estiver a
 *    menos de meio intervalo dele. As dos cliques da contagem, e as longe de todos, são ignoradas.
 * 2. Estimativa: a mediana de todos esses desvios. Em cada clique fica a tecla mais perto da
 *    estimativa (uma tecla a mais, um acorde ou um repique não mudam o resultado).
 * 3. Atraso: a mediana dos desvios que ficaram; dispersão: o desvio absoluto mediano em volta dele.
 *
 * Recusa, nesta ordem: a saída do som mudou no meio, instantes de cliques de menos (o celular não
 * informou), cliques com tecla de menos, atraso acima do máximo, atraso abaixo do mínimo e, por
 * último, dispersão acima do máximo. O atraso fora da faixa vem antes da dispersão porque trata a
 * causa: quem espera ouvir o clique para tocar, ou corre na frente dele, costuma também espalhar os
 * toques. O atraso e a dispersão são comparados arredondados em ms ([msArredondados]), como aparecem no
 * texto: 150,4 ms passa, 150,6 ms ("151") não; −80,4 ms passa, −80,6 ms ("81 antes") não; 30,4 ms de
 * dispersão passa, 30,6 ms ("31") não.
 */
fun calibrar(medicao: MedicaoDaCalibracao, regra: RegraDeCalibracao): ResultadoDaCalibracao {
    if (medicao.saidaMudou) return ResultadoDaCalibracao.Recusada(MotivoDaRecusa.SaidaMudou)
    val avaliados = medicao.temposDeContagem until medicao.cliquesNs.size
    val comHorario = avaliados.count { medicao.cliquesNs[it] != null }
    if (comHorario < regra.minimoDeCliquesCasados) {
        return ResultadoDaCalibracao.Recusada(MotivoDaRecusa.SemHorarioDoSom(comHorario, regra.minimoDeCliquesCasados))
    }
    val meioIntervaloNs = NS_POR_MINUTO / medicao.bpm / 2
    val conhecidos = medicao.cliquesNs.withIndex().mapNotNull { (indice, instante) -> instante?.let { indice to it } }
    val desviosPorClique = sortedMapOf<Int, MutableList<Long>>()
    for (toque in medicao.toquesNs) {
        val (indice, instante) = conhecidos.minBy { (_, instante) -> abs(toque - instante) }
        val desvio = toque - instante
        if (abs(desvio) >= meioIntervaloNs || indice < medicao.temposDeContagem) continue
        desviosPorClique.getOrPut(indice) { mutableListOf() } += desvio
    }
    val casados = desviosPorClique.size
    if (casados < regra.minimoDeCliquesCasados) {
        return ResultadoDaCalibracao.Recusada(
            MotivoDaRecusa.PoucasTeclas(casados, medicao.cliquesAvaliados, regra.minimoDeCliquesCasados),
        )
    }
    val estimativa = mediana(desviosPorClique.values.flatten())
    val escolhidos = desviosPorClique.values.map { desvios -> desvios.minBy { abs(it - estimativa) } }
    val atraso = mediana(escolhidos)
    val dispersao = mediana(escolhidos.map { abs(it - atraso) })
    val atrasoMs = msArredondados(atraso)
    val motivo = when {
        atrasoMs > regra.atrasoMaximoMs -> MotivoDaRecusa.AtrasoGrandeDemais(atraso, regra.atrasoMaximoNs)
        atrasoMs < regra.atrasoMinimoMs -> MotivoDaRecusa.AdiantadoDemais(atraso, regra.atrasoMinimoNs)
        msArredondados(dispersao) > regra.dispersaoMaximaMs -> MotivoDaRecusa.Espalhado(dispersao, regra.dispersaoMaximaNs)
        else -> null
    }
    return if (motivo == null) {
        ResultadoDaCalibracao.Aceita(atraso, dispersao, casados, medicao.cliquesAvaliados)
    } else {
        ResultadoDaCalibracao.Recusada(motivo)
    }
}

/** A mediana de [valores] (não vazia); com uma quantidade par, a média das duas do meio, arredondada para baixo. */
internal fun mediana(valores: List<Long>): Long {
    require(valores.isNotEmpty()) { "mediana de nada" }
    val ordenados = valores.sorted()
    val meio = ordenados.size / 2
    return if (ordenados.size % 2 == 1) ordenados[meio] else Math.floorDiv(ordenados[meio - 1] + ordenados[meio], 2L)
}

private const val NS_POR_MS = 1_000_000L
private const val NS_POR_MINUTO = 60_000_000_000L
