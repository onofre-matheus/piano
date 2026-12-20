package io.github.onofrematheus.piano.core.calibracao

import io.github.onofrematheus.piano.core.dados.lerDados
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Uma calibração aceita, para guardar (docs/decisoes/0008-metronomo-e-calibracao.md, §6): o atraso e a
 * dispersão, quantos cliques tiveram tecla, por onde o som saiu, as versões e a [medicao] bruta
 * (relativa ao primeiro clique), para recalcular se o algoritmo melhorar.
 *
 * [inicioEpochMs] é o relógio de parede no Começar: só para a data, nunca para medir.
 */
data class Calibracao(
    val inicioEpochMs: Long,
    val atrasoNs: Long,
    val dispersaoNs: Long,
    val cliquesCasados: Int,
    val cliques: Int,
    val saida: SaidaDeAudio,
    val versaoDoApp: String,
    val versaoDasRegras: Int,
    val medicao: MedicaoDaCalibracao,
) {
    init {
        require(cliquesCasados in 1..cliques) { "cliques casados fora de 1 a $cliques: $cliquesCasados" }
        require(dispersaoNs >= 0) { "dispersão negativa: $dispersaoNs" }
    }

    fun salva(id: Long): CalibracaoSalva = CalibracaoSalva(id, this)
}

/** Uma [Calibracao] guardada, com o [id] (a ordem em que foram salvas). */
data class CalibracaoSalva(val id: Long, val calibracao: Calibracao)

/**
 * Onde ficam as calibrações (no app, o Room). A que vale é a [ultima]; as anteriores ficam como
 * histórico. As funções podem ser chamadas da main thread: a implementação faz o IO fora dela.
 */
interface RepositorioDeCalibracoes {

    /** Guarda a [calibracao] e devolve o id. */
    suspend fun salvar(calibracao: Calibracao): Long

    /** A calibração salva por último, ou `null` se nunca houve uma. */
    suspend fun ultima(): CalibracaoSalva?
}

/** A [MedicaoDaCalibracao], relativa ao primeiro clique, em JSON com `"versao": 1` (a coluna `medicao_json`). */
fun MedicaoDaCalibracao.paraJson(): String {
    val relativa = relativa()
    return JSON.encodeToString(
        MedicaoJson.serializer(),
        MedicaoJson(
            versao = VERSAO_DA_MEDICAO,
            bpm = relativa.bpm,
            temposPorCompasso = relativa.temposPorCompasso,
            temposDeContagem = relativa.temposDeContagem,
            cliquesNs = relativa.cliquesNs,
            toquesNs = relativa.toquesNs,
        ),
    )
}

/** Lê a medição gravada por [paraJson]; recusa, com o motivo, versão desconhecida e valores impossíveis. */
fun lerMedicaoDaCalibracao(json: String): MedicaoDaCalibracao =
    lerDados(json, MedicaoJson.serializer(), "medição da calibração") { lida ->
        require(lida.versao == VERSAO_DA_MEDICAO) { "versão ${lida.versao} desconhecida; o app lê a $VERSAO_DA_MEDICAO" }
        MedicaoDaCalibracao(lida.bpm, lida.temposPorCompasso, lida.temposDeContagem, lida.cliquesNs, lida.toquesNs)
    }

private const val VERSAO_DA_MEDICAO = 1

private val JSON = Json { encodeDefaults = true }

@Serializable
private class MedicaoJson(
    val versao: Int,
    val bpm: Int,
    @SerialName("tempos_por_compasso") val temposPorCompasso: Int,
    @SerialName("tempos_de_contagem") val temposDeContagem: Int,
    @SerialName("cliques_ns") val cliquesNs: List<Long?>,
    @SerialName("toques_ns") val toquesNs: List<Long>,
)
