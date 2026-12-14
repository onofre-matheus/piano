package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.model.Trecho
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Invariante do modo espera (docs/decisoes/0004-alinhamento-modo-espera.md): depois de um começo
 * torto (dó de teste, esbarrão numa oitava errada, mãos deslocadas), tocar o resto do exercício
 * escrito termina a execução, sem nota errada, com a MD ou a ME primeiro em cada passo. As fases 1
 * a 3 do Hanon nº 1 (primeiro grupo × 4).
 */
class AlinhadorNaoTravaTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))

    private class Caso(val nome: String, val notas: List<NotaEsperada>, val teclas: List<Int>)

    private fun notas(maos: Maos) = gerarNotas(hanon1, Trecho.PrimeiroGrupo(4), maos)

    private fun passos(notas: List<NotaEsperada>) = notas.groupBy { it.tempoEmBatidas }.toSortedMap().values.toList()

    /** As teclas do exercício escrito a partir do passo [dePasso], [oitavas] acima, com a MD ou a ME primeiro em cada passo. */
    private fun escrito(notas: List<NotaEsperada>, dePasso: Int, mdPrimeiro: Boolean, oitavas: Int = 0): List<Int> =
        passos(notas).drop(dePasso).flatMap { passo ->
            passo.sortedBy { (it.mao == Mao.DIREITA) != mdPrimeiro }.map { it.alturaMidi + 12 * oitavas }
        }

    private fun casos(): List<Caso> = buildList {
        for (maos in Maos.entries) {
            val notas = notas(maos)
            val ordens = if (maos == Maos.JUNTAS) listOf(true, false) else listOf(true)
            fun ordem(mdPrimeiro: Boolean) = if (mdPrimeiro) "MD primeiro" else "ME primeiro"

            // Dó de teste em todas as oitavas antes de começar.
            for (oitava in 0..8) for (mdPrimeiro in ordens) {
                val teste = 12 * (oitava + 1) // C0 = 12
                add(Caso("$maos, dó de teste C$oitava, ${ordem(mdPrimeiro)}", notas, listOf(teste) + escrito(notas, 0, mdPrimeiro)))
            }

            // Esbarrão em outra oitava, numa mão, num passo do meio; depois, o escrito desse passo em diante.
            for (passo in listOf(1, 3, 6, 13, 30)) for (mao in Mao.entries.filter { it in maos }) for (oitavas in listOf(-2, -1, 1, 2)) {
                for (mdPrimeiro in ordens) {
                    val antes = escrito(notas, 0, mdPrimeiro = true).take(passos(notas).take(passo).sumOf { it.size })
                    val esbarrao = passos(notas)[passo].first { it.mao == mao }.alturaMidi + 12 * oitavas
                    add(
                        Caso(
                            "$maos, passo $passo, $mao esbarra $oitavas oitava(s), ${ordem(mdPrimeiro)}",
                            notas,
                            antes + esbarrao + escrito(notas, passo, mdPrimeiro),
                        ),
                    )
                }
            }

            // As duas mãos deslocadas: só no primeiro passo, ou no exercício todo.
            if (maos == Maos.JUNTAS) {
                for (oitavas in listOf(-2, -1, 1, 2)) for (mdPrimeiro in ordens) {
                    val primeiroDeslocado = escrito(notas, 0, mdPrimeiro, oitavas).take(2) + escrito(notas, 1, mdPrimeiro)
                    add(Caso("$maos, as duas mãos $oitavas oitava(s) no 1º passo, ${ordem(mdPrimeiro)}", notas, primeiroDeslocado))
                    add(Caso("$maos, as duas mãos $oitavas oitava(s) no exercício todo, ${ordem(mdPrimeiro)}", notas, escrito(notas, 0, mdPrimeiro, oitavas)))
                }
            }
        }
    }

    @Test
    fun `depois de um comeco torto, o exercicio escrito sempre termina, sem erro`() {
        val casos = casos()
        val problemas = casos.mapNotNull { caso ->
            val alinhador = AlinhadorModoEspera(caso.notas, RESSINCRONIA)
            caso.teclas.forEachIndexed { i, tecla -> alinhador.receber(MidiEvent.NotaLigada(tecla, 64, 0, (i + 1) * 1_000_000L)) }
            if (!alinhador.terminou) return@mapNotNull "${caso.nome}: não terminou (grupo ${alinhador.grupoAtual})"
            val resultado = alinhador.resultado()
            val ultimoPasso = passos(caso.notas).last().size
            when {
                resultado.notasErradas != 0 -> "${caso.nome}: ${resultado.notasErradas} notas erradas"
                resultado.acertoPrimeira != 1.0 -> "${caso.nome}: acerto ${resultado.acertoPrimeira}"
                // As mãos terminam nas teclas em que o aluno terminou.
                resultado.notas.takeLast(ultimoPasso).map { it.teclaTocada }.toSet() != caso.teclas.takeLast(ultimoPasso).toSet() ->
                    "${caso.nome}: terminou fora das teclas tocadas"
                else -> null
            }
        }

        assertEquals(172, casos.size) // 36 dós de teste, 120 esbarrões, 16 com as duas mãos deslocadas
        assertTrue(problemas.isEmpty(), problemas.joinToString("\n"))
    }
}
