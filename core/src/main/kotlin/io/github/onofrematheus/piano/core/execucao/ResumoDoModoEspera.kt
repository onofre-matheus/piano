package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.alinhamento.MudancaDeOitava
import io.github.onofrematheus.piano.core.alinhamento.Ressincronia
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.alinhamento.ResumoDaSincronia
import io.github.onofrematheus.piano.core.dados.lerDados
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Mao
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * O que se guarda do [ResultadoModoEspera] de uma execução, para o relatório e o histórico, sem
 * precisar refazer o alinhamento (docs/decisoes/0005-execucoes-salvas.md). Os números por nota
 * (tecla, força e instante de cada uma) ficam de fora: se precisar, recalcula-se a partir dos
 * eventos brutos.
 *
 * Guardado como JSON versionado ([paraJson] e [lerResumoDoModoEspera]). As frações vão de 0 a 1.
 */
data class ResumoDoModoEspera(
    /**
     * Notas avaliadas: as esperadas na execução; numa execução interrompida (que não conta), só as
     * tocadas (ou perdidas numa ressincronia) até a interrupção.
     */
    val notas: Int,
    /** Notas tocadas na primeira tentativa (o "31 de 32"). */
    val acertadasNaPrimeira: Int,
    val acertoPrimeiraPorMao: Map<Mao, Double>,
    /** Por grupo (no trecho "primeiro grupo × N", por repetição), em ordem. */
    val acertoPrimeiraPorGrupo: Map<Int, Double>,
    val notasErradas: Int,
    val teclasAntesDeComecar: Int,
    val repeticoesIgnoradas: Int,
    val mudancasDeOitava: List<MudancaDeOitava>,
    val forcaMediaPorDedo: Map<Mao, Map<Int, Double>>,
    val coeficienteDeVariacaoDaForca: Map<Mao, Double>,
    /** Só nas fases que informam a sincronia, e só se algum passo foi medido. */
    val sincronia: ResumoDaSincronia?,
    /** Cada vez que o app acompanhou o aluno que errou e seguiu: o passo, a repetição e as notas perdidas. */
    val ressincronias: List<Ressincronia> = emptyList(),
) {
    init {
        require(notas >= 1) { "Resumo sem notas" }
        require(acertadasNaPrimeira in 0..notas) { "Acertadas na primeira fora de 0..$notas: $acertadasNaPrimeira" }
        require(notasErradas >= 0 && teclasAntesDeComecar >= 0 && repeticoesIgnoradas >= 0) { "Contagem negativa no resumo" }
    }

    /** Fração das notas tocadas na primeira tentativa: o que a aprovação compara com o limiar. */
    val acertoPrimeira: Double get() = acertadasNaPrimeira.toDouble() / notas

    /** O JSON deste resumo, na versão [VERSAO_DO_RESUMO]. */
    fun paraJson(): String = Json.encodeToString(ResumoJson.serializer(), paraJsonInterno())

    companion object {
        /**
         * A versão do JSON que [paraJson] escreve. Suba se o formato mudar; a leitura continua aceitando
         * as antigas.
         *
         * 1: o primeiro formato. 2: com `ressincronias` (a 1 é lida sem nenhuma).
         */
        const val VERSAO_DO_RESUMO = 2

        /** A versão sem `ressincronias`, que a leitura ainda aceita. */
        internal const val VERSAO_SEM_RESSINCRONIAS = 1
    }
}

/**
 * O resumo do [resultado] de uma execução na [fase]. A sincronia só entra se a fase a informa (com os
 * limites dela no `progression.json`).
 */
fun resumir(resultado: ResultadoModoEspera, fase: Fase): ResumoDoModoEspera = ResumoDoModoEspera(
    notas = resultado.notas.size,
    acertadasNaPrimeira = resultado.notas.count { it.acertouNaPrimeira },
    acertoPrimeiraPorMao = resultado.acertoPrimeiraPorMao,
    acertoPrimeiraPorGrupo = resultado.acertoPrimeiraPorGrupo,
    notasErradas = resultado.notasErradas,
    teclasAntesDeComecar = resultado.teclasAntesDeComecar,
    repeticoesIgnoradas = resultado.repeticoesIgnoradas,
    mudancasDeOitava = resultado.mudancasDeOitava,
    forcaMediaPorDedo = resultado.forcaMediaPorDedo,
    coeficienteDeVariacaoDaForca = resultado.coeficienteDeVariacaoDaForca,
    sincronia = fase.limitesDeSincronia?.let { resultado.sincronia(it) },
    ressincronias = resultado.ressincronias,
)

/**
 * Lê o resumo guardado por [ResumoDoModoEspera.paraJson]. Qualquer problema (JSON malformado, versão
 * desconhecida, campo faltando ou valor fora do permitido) lança [DadosInvalidosException].
 */
fun lerResumoDoModoEspera(json: String): ResumoDoModoEspera {
    val versao = try {
        SO_A_VERSAO.decodeFromString(VersaoJson.serializer(), json).versao
    } catch (e: SerializationException) {
        throw DadosInvalidosException("Resumo da execução inválido: sem versão ou malformado (${e.message})", e)
    } catch (e: IllegalArgumentException) {
        throw DadosInvalidosException("Resumo da execução inválido: sem versão ou malformado (${e.message})", e)
    }
    if (versao != ResumoDoModoEspera.VERSAO_DO_RESUMO && versao != ResumoDoModoEspera.VERSAO_SEM_RESSINCRONIAS) {
        throw DadosInvalidosException(
            "Resumo da execução na versão $versao; esta versão do app lê da ${ResumoDoModoEspera.VERSAO_SEM_RESSINCRONIAS} " +
                "à ${ResumoDoModoEspera.VERSAO_DO_RESUMO}",
        )
    }
    return lerDados(json, ResumoJson.serializer(), "Resumo da execução") { it.paraResumo() }
}

/** Só para descobrir a versão antes de ler o resto (que pode ter outro formato). */
private val SO_A_VERSAO = Json { ignoreUnknownKeys = true }

@Serializable
private class VersaoJson(val versao: Int)

@Serializable
private class ResumoJson(
    val versao: Int,
    val modo: String,
    val notas: Int,
    @SerialName("acertadas_na_primeira") val acertadasNaPrimeira: Int,
    @SerialName("acerto_primeira_por_mao") val acertoPrimeiraPorMao: Map<String, Double>,
    @SerialName("acerto_primeira_por_grupo") val acertoPrimeiraPorGrupo: Map<Int, Double>,
    @SerialName("notas_erradas") val notasErradas: Int,
    @SerialName("teclas_antes_de_comecar") val teclasAntesDeComecar: Int,
    @SerialName("repeticoes_ignoradas") val repeticoesIgnoradas: Int,
    @SerialName("mudancas_de_oitava") val mudancasDeOitava: List<MudancaJson>,
    @SerialName("forca_media_por_dedo") val forcaMediaPorDedo: Map<String, Map<Int, Double>>,
    @SerialName("coeficiente_de_variacao_da_forca") val coeficienteDeVariacaoDaForca: Map<String, Double>,
    val sincronia: SincroniaJson?,
    /** Desde a versão 2; na 1, não existe. */
    val ressincronias: List<RessincroniaJson>? = null,
)

@Serializable
private class RessincroniaJson(
    val grupo: Int,
    val passo: Int,
    @SerialName("passos_perdidos") val passosPerdidos: Int,
    @SerialName("notas_perdidas") val notasPerdidas: Int,
)

@Serializable
private class MudancaJson(val mao: String, val grupo: Int, val oitavas: Int)

@Serializable
private class SincroniaJson(
    @SerialName("passos_medidos") val passosMedidos: Int,
    @SerialName("mediana_ms") val medianaMs: Double,
    @SerialName("fracao_juntos") val fracaoJuntos: Double,
    val alerta: Boolean,
)

private const val MODO_ESPERA = "espera"

private val NOMES_DAS_MAOS = mapOf(Mao.DIREITA to "direita", Mao.ESQUERDA to "esquerda")
private val MAOS_PELO_NOME = NOMES_DAS_MAOS.entries.associate { (mao, nome) -> nome to mao }

private fun Mao.nome(): String = NOMES_DAS_MAOS.getValue(this)

private fun mao(nome: String): Mao =
    MAOS_PELO_NOME[nome] ?: throw IllegalArgumentException("mão \"$nome\" desconhecida; use \"direita\" ou \"esquerda\"")

private fun <V> Map<String, V>.porMao(): Map<Mao, V> = entries.associate { (nome, valor) -> mao(nome) to valor }.toSortedMap()

private fun ResumoDoModoEspera.paraJsonInterno() = ResumoJson(
    versao = ResumoDoModoEspera.VERSAO_DO_RESUMO,
    modo = MODO_ESPERA,
    notas = notas,
    acertadasNaPrimeira = acertadasNaPrimeira,
    acertoPrimeiraPorMao = acertoPrimeiraPorMao.mapKeys { it.key.nome() },
    acertoPrimeiraPorGrupo = acertoPrimeiraPorGrupo,
    notasErradas = notasErradas,
    teclasAntesDeComecar = teclasAntesDeComecar,
    repeticoesIgnoradas = repeticoesIgnoradas,
    mudancasDeOitava = mudancasDeOitava.map { MudancaJson(it.mao.nome(), it.grupo, it.oitavas) },
    forcaMediaPorDedo = forcaMediaPorDedo.mapKeys { it.key.nome() },
    coeficienteDeVariacaoDaForca = coeficienteDeVariacaoDaForca.mapKeys { it.key.nome() },
    sincronia = sincronia?.let { SincroniaJson(it.passosMedidos, it.medianaMs, it.fracaoJuntos, it.alerta) },
    ressincronias = ressincronias.map { RessincroniaJson(it.grupo, it.passo, it.passosPerdidos, it.notasPerdidas) },
)

private fun ResumoJson.paraResumo(): ResumoDoModoEspera {
    require(modo == MODO_ESPERA) { "modo \"$modo\" desconhecido; a versão $versao só tem \"$MODO_ESPERA\"" }
    if (versao == ResumoDoModoEspera.VERSAO_SEM_RESSINCRONIAS) {
        require(ressincronias == null) { "ressincronias não existe na versão $versao" }
    } else {
        requireNotNull(ressincronias) { "falta ressincronias (obrigatório desde a versão 2)" }
    }
    return ResumoDoModoEspera(
        notas = notas,
        acertadasNaPrimeira = acertadasNaPrimeira,
        acertoPrimeiraPorMao = acertoPrimeiraPorMao.porMao(),
        acertoPrimeiraPorGrupo = acertoPrimeiraPorGrupo.toSortedMap(),
        notasErradas = notasErradas,
        teclasAntesDeComecar = teclasAntesDeComecar,
        repeticoesIgnoradas = repeticoesIgnoradas,
        mudancasDeOitava = mudancasDeOitava.map { MudancaDeOitava(mao(it.mao), it.grupo, it.oitavas) },
        forcaMediaPorDedo = forcaMediaPorDedo.porMao().mapValues { it.value.toSortedMap() },
        coeficienteDeVariacaoDaForca = coeficienteDeVariacaoDaForca.porMao(),
        sincronia = sincronia?.let { ResumoDaSincronia(it.passosMedidos, it.medianaMs, it.fracaoJuntos, it.alerta) },
        ressincronias = ressincronias.orEmpty().map { Ressincronia(it.grupo, it.passo, it.passosPerdidos, it.notasPerdidas) },
    )
}
