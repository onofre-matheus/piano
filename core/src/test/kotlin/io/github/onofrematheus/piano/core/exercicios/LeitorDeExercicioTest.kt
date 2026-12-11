package io.github.onofrematheus.piano.core.exercicios

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LeitorDeExercicioTest {

    private val textoDoHanon1 = Recursos.lerTexto(Recursos.HANON_01)

    /** O `hanon-01.json` real com um trecho trocado, para provocar um erro de cada vez. */
    private fun hanon1Com(trocar: String, por: String): String {
        assertTrue(trocar in textoDoHanon1, "o trecho \"$trocar\" não está no hanon-01.json")
        return textoDoHanon1.replace(trocar, por)
    }

    private fun erroAoLer(json: String): String =
        assertFailsWith<DadosInvalidosException> { lerExercicio(json) }.message.orEmpty()

    @Test
    fun `le o hanon-01 json do core, ainda nao conferido`() {
        val hanon1 = lerExercicio(textoDoHanon1)

        assertEquals("hanon-01", hanon1.id)
        assertEquals("Hanon nº 1", hanon1.titulo)
        assertEquals("2/4", hanon1.compasso)
        assertEquals("C", hanon1.tonalidade)
        assertFalse(hanon1.conferido)
        assertEquals(listOf(0, 2, 3, 4, 5, 4, 3, 2), hanon1.subida.graus)
        assertEquals(listOf(1, 2, 3, 4, 5, 4, 3, 2), hanon1.subida.dedosMd)
        assertEquals(listOf(5, 4, 3, 2, 1, 2, 3, 4), hanon1.subida.dedosMe)
        assertEquals(60, hanon1.subida.notaInicial) // C4
        assertEquals(14, hanon1.subida.grupos)
        assertEquals(listOf(0, -2, -3, -4, -5, -4, -3, -2), hanon1.descida.graus)
        assertEquals(91, hanon1.descida.notaInicial) // G6
        assertEquals(14, hanon1.descida.grupos)
        assertEquals(60, hanon1.notaFinal.nota)
        assertEquals(2.0, hanon1.notaFinal.duracaoTempos)
        assertEquals(12, hanon1.distanciaMaosSemitons)
    }

    @Test
    fun `JSON malformado da erro claro`() {
        val mensagem = erroAoLer("{ \"id\": \"hanon-01\", ")

        assertTrue(mensagem.startsWith("Exercício inválido: JSON malformado"), mensagem)
    }

    @Test
    fun `campo faltando da erro com o nome do campo`() {
        val mensagem = erroAoLer(hanon1Com(",\n  \"conferido\": false", ""))

        assertTrue(mensagem.startsWith("Exercício inválido"), mensagem)
        assertTrue("conferido" in mensagem, mensagem)
    }

    @Test
    fun `campo desconhecido nao e ignorado`() {
        val mensagem = erroAoLer(hanon1Com("\"conferido\": false", "\"conferido\": false, \"conferid\": true"))

        assertTrue("conferid" in mensagem, mensagem)
    }

    @Test
    fun `tipo errado da erro`() {
        val mensagem = erroAoLer(hanon1Com("\"grupos\": 14 },\n  \"descida\"", "\"grupos\": \"catorze\" },\n  \"descida\""))

        assertTrue(mensagem.startsWith("Exercício inválido"), mensagem)
    }

    @Test
    fun `dedos e graus com tamanhos diferentes`() {
        val mensagem = erroAoLer(hanon1Com("\"dedos_md\": [1,2,3,4,5,4,3,2]", "\"dedos_md\": [1,2,3,4,5,4,3]"))

        assertEquals("Exercício inválido: subida: dedos_md tem 7 dedos, mas graus tem 8 notas", mensagem)
    }

    @Test
    fun `dedo fora de 1 a 5`() {
        val mensagem = erroAoLer(hanon1Com("\"dedos_me\": [1,2,3,4,5,4,3,2]", "\"dedos_me\": [1,2,3,4,6,4,3,2]"))

        assertTrue(mensagem.startsWith("Exercício inválido: descida: dedos devem ir de 1 a 5"), mensagem)
    }

    @Test
    fun `nome de nota invalido`() {
        val mensagem = erroAoLer(hanon1Com("\"nota_inicial\": \"G6\"", "\"nota_inicial\": \"sol6\""))

        assertEquals(
            "Exercício inválido: descida: nota_inicial: Nome de nota inválido: \"sol6\" (use o formato C4, F#3)",
            mensagem,
        )
    }

    @Test
    fun `nota inicial fora da escala de Do maior`() {
        val mensagem = erroAoLer(hanon1Com("\"nota_inicial\": \"C4\"", "\"nota_inicial\": \"F#4\""))

        assertEquals("Exercício inválido: subida: nota_inicial: F#4 não é uma nota da escala de Dó maior", mensagem)
    }

    @Test
    fun `notas que saem do MIDI sao recusadas ja na leitura`() {
        // C9 E9 F9 G9 e o quinto grau, A9, já passa do 127.
        val mensagem = erroAoLer(hanon1Com("\"nota_inicial\": \"C4\"", "\"nota_inicial\": \"C9\""))

        assertEquals("Exercício inválido: subida, grupo 1: a nota 5 sai do MIDI (0..127)", mensagem)
    }

    @Test
    fun `mao esquerda abaixo do MIDI, com o campo e a metade na mensagem`() {
        val mensagem = erroAoLer(hanon1Com("\"distancia_maos_semitons\": 12", "\"distancia_maos_semitons\": 72"))

        // C4 - 72 = -12: já no primeiro grupo da subida.
        assertEquals(
            "Exercício inválido: subida, grupo 1: com distancia_maos_semitons = 72, a mão esquerda sai do MIDI (0..127): -12",
            mensagem,
        )
    }

    @Test
    fun `nota que sai do MIDI na descida diz que e na descida`() {
        // Descida a partir do A1: a MD desce até D-1 (2) e cabe no MIDI; no 9º grupo, o B-1 (11) leva a ME a -1.
        val mensagem = erroAoLer(hanon1Com("\"nota_inicial\": \"G6\"", "\"nota_inicial\": \"A1\""))

        assertEquals(
            "Exercício inválido: descida, grupo 9: com distancia_maos_semitons = 12, a mão esquerda sai do MIDI (0..127): -1",
            mensagem,
        )
    }

    @Test
    fun `nota final fora da escala de Do maior`() {
        val mensagem = erroAoLer(hanon1Com("\"nota\": \"C4\"", "\"nota\": \"C#4\""))

        assertEquals("Exercício inválido: final: nota: C#4 não é uma nota da escala de Dó maior", mensagem)
    }

    @Test
    fun `tonalidade diferente de Do maior ainda nao e suportada`() {
        val mensagem = erroAoLer(hanon1Com("\"tonalidade\": \"C\"", "\"tonalidade\": \"G\""))

        assertTrue("tonalidade \"G\" ainda não é suportada" in mensagem, mensagem)
    }

    @Test
    fun `valores que nao fazem sentido`() {
        assertTrue("grupos" in erroAoLer(hanon1Com("\"grupos\": 14 },\n  \"descida\"", "\"grupos\": 0 },\n  \"descida\"")))
        assertTrue("distancia_maos_semitons" in erroAoLer(hanon1Com("\"distancia_maos_semitons\": 12", "\"distancia_maos_semitons\": 0")))
        assertTrue("duracao_tempos" in erroAoLer(hanon1Com("\"duracao_tempos\": 2", "\"duracao_tempos\": 0")))
        assertTrue("graus vazio" in erroAoLer(hanon1Com("\"graus\": [0,2,3,4,5,4,3,2]", "\"graus\": []")))
    }
}
