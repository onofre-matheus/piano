package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.dados.lerDados
import io.github.onofrematheus.piano.core.dados.noCampo
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.LimitesDeSincronia
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.Metrica
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.model.RegraDeAprovacao
import io.github.onofrematheus.piano.core.model.Trecho
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Lê as fases do `progression.json` a partir do texto [json] (PLANO §5).
 *
 * Formato de cada fase: `numero`, `nome`, `trecho` (`{"tipo": "primeiro_grupo", "repeticoes": 4}`,
 * `{"tipo": "subida"}` ou `{"tipo": "completo"}`), `maos` (`direita`, `esquerda` ou `juntas`),
 * `modo` (por enquanto só `espera`), `avalia` e `informa` (listas de `notas`, `sincronia`,
 * `igualdade_de_forca`) e `aprovacao` (`execucoes_seguidas` e `acerto_primeira_minimo`, uma fração:
 * 0.95 = 95%). As fases 4 a 6 vão acrescentar campos (figura, BPM, outra regra de aprovação).
 *
 * Só quem informa a sincronia tem `limites_informativos`:
 * `{"sincronia": {"juntos_ate_ms": 50, "alerta_se_mediana_acima_de_ms": 150, "minimo_de_passos": 16}}`.
 * O bloco vazio é recusado. Como o nome diz,
 * esses limites só descrevem a execução no relatório e **não contam para a aprovação**, que vem
 * só de `aprovacao` (docs/decisoes/0004-alinhamento-modo-espera.md).
 *
 * Qualquer problema lança [DadosInvalidosException], com a fase, o campo e o motivo.
 */
fun lerProgressao(json: String): Progressao =
    lerDados(json, ProgressaoJson.serializer(), "progression.json") { lido ->
        Progressao(lido.fases.map { fase -> noCampo("fase ${fase.numero}") { fase.paraFase() } })
    }

@Serializable
private class ProgressaoJson(val fases: List<FaseJson>)

@Serializable
private class FaseJson(
    val numero: Int,
    val nome: String,
    val trecho: TrechoJson,
    val maos: String,
    val modo: String,
    val avalia: List<String>,
    val informa: List<String>,
    val aprovacao: AprovacaoJson,
    @SerialName("limites_informativos") val limitesInformativos: LimitesInformativosJson? = null,
)

@Serializable
private class TrechoJson(
    val tipo: String,
    val repeticoes: Int? = null,
)

@Serializable
private class AprovacaoJson(
    @SerialName("execucoes_seguidas") val execucoesSeguidas: Int,
    @SerialName("acerto_primeira_minimo") val acertoPrimeiraMinimo: Double,
)

@Serializable
private class LimitesInformativosJson(
    val sincronia: SincroniaJson? = null,
)

@Serializable
private class SincroniaJson(
    @SerialName("juntos_ate_ms") val juntosAteMs: Int,
    @SerialName("alerta_se_mediana_acima_de_ms") val alertaSeMedianaAcimaDeMs: Int,
    @SerialName("minimo_de_passos") val minimoDePassos: Int,
)

private val MAOS = mapOf("direita" to Maos.DIREITA, "esquerda" to Maos.ESQUERDA, "juntas" to Maos.JUNTAS)
private val MODOS = mapOf("espera" to Modo.ESPERA)
private val METRICAS = mapOf(
    "notas" to Metrica.NOTAS,
    "sincronia" to Metrica.SINCRONIA,
    "igualdade_de_forca" to Metrica.IGUALDADE_DE_FORCA,
)

private fun FaseJson.paraFase() = Fase(
    numero = numero,
    nome = nome,
    trecho = noCampo("trecho") { trecho.paraTrecho() },
    maos = noCampo("maos") { escolher(maos, MAOS) },
    modo = noCampo("modo") { escolher(modo, MODOS) },
    avalia = noCampo("avalia") { avalia.map { escolher(it, METRICAS) } },
    informa = noCampo("informa") { informa.map { escolher(it, METRICAS) } },
    aprovacao = noCampo("aprovacao") { RegraDeAprovacao(aprovacao.execucoesSeguidas, aprovacao.acertoPrimeiraMinimo) },
    limitesDeSincronia = limitesInformativos?.let { limites ->
        noCampo("limites_informativos") {
            val sincronia = requireNotNull(limites.sincronia) { "vazio; use {\"sincronia\": {...}} ou tire o bloco" }
            noCampo("sincronia") {
                LimitesDeSincronia(sincronia.juntosAteMs, sincronia.alertaSeMedianaAcimaDeMs, sincronia.minimoDePassos)
            }
        }
    },
)

private fun TrechoJson.paraTrecho(): Trecho = when (tipo) {
    "primeiro_grupo" -> Trecho.PrimeiroGrupo(
        requireNotNull(repeticoes) { "o trecho primeiro_grupo precisa de repeticoes" },
    )
    "subida", "completo" -> {
        require(repeticoes == null) { "repeticoes só vale para o trecho primeiro_grupo" }
        if (tipo == "subida") Trecho.Subida else Trecho.Completo
    }
    else -> throw IllegalArgumentException("tipo \"$tipo\" desconhecido; use \"primeiro_grupo\", \"subida\" ou \"completo\"")
}

private fun <T> escolher(valor: String, opcoes: Map<String, T>): T =
    opcoes[valor] ?: throw IllegalArgumentException(
        "\"$valor\" não é um valor aceito; use ${opcoes.keys.joinToString(" ou ") { "\"$it\"" }}",
    )
