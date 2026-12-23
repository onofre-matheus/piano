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
 * Onde ficam as calibrações (no app, o Room). Vale a última de cada saída do som ([ultimasPorSaida] e
 * [calibracaoQueVale]); as anteriores ficam como histórico. As funções podem ser chamadas da main
 * thread: a implementação faz o IO fora dela.
 */
interface RepositorioDeCalibracoes {

    /** Guarda a [calibracao] e devolve o id. */
    suspend fun salvar(calibracao: Calibracao): Long

    /** A calibração salva por último em cada saída do som (no máximo uma por saída), na ordem do id. */
    suspend fun ultimasPorSaida(): List<CalibracaoSalva>
}

/**
 * A calibração vale nas regras de hoje: foi medida com a [VERSAO_DAS_REGRAS_DA_CALIBRACAO] atual. Uma
 * de regras antigas (por exemplo, a versão 1, que aceitava até 400 ms) fica guardada, mas não vale:
 * a saída dela aparece como não calibrada.
 */
val CalibracaoSalva.valeNasRegrasDeHoje: Boolean
    get() = calibracao.versaoDasRegras == VERSAO_DAS_REGRAS_DA_CALIBRACAO

/**
 * A calibração que vale para a [saida] do som de agora, entre as [ultimas] (as últimas de cada saída,
 * ou todas): a salva por último com essa mesma saída e nas regras de hoje ([valeNasRegrasDeHoje]), ou
 * `null` se ela nunca foi calibrada assim. O atraso do Bluetooth não serve para o alto-falante, nem o
 * contrário.
 *
 * Se o celular não diz por onde o som sai agora ([SaidaDeAudio.DESCONHECIDA]), vale a salva por último,
 * de qualquer saída: é o melhor palpite.
 */
fun calibracaoQueVale(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio): CalibracaoSalva? {
    val valem = ultimas.filter { it.valeNasRegrasDeHoje }
    return if (saida == SaidaDeAudio.DESCONHECIDA) {
        valem.maxByOrNull { it.id }
    } else {
        valem.filter { it.calibracao.saida == saida }.maxByOrNull { it.id }
    }
}

/**
 * A [MedicaoDaCalibracao], relativa ao primeiro clique, em JSON com `"versao": 2` (a coluna
 * `medicao_json`). Além dos instantes, vão o diagnóstico do som: os saltos do relógio, quantos cliques
 * tiveram instante e a saída do som no primeiro clique confirmado e no fim.
 */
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
            saltosDoRelogio = relativa.saltosDoRelogio,
            cliquesComInstante = relativa.cliquesComInstante,
            saidaNoInicio = relativa.saidaNoInicio?.codigo,
            saidaNoFim = relativa.saidaNoFim.codigo,
        ),
    )
}

/**
 * Lê a medição gravada por [paraJson]; recusa, com o motivo, versão desconhecida e valores impossíveis.
 * A versão 1 (das primeiras versões de teste) não tinha o diagnóstico do som: ele volta como
 * desconhecido. O `cliques_com_instante` gravado é só para quem lê o JSON: a leitura o tira de
 * `cliques_ns` e ignora o gravado, mesmo que não bata.
 */
fun lerMedicaoDaCalibracao(json: String): MedicaoDaCalibracao =
    lerDados(json, MedicaoJson.serializer(), "medição da calibração") { lida ->
        require(lida.versao in 1..VERSAO_DA_MEDICAO) { "versão ${lida.versao} desconhecida; o app lê até a $VERSAO_DA_MEDICAO" }
        MedicaoDaCalibracao(
            bpm = lida.bpm,
            temposPorCompasso = lida.temposPorCompasso,
            temposDeContagem = lida.temposDeContagem,
            cliquesNs = lida.cliquesNs,
            toquesNs = lida.toquesNs,
            saltosDoRelogio = lida.saltosDoRelogio,
            saidaNoInicio = lida.saidaNoInicio?.let(SaidaDeAudio::doCodigo),
            saidaNoFim = SaidaDeAudio.doCodigo(lida.saidaNoFim),
        )
    }

private const val VERSAO_DA_MEDICAO = 2

private val JSON = Json { encodeDefaults = true }

@Serializable
private class MedicaoJson(
    val versao: Int,
    val bpm: Int,
    @SerialName("tempos_por_compasso") val temposPorCompasso: Int,
    @SerialName("tempos_de_contagem") val temposDeContagem: Int,
    @SerialName("cliques_ns") val cliquesNs: List<Long?>,
    @SerialName("toques_ns") val toquesNs: List<Long>,
    @SerialName("saltos_do_relogio") val saltosDoRelogio: Int = 0,
    @SerialName("cliques_com_instante") val cliquesComInstante: Int? = null,
    @SerialName("saida_no_inicio") val saidaNoInicio: String? = null,
    @SerialName("saida_no_fim") val saidaNoFim: String = "desconhecida",
)
