package io.github.onofrematheus.piano.core.exercicios

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.midi.nomeCientifico
import io.github.onofrematheus.piano.core.midi.notaDoNomeCientifico
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.model.Trecho
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GeradorDoHanonTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))

    private fun gerar(trecho: Trecho, maos: Maos) = gerarNotas(hanon1, trecho, maos)

    private fun List<NotaEsperada>.nomes() = map { nomeCientifico(it.alturaMidi) }
    private fun List<NotaEsperada>.dedos() = map { it.dedo }
    private fun List<NotaEsperada>.daMao(mao: Mao) = filter { it.mao == mao }
    private fun List<NotaEsperada>.doGrupo(grupo: Int) = filter { it.grupo == grupo }

    private fun nomes(texto: String) = texto.split(" ")

    @Test
    fun `primeiro grupo da mao direita`() {
        val notas = gerar(Trecho.PrimeiroGrupo(repeticoes = 1), Maos.DIREITA)

        assertEquals(nomes("C4 E4 F4 G4 A4 G4 F4 E4"), notas.nomes())
        assertEquals(listOf(1, 2, 3, 4, 5, 4, 3, 2), notas.dedos())
        assertTrue(notas.all { it.mao == Mao.DIREITA })
    }

    @Test
    fun `primeiro grupo da mao esquerda, uma oitava abaixo e com os dedos espelhados`() {
        val notas = gerar(Trecho.PrimeiroGrupo(repeticoes = 1), Maos.ESQUERDA)

        assertEquals(nomes("C3 E3 F3 G3 A3 G3 F3 E3"), notas.nomes())
        assertEquals(listOf(5, 4, 3, 2, 1, 2, 3, 4), notas.dedos())
        assertTrue(notas.all { it.mao == Mao.ESQUERDA })
    }

    @Test
    fun `primeiro grupo repetido, cada repeticao no seu grupo`() {
        val notas = gerar(Trecho.PrimeiroGrupo(repeticoes = 4), Maos.DIREITA)

        assertEquals(32, notas.size)
        for (repeticao in 1..4) {
            assertEquals(nomes("C4 E4 F4 G4 A4 G4 F4 E4"), notas.doGrupo(repeticao).nomes())
        }
        assertEquals((0 until 32).map { it.toDouble() }, notas.map { it.tempoEmBatidas })
        assertTrue(notas.all { it.duracaoBatidas == 1.0 })
    }

    @Test
    fun `maos juntas, as duas no mesmo tempo, a direita primeiro`() {
        val notas = gerar(Trecho.PrimeiroGrupo(repeticoes = 4), Maos.JUNTAS)

        assertEquals(64, notas.size)
        val direita = notas.daMao(Mao.DIREITA)
        val esquerda = notas.daMao(Mao.ESQUERDA)
        assertEquals(direita.map { it.tempoEmBatidas }, esquerda.map { it.tempoEmBatidas })
        assertEquals(direita.map { it.alturaMidi - 12 }, esquerda.map { it.alturaMidi })
        assertEquals(direita.map { it.grupo }, esquerda.map { it.grupo })
        assertEquals(notas.sortedBy { it.tempoEmBatidas }, notas)
        assertEquals(listOf(Mao.DIREITA, Mao.ESQUERDA), notas.take(2).map { it.mao })
    }

    @Test
    fun `subida transposta grau a grau pela escala de Do maior`() {
        val subida = gerar(Trecho.Subida, Maos.DIREITA)

        assertEquals(nomes("D4 F4 G4 A4 B4 A4 G4 F4"), subida.doGrupo(2).nomes())
        assertEquals(nomes("E4 G4 A4 B4 C5 B4 A4 G4"), subida.doGrupo(3).nomes()) // passa por si/dó
        assertEquals(nomes("A4 C5 D5 E5 F5 E5 D5 C5"), subida.doGrupo(6).nomes())
        assertEquals(nomes("B4 D5 E5 F5 G5 F5 E5 D5"), subida.doGrupo(7).nomes()) // começa no si
        assertEquals(nomes("C5 E5 F5 G5 A5 G5 F5 E5"), subida.doGrupo(8).nomes()) // uma oitava acima do 1º
        assertEquals(nomes("B5 D6 E6 F6 G6 F6 E6 D6"), subida.doGrupo(14).nomes())
        // Os dedos não mudam com a transposição.
        assertTrue((1..14).all { subida.doGrupo(it).dedos() == listOf(1, 2, 3, 4, 5, 4, 3, 2) })
    }

    @Test
    fun `cada grupo da subida comeca um grau acima, so em teclas brancas`() {
        val subida = gerar(Trecho.Subida, Maos.DIREITA)

        val inicios = (1..14).map { nomeCientifico(subida.doGrupo(it).first().alturaMidi) }
        assertEquals(nomes("C4 D4 E4 F4 G4 A4 B4 C5 D5 E5 F5 G5 A5 B5"), inicios)
        assertTrue(subida.none { '#' in nomeCientifico(it.alturaMidi) })
    }

    @Test
    fun `descida espelhada, comecando no G6, com os dedos da descida`() {
        val completo = gerar(Trecho.Completo, Maos.JUNTAS)
        val direita = completo.daMao(Mao.DIREITA)
        val esquerda = completo.daMao(Mao.ESQUERDA)

        assertEquals(nomes("G6 E6 D6 C6 B5 C6 D6 E6"), direita.doGrupo(15).nomes())
        assertEquals(listOf(5, 4, 3, 2, 1, 2, 3, 4), direita.doGrupo(15).dedos())
        assertEquals(nomes("G5 E5 D5 C5 B4 C5 D5 E5"), esquerda.doGrupo(15).nomes())
        assertEquals(listOf(1, 2, 3, 4, 5, 4, 3, 2), esquerda.doGrupo(15).dedos())
        assertEquals(nomes("F6 D6 C6 B5 A5 B5 C6 D6"), direita.doGrupo(16).nomes()) // um grau abaixo, passa por si/dó
        assertEquals(nomes("A4 F4 E4 D4 C4 D4 E4 F4"), direita.doGrupo(28).nomes())
    }

    @Test
    fun `quantidade de notas de cada trecho`() {
        assertEquals(8 * 4, gerar(Trecho.PrimeiroGrupo(4), Maos.DIREITA).size)
        assertEquals(8 * 4, gerar(Trecho.PrimeiroGrupo(4), Maos.ESQUERDA).size)
        assertEquals(8 * 4 * 2, gerar(Trecho.PrimeiroGrupo(4), Maos.JUNTAS).size)
        assertEquals(8 * 14, gerar(Trecho.Subida, Maos.DIREITA).size)
        assertEquals(8 * 14 * 2, gerar(Trecho.Subida, Maos.JUNTAS).size)
        assertEquals(8 * 28 + 1, gerar(Trecho.Completo, Maos.DIREITA).size)
        assertEquals((8 * 28 + 1) * 2, gerar(Trecho.Completo, Maos.JUNTAS).size)
    }

    @Test
    fun `nota final do exercicio completo, nas duas maos, sem dedo`() {
        val completo = gerar(Trecho.Completo, Maos.JUNTAS)
        val (direita, esquerda) = completo.takeLast(2)

        assertEquals(NotaEsperada(224.0, notaDoNomeCientifico("C4"), Mao.DIREITA, null, 2.0, 29), direita)
        assertEquals(NotaEsperada(224.0, notaDoNomeCientifico("C3"), Mao.ESQUERDA, null, 2.0, 29), esquerda)
        assertNull(completo.dropLast(2).firstOrNull { it.dedo == null })
    }

    @Test
    fun `so a subida nao tem a nota final`() {
        val subida = gerar(Trecho.Subida, Maos.DIREITA)

        assertEquals(14, subida.last().grupo)
        assertEquals("D6", nomeCientifico(subida.last().alturaMidi))
    }

    /**
     * Confere que os dados provisórios do `hanon-01.json` fecham entre si: a descida começa na nota
     * mais alta da subida, e o último grupo da descida desce até a nota final. Se a partitura
     * mostrar outra coisa, mude este teste junto com os dados.
     */
    @Test
    fun `dados provisorios do hanon-01 fecham nas costuras`() {
        val direita = gerar(Trecho.Completo, Maos.DIREITA)

        val maisAltaDaSubida = direita.filter { it.grupo <= 14 }.maxOf { it.alturaMidi }
        assertEquals(maisAltaDaSubida, direita.doGrupo(15).first().alturaMidi)
        assertEquals(direita.last().alturaMidi, direita.doGrupo(28).minOf { it.alturaMidi })
    }
}
