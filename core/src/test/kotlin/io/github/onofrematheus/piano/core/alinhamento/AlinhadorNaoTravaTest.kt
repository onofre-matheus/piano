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

    /** Um caso de "erra e segue": as [teclas] e o que se espera do resultado. */
    private class ErraESegue(
        val nome: String,
        val notas: List<NotaEsperada>,
        val teclas: List<Int>,
        /** As teclas certas do último passo: a execução termina nelas. */
        val ultimas: Set<Int>,
        val teclasErradas: Int,
        /** As notas que não acertaram na primeira: as devidas no passo do erro e nos pulados, ou a errada no último passo. */
        val semAcerto: Int,
        val passosPerdidos: Int?,
        /**
         * Nenhuma coincidência com o Hanon: a tecla errada não tem a classe de nenhuma nota da mão do
         * passo anterior ao terceiro seguinte, e o passo em que o aluno retoma não tem a classe do
         * passo errado nem do anterior. Só nesses casos o resultado é o exato.
         */
        val semCoincidencia: Boolean,
    )

    private fun casosDeErraESegue(): List<ErraESegue> = buildList {
        for (maos in Maos.entries) {
            val notas = notas(maos)
            val passos = passos(notas)
            val ordens = if (maos == Maos.JUNTAS) listOf(true, false) else listOf(true)
            val quemErra = if (maos == Maos.JUNTAS) listOf(setOf(Mao.DIREITA), setOf(Mao.ESQUERDA), Mao.entries.toSet()) else listOf(setOf(maos.mao()))
            fun classe(passo: Int): Int? = passos.getOrNull(passo)?.first()?.alturaMidi?.mod(12)
            for (passo in passos.indices) for (erram in quemErra) for (desvio in listOf(-2, -1, 1, 2)) for (pula in 0..1) for (mdPrimeiro in ordens) {
                // Antes da primeira nota certa, as teclas não contam (a execução nem começou).
                if (passo == 0 && erram.size == passos[0].size) continue
                val ultimo = passo == passos.lastIndex
                // Quem pula precisa de um passo depois do pulado.
                if (pula > 0 && passo + pula >= passos.lastIndex) continue
                val doPasso = passos[passo].sortedBy { (it.mao == Mao.DIREITA) != mdPrimeiro }
                val errado = doPasso.map { if (it.mao in erram) it.alturaMidi + desvio else it.alturaMidi }
                // No último passo, a espera é estrita: o aluno erra e toca a certa.
                val depois = if (ultimo) doPasso.filter { it.mao in erram }.map { it.alturaMidi } else escrito(notas, passo + 1 + pula, mdPrimeiro)
                val classeErrada = (passos[passo].first().alturaMidi + desvio).mod(12)
                val retoma = passo + 1 + pula
                val semCoincidencia = (passo - 1..passo + 3).none { classe(it) == classeErrada } &&
                    (ultimo || (classe(retoma) != classe(passo) && classe(retoma) != classe(passo - 1)))
                add(
                    ErraESegue(
                        nome = "$maos, passo $passo, erram $erram com $desvio semitom(ns), pulando $pula, ${if (mdPrimeiro) "MD" else "ME"} primeiro",
                        notas = notas,
                        teclas = escrito(notas, 0, mdPrimeiro).take(passos.take(passo).sumOf { it.size }) + errado + depois,
                        ultimas = passos.last().map { it.alturaMidi }.toSet(),
                        teclasErradas = erram.size,
                        semAcerto = if (ultimo) erram.size else erram.size + passos.drop(passo + 1).take(pula).sumOf { it.size },
                        passosPerdidos = if (ultimo) null else 1 + pula,
                        semCoincidencia = semCoincidencia,
                    ),
                )
            }
        }
    }

    private fun Maos.mao(): Mao = if (this == Maos.ESQUERDA) Mao.ESQUERDA else Mao.DIREITA

    /**
     * O aluno erra um passo (uma mão ou as duas, de 1 ou 2 semitons, em qualquer passo), às vezes pula
     * também o seguinte, e segue lendo o livro até o fim, sem voltar (PR #6, decisão do professor). A
     * execução sempre termina, nas teclas em que o aluno terminou, com no máximo uma ressincronia.
     * Sem coincidência com as notas vizinhas, o resultado é o exato: as teclas erradas contam, só as
     * notas do passo errado e do pulado perdem o acerto, e a ressincronia perde esses passos. Com
     * coincidência (a tecla errada é a repetição da anterior, ou a nota seguinte, ou o aluno retoma
     * numa nota igual à devida), a conta pode sair diferente, dentro de um passo a mais ou a menos.
     */
    @Test
    fun `erra e segue - o exercicio sempre termina`() {
        val casos = casosDeErraESegue()
        val problemas = casos.mapNotNull { caso ->
            val alinhador = AlinhadorModoEspera(caso.notas, RESSINCRONIA)
            caso.teclas.forEachIndexed { i, tecla -> alinhador.receber(MidiEvent.NotaLigada(tecla, 64, 0, (i + 1) * 1_000_000L)) }
            if (!alinhador.terminou) return@mapNotNull "${caso.nome}: não terminou (grupo ${alinhador.grupoAtual}, ${alinhador.posicaoNoGrupo})"
            val resultado = alinhador.resultado()
            val porPasso = passos(caso.notas).first().size
            val ultimoPasso = passos(caso.notas).last().size
            val semAcerto = resultado.notas.count { !it.acertouNaPrimeira }
            val exato = caso.semCoincidencia
            when {
                resultado.notas.size != caso.notas.size -> "${caso.nome}: ${resultado.notas.size} notas avaliadas"
                resultado.notas.takeLast(ultimoPasso).map { it.teclaTocada }.toSet() != caso.ultimas -> "${caso.nome}: terminou fora das teclas tocadas"
                resultado.ressincronias.size > 1 -> "${caso.nome}: ${resultado.ressincronias.size} ressincronias"
                semAcerto > caso.semAcerto + 2 * porPasso || resultado.notasErradas > caso.teclasErradas + porPasso ->
                    "${caso.nome}: $semAcerto notas sem acerto e ${resultado.notasErradas} erradas, longe do esperado"
                exato && resultado.notasErradas != caso.teclasErradas -> "${caso.nome}: ${resultado.notasErradas} notas erradas"
                exato && semAcerto != caso.semAcerto -> "${caso.nome}: $semAcerto notas sem acerto, e não ${caso.semAcerto}"
                exato && resultado.ressincronias.map { it.passosPerdidos } != listOfNotNull(caso.passosPerdidos) ->
                    "${caso.nome}: ressincronias ${resultado.ressincronias}"
                else -> null
            }
        }

        assertEquals(1952, casos.size)
        assertEquals(EXATOS, casos.count { it.semCoincidencia })
        assertTrue(problemas.isEmpty(), "${problemas.size} de ${casos.size}:\n" + problemas.joinToString("\n"))
    }

    private companion object {
        /** Os casos de "erra e segue" sem coincidência com as notas vizinhas, conferidos no exato. */
        const val EXATOS = 944
    }
}
