package io.github.onofrematheus.piano.core.midi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AparelhoMidiTest {

    private fun aparelho(
        id: Int,
        portasDeSaida: Int = 1,
        usb: Boolean = true,
        nome: String? = "Aparelho $id",
        fabricante: String? = null,
        produto: String? = null,
    ) = AparelhoMidi(id, nome, fabricante, produto, portasDeSaida, usb)

    @Test
    fun `sem aparelhos, nao escolhe nenhum`() {
        assertNull(escolherDispositivo(emptyList()))
    }

    @Test
    fun `ignora aparelhos sem porta de saida, como um sintetizador que so recebe`() {
        val sintetizador = aparelho(1, portasDeSaida = 0, usb = false)
        val interfaceSoDeEntrada = aparelho(2, portasDeSaida = 0)

        assertNull(escolherDispositivo(listOf(sintetizador, interfaceSoDeEntrada)))
    }

    @Test
    fun `escolhe o unico aparelho com porta de saida`() {
        val piano = aparelho(7)

        assertEquals(piano, escolherDispositivo(listOf(aparelho(3, portasDeSaida = 0), piano)))
    }

    @Test
    fun `escolhe USB mesmo com outro tipo conectado antes`() {
        val virtual = aparelho(1, usb = false)
        val piano = aparelho(9, usb = true)

        assertEquals(piano, escolherDispositivo(listOf(virtual, piano)))
    }

    @Test
    fun `nunca escolhe aparelho que nao e USB, como o de outro app ou Bluetooth`() {
        val virtual = aparelho(4, usb = false)
        val bluetooth = aparelho(5, usb = false)

        assertNull(escolherDispositivo(listOf(virtual, bluetooth)))
    }

    @Test
    fun `entre dois USB, fica com o de menor id, o conectado ha mais tempo`() {
        val piano = aparelho(3)
        val controlador = aparelho(8)

        assertEquals(piano, escolherDispositivo(listOf(controlador, piano)))
    }

    @Test
    fun `a escolha nao depende da ordem da lista`() {
        val aparelhos = listOf(
            aparelho(5, usb = false),
            aparelho(2, portasDeSaida = 0),
            aparelho(12),
            aparelho(6),
            aparelho(1, usb = false),
        )
        val esperado = aparelho(6) // o USB de menor id com porta de saída

        // Todas as rotações e a lista invertida.
        val ordens = aparelhos.indices.map { aparelhos.drop(it) + aparelhos.take(it) } + listOf(aparelhos.reversed())
        for (ordem in ordens) {
            assertEquals(esperado, escolherDispositivo(ordem), "ordem: ${ordem.map { it.id }}")
        }
    }

    @Test
    fun `nome exibido e o nome do aparelho`() {
        val piano = aparelho(1, nome = "Roland Digital Piano", fabricante = "Roland", produto = "Digital Piano")

        assertEquals("Roland Digital Piano", piano.nomeExibido())
    }

    @Test
    fun `sem nome, usa fabricante e produto`() {
        assertEquals("Yamaha P-125", aparelho(1, nome = null, fabricante = "Yamaha", produto = "P-125").nomeExibido())
        assertEquals("Yamaha P-125", aparelho(1, nome = "  ", fabricante = " Yamaha ", produto = "P-125").nomeExibido())
        assertEquals("Casio", aparelho(1, nome = null, fabricante = "Casio", produto = null).nomeExibido())
        assertEquals("CDP-S110", aparelho(1, nome = "", fabricante = "", produto = "CDP-S110").nomeExibido())
    }

    @Test
    fun `sem nome, fabricante nem produto, nao ha nome (a interface usa um texto generico)`() {
        assertNull(aparelho(1, nome = null).nomeExibido())
        assertNull(aparelho(1, nome = " ", fabricante = "", produto = " ").nomeExibido())
    }

    @Test
    fun `tira espacos das pontas do nome`() {
        assertEquals("Kawai ES120", aparelho(1, nome = " Kawai ES120 ").nomeExibido())
    }
}
