package io.github.onofrematheus.piano.core.exercicios

import io.github.onofrematheus.piano.core.dados.lerDados
import io.github.onofrematheus.piano.core.dados.noCampo
import io.github.onofrematheus.piano.core.midi.notaDoNomeCientifico
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.model.Exercicio
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaFinal
import io.github.onofrematheus.piano.core.model.Segmento
import io.github.onofrematheus.piano.core.model.Trecho
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Lê um exercício no formato do PLANO §6 (como `hanon-01.json`) a partir do texto [json].
 *
 * Além do formato, confere: o mesmo número de graus e de dedos, dedos de 1 a 5, nomes de nota como
 * `C4`, a tonalidade, que as notas iniciais da subida e da descida e a nota do `final` são da
 * escala de Dó maior, e que todas as notas do exercício completo, nas duas mãos, cabem no MIDI.
 * Qualquer problema lança [DadosInvalidosException], com a metade, o campo e o motivo.
 */
fun lerExercicio(json: String): Exercicio =
    lerDados(json, ExercicioJson.serializer(), "Exercício") { lido ->
        lido.paraExercicio().also { exercicio ->
            // Gera tudo uma vez para recusar já na leitura uma nota fora do MIDI ou da escala
            // (inclusive a nota final).
            gerarNotas(exercicio, Trecho.Completo, Maos.JUNTAS)
        }
    }

@Serializable
private class ExercicioJson(
    val id: String,
    val titulo: String,
    val fonte: String,
    val compasso: String,
    val tonalidade: String,
    val subida: SegmentoJson,
    val descida: SegmentoJson,
    @SerialName("final") val notaFinal: NotaFinalJson,
    @SerialName("distancia_maos_semitons") val distanciaMaosSemitons: Int,
    val conferido: Boolean,
)

@Serializable
private class SegmentoJson(
    val graus: List<Int>,
    @SerialName("dedos_md") val dedosMd: List<Int>,
    @SerialName("dedos_me") val dedosMe: List<Int>,
    @SerialName("nota_inicial") val notaInicial: String,
    val grupos: Int,
)

@Serializable
private class NotaFinalJson(
    val nota: String,
    @SerialName("duracao_tempos") val duracaoTempos: Double,
)

private fun ExercicioJson.paraExercicio() = Exercicio(
    id = id,
    titulo = titulo,
    fonte = fonte,
    compasso = compasso,
    tonalidade = tonalidade,
    subida = noCampo("subida") { subida.paraSegmento() },
    descida = noCampo("descida") { descida.paraSegmento() },
    notaFinal = noCampo("final") {
        NotaFinal(noCampo("nota") { notaDoNomeCientifico(notaFinal.nota) }, notaFinal.duracaoTempos)
    },
    distanciaMaosSemitons = distanciaMaosSemitons,
    conferido = conferido,
)

private fun SegmentoJson.paraSegmento() = Segmento(
    graus = graus,
    dedosMd = dedosMd,
    dedosMe = dedosMe,
    notaInicial = noCampo("nota_inicial") { notaDoNomeCientifico(notaInicial) },
    grupos = grupos,
)
