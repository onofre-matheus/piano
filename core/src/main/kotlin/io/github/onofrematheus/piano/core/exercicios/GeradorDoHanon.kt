package io.github.onofrematheus.piano.core.exercicios

import io.github.onofrematheus.piano.core.dados.noCampo
import io.github.onofrematheus.piano.core.midi.nomeCientifico
import io.github.onofrematheus.piano.core.model.Exercicio
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.model.NotaFinal
import io.github.onofrematheus.piano.core.model.Segmento
import io.github.onofrematheus.piano.core.model.Trecho

/**
 * Enquanto a fase não tem figura rítmica (fases 1 a 3), cada nota do padrão vale 1 batida. A
 * figura (semínima, colcheia, semicolcheia) das fases 4 a 6 chega com o metrônomo.
 */
private const val BATIDAS_POR_NOTA_SEM_FIGURA = 1.0

/** Notas da escala de Dó maior dentro da oitava (C = 0, D = 2, ..., B = 11). */
private val ESCALA_DE_DO = listOf(0, 2, 4, 5, 7, 9, 11)

/**
 * Expande [exercicio] nas notas que o aluno deve tocar no [trecho], com [maos] (PLANO §6).
 *
 * - Cada grupo é o padrão (`graus`) contado em graus da escala de Dó maior a partir da primeira
 *   nota do grupo. O primeiro grupo começa na `nota_inicial`; cada grupo seguinte começa um grau
 *   acima, na subida, ou abaixo, na descida.
 * - A mão esquerda toca as mesmas notas `distancia_maos_semitons` abaixo, com os seus dedos.
 * - O exercício completo termina com a nota final, nas duas mãos, num grupo só dela. O arquivo
 *   não diz o dedo dela, então ele fica `null`.
 * - Sem figura rítmica, cada nota do padrão vale 1 batida e a nota final vale `duracao_tempos`.
 *   O modo espera só usa a ordem e a simultaneidade.
 *
 * A lista sai em ordem de tempo e, no mesmo tempo, a mão direita antes da esquerda.
 *
 * Lança [IllegalArgumentException], com a metade (subida, descida, final), o grupo e o campo, se:
 * a `nota_inicial` de uma metade ou a nota do `final` não for da escala de Dó maior; ou alguma nota
 * da mão direita, ou da esquerda com a `distancia_maos_semitons`, sair do MIDI (0..127).
 */
fun gerarNotas(exercicio: Exercicio, trecho: Trecho, maos: Maos): List<NotaEsperada> {
    val subida = grupos(exercicio.subida, SUBINDO, "subida")
    val blocos: List<Bloco> = when (trecho) {
        is Trecho.PrimeiroGrupo -> List(trecho.repeticoes) { subida.first() }
        Trecho.Subida -> subida
        Trecho.Completo -> subida + grupos(exercicio.descida, DESCENDO, "descida") + blocoFinal(exercicio.notaFinal)
    }

    val notas = mutableListOf<NotaEsperada>()
    var tempo = 0.0
    blocos.forEachIndexed { indice, bloco ->
        val grupo = indice + 1
        for (posicao in bloco.posicoes) {
            if (Mao.DIREITA in maos) {
                notas += NotaEsperada(tempo, posicao.alturaMd, Mao.DIREITA, posicao.dedoMd, posicao.duracaoBatidas, grupo)
            }
            if (Mao.ESQUERDA in maos) {
                val alturaMe = posicao.alturaMd - exercicio.distanciaMaosSemitons
                require(alturaMe in 0..127) {
                    "${bloco.origem}: com distancia_maos_semitons = ${exercicio.distanciaMaosSemitons}, " +
                        "a mão esquerda sai do MIDI (0..127): $alturaMe"
                }
                notas += NotaEsperada(tempo, alturaMe, Mao.ESQUERDA, posicao.dedoMe, posicao.duracaoBatidas, grupo)
            }
            tempo += posicao.duracaoBatidas
        }
    }
    return notas
}

private const val SUBINDO = 1
private const val DESCENDO = -1

/** Uma posição do trecho: a nota da mão direita, os dedos das duas mãos e a duração. */
private class Posicao(val alturaMd: Int, val dedoMd: Int?, val dedoMe: Int?, val duracaoBatidas: Double)

/** Um grupo do exercício, com a [origem] para as mensagens de erro ("subida, grupo 3", "final"). */
private class Bloco(val origem: String, val posicoes: List<Posicao>)

/** Os grupos de [segmento] ([nome]: subida ou descida), cada um começando um grau adiante no [sentido] (+1 ou -1). */
private fun grupos(segmento: Segmento, sentido: Int, nome: String): List<Bloco> {
    val primeiroGrau = noCampo(nome) { noCampo("nota_inicial") { grauNaEscalaDeDo(segmento.notaInicial) } }
    return List(segmento.grupos) { indice ->
        val origem = "$nome, grupo ${indice + 1}"
        val inicio = primeiroGrau + sentido * indice
        val posicoes = segmento.graus.indices.map { k ->
            val nota = notaDoGrau(inicio + segmento.graus[k])
            require(nota in 0..127) { "$origem: a nota ${k + 1} sai do MIDI (0..127)" }
            Posicao(nota, segmento.dedosMd[k], segmento.dedosMe[k], BATIDAS_POR_NOTA_SEM_FIGURA)
        }
        Bloco(origem, posicoes)
    }
}

/** A nota final, que também tem de ser da escala de Dó maior. */
private fun blocoFinal(final: NotaFinal): Bloco {
    noCampo("final") { noCampo("nota") { grauNaEscalaDeDo(final.nota) } }
    return Bloco("final", listOf(Posicao(final.nota, dedoMd = null, dedoMe = null, final.duracaoTempos)))
}

/** Posição de [nota] na sequência das teclas brancas: C-1 = 0, D-1 = 1, ..., C4 = 35. */
private fun grauNaEscalaDeDo(nota: Int): Int {
    val naOitava = ESCALA_DE_DO.indexOf(nota % 12)
    require(naOitava >= 0) { "${nomeCientifico(nota)} não é uma nota da escala de Dó maior" }
    return nota / 12 * 7 + naOitava
}

/** O inverso de [grauNaEscalaDeDo]; pode sair de 0..127, e quem chama confere. */
private fun notaDoGrau(grau: Int): Int = grau.floorDiv(7) * 12 + ESCALA_DE_DO[grau.mod(7)]
