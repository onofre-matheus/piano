package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.alinhamento.RegraDeRessincronia
import io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao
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
 * Antes das fases, seis números que valem para todas:
 * - `consolidar_apos_reprovadas_seguidas`: depois de quantas reprovadas seguidas o relatório sugere
 *   consolidar (PLANO §5, "recuo sem punição");
 * - `duracao_maxima_da_execucao_min`: a execução que passa disso é encerrada e descartada (de 1 a 10:
 *   o banco só garante a volta de gravações de até cerca de 11 minutos);
 * - `mostrar_a_nota_apos_erradas`: no modo espera, depois de quantas teclas erradas na mesma nota a
 *   tela Tocando diz qual é a nota e o dedo;
 * - `arredondar_volume_pct`: o volume de cada dedo, no relatório, vai arredondado ao múltiplo mais
 *   próximo deste número (5: 79% vira 80%), de 1 a 100;
 * - `ressincronizar_apos_passos` e `ressincronizar_ate_passos_perdidos`: no modo espera, depois de uma
 *   tecla errada, o app acompanha o aluno que segue tocando tantos passos seguidos do trecho,
 *   começando até tantos passos adiante (os dois pelo menos 1; docs/decisoes/0004-alinhamento-modo-espera.md).
 *
 * Depois, o bloco `calibracao` (a calibração do atraso, docs/decisoes/0008-metronomo-e-calibracao.md):
 * `bpm`, `tempos_por_compasso`, `compassos_de_contagem` e `cliques` (a grade: contagem e depois os
 * cliques para tocar junto), `minimo_de_cliques_casados`, `dispersao_maxima_ms`, `atraso_minimo_ms`,
 * `atraso_maximo_ms` e `volume_minimo_pct` (ver [RegraDeCalibracao]).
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
        Progressao(
            fases = lido.fases.map { fase -> noCampo("fase ${fase.numero}") { fase.paraFase() } },
            consolidarAposReprovadasSeguidas = noCampo("consolidar_apos_reprovadas_seguidas") {
                require(lido.consolidarAposReprovadasSeguidas >= 1) { "deve ser pelo menos 1: ${lido.consolidarAposReprovadasSeguidas}" }
                lido.consolidarAposReprovadasSeguidas
            },
            duracaoMaximaDaExecucaoMin = noCampo("duracao_maxima_da_execucao_min") {
                require(lido.duracaoMaximaDaExecucaoMin in 1..Progressao.DURACAO_MAXIMA_QUE_O_BANCO_GARANTE_MIN) {
                    "deve estar entre 1 e ${Progressao.DURACAO_MAXIMA_QUE_O_BANCO_GARANTE_MIN} (minutos; acima disso a gravação " +
                        "pode não voltar do banco, docs/decisoes/0005-execucoes-salvas.md): ${lido.duracaoMaximaDaExecucaoMin}"
                }
                lido.duracaoMaximaDaExecucaoMin
            },
            mostrarANotaAposErradas = noCampo("mostrar_a_nota_apos_erradas") {
                require(lido.mostrarANotaAposErradas >= 1) { "deve ser pelo menos 1: ${lido.mostrarANotaAposErradas}" }
                lido.mostrarANotaAposErradas
            },
            arredondarVolumePct = noCampo("arredondar_volume_pct") {
                require(lido.arredondarVolumePct in 1..100) { "deve estar entre 1 e 100: ${lido.arredondarVolumePct}" }
                lido.arredondarVolumePct
            },
            ressincronia = RegraDeRessincronia(
                aposPassos = noCampo("ressincronizar_apos_passos") {
                    require(lido.ressincronizarAposPassos >= 1) { "deve ser pelo menos 1: ${lido.ressincronizarAposPassos}" }
                    lido.ressincronizarAposPassos
                },
                atePassosPerdidos = noCampo("ressincronizar_ate_passos_perdidos") {
                    require(lido.ressincronizarAtePassosPerdidos >= 1) { "deve ser pelo menos 1: ${lido.ressincronizarAtePassosPerdidos}" }
                    lido.ressincronizarAtePassosPerdidos
                },
            ),
            calibracao = noCampo("calibracao") {
                with(lido.calibracao) {
                    RegraDeCalibracao(
                        bpm = bpm,
                        temposPorCompasso = temposPorCompasso,
                        compassosDeContagem = compassosDeContagem,
                        cliques = cliques,
                        minimoDeCliquesCasados = minimoDeCliquesCasados,
                        dispersaoMaximaMs = dispersaoMaximaMs,
                        atrasoMinimoMs = atrasoMinimoMs,
                        atrasoMaximoMs = atrasoMaximoMs,
                        volumeMinimoPct = volumeMinimoPct,
                    )
                }
            },
        )
    }

@Serializable
private class ProgressaoJson(
    @SerialName("consolidar_apos_reprovadas_seguidas") val consolidarAposReprovadasSeguidas: Int,
    @SerialName("duracao_maxima_da_execucao_min") val duracaoMaximaDaExecucaoMin: Int,
    @SerialName("mostrar_a_nota_apos_erradas") val mostrarANotaAposErradas: Int,
    @SerialName("arredondar_volume_pct") val arredondarVolumePct: Int,
    @SerialName("ressincronizar_apos_passos") val ressincronizarAposPassos: Int,
    @SerialName("ressincronizar_ate_passos_perdidos") val ressincronizarAtePassosPerdidos: Int,
    val calibracao: CalibracaoJson,
    val fases: List<FaseJson>,
)

@Serializable
private class CalibracaoJson(
    val bpm: Int,
    @SerialName("tempos_por_compasso") val temposPorCompasso: Int,
    @SerialName("compassos_de_contagem") val compassosDeContagem: Int,
    val cliques: Int,
    @SerialName("minimo_de_cliques_casados") val minimoDeCliquesCasados: Int,
    @SerialName("dispersao_maxima_ms") val dispersaoMaximaMs: Int,
    @SerialName("atraso_minimo_ms") val atrasoMinimoMs: Int,
    @SerialName("atraso_maximo_ms") val atrasoMaximoMs: Int,
    @SerialName("volume_minimo_pct") val volumeMinimoPct: Int,
)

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
