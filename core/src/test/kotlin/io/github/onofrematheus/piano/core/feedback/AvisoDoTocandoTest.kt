package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.PosicaoNoGrupo
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.notaDoNomeCientifico
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** O aviso discreto da tela Tocando, tecla a tecla, com o alinhador de verdade. */
class AvisoDoTocandoTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))
    private val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))

    /** Uma execução em curso: o alinhador e o aviso, como na tela Tocando. */
    private inner class Cena(notas: List<NotaEsperada>, maos: Maos) {
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
        val aviso = AvisoDoTocando(textos, maos, progressao.mostrarANotaAposErradas, textos.comece(notas))
        private var instanteNs = 1_000_000_000L

        /** Toca as [teclas] ("C4 E4"), uma a uma, e devolve o aviso depois da última. */
        fun tocar(teclas: String): String? {
            for (nome in teclas.split(" ")) {
                val devidas = alinhador.devidas
                val resposta = alinhador.receber(MidiEvent.NotaLigada(notaDoNomeCientifico(nome), 64, 0, instanteNs))
                instanteNs += 300_000_000
                aviso.aoResponder(devidas, resposta)
            }
            return aviso.texto
        }
    }

    private fun fase(numero: Int): Cena {
        val fase = progressao.fase(numero)
        return Cena(gerarNotas(hanon1, fase.trecho, fase.maos), fase.maos)
    }

    @Test
    fun `antes de comecar, o aviso e o comece e as teclas antes da primeira nota certa nao mudam nada`() {
        val cena = fase(1)
        assertEquals("Comece quando quiser, pelo dó.", cena.aviso.texto)
        assertEquals("Comece quando quiser, pelo dó.", cena.tocar("D4 G4 A3"))
        assertNull(cena.tocar("C4"))
    }

    @Test
    fun `tecla errada tem aviso neutro, na segunda errada na mesma nota diz a nota e o dedo, e a nota certa apaga`() {
        val cena = fase(1)
        cena.tocar("C4")
        // Esperado: mi. O ré sustenido meio tom abaixo do mi se diz mi bemol.
        assertEquals("Não é o mi♭. Confira no livro.", cena.tocar("D#4"))
        assertEquals("É o mi, dedo 2.", cena.tocar("D4"))
        assertNull(cena.tocar("E4"))
        // A contagem é por nota: a primeira errada no fá volta a ser neutra.
        assertEquals("Não é o fá♯. Confira no livro.", cena.tocar("F#4"))
        assertNull(cena.tocar("F4"))
        // Tecla preta longe da esperada: o nome padrão.
        assertEquals("Não é o dó♯. Confira no livro.", cena.tocar("C#4"))
        assertEquals("É o sol, dedo 4.", cena.tocar("D4"))
    }

    @Test
    fun `repeticao e mudanca de oitava nao geram aviso`() {
        val cena = fase(1)
        assertNull(cena.tocar("C4 E4 E4"))
        // Errou, depois repetiu a última certa: o aviso da errada fica até a próxima nota certa.
        assertEquals("Não é o sol. Confira no livro.", cena.tocar("G3"))
        assertEquals("Não é o sol. Confira no livro.", cena.tocar("E4"))
        // A mão sobe uma oitava: não é erro.
        assertNull(cena.tocar("F5"))
        assertNull(cena.tocar("G5 A5"))
    }

    @Test
    fun `uma mao so, a proxima nota antes da hora pulou a nota`() {
        val cena = fase(1)
        assertEquals("Pulou o fá.", cena.tocar("C4 E4 G4"))
        assertNull(cena.tocar("F4"))
    }

    @Test
    fun `erra e segue - as teclas da sequencia nao mudam o aviso, e a ressincronia o apaga e pula a posicao`() {
        val cena = fase(1)
        cena.tocar("C4")
        assertEquals("Não é o ré. Confira no livro.", cena.tocar("D4"))
        // O aluno seguiu em frente: enquanto não se sabe, o aviso fica o da primeira errada, sem "É o mi, dedo 2.".
        assertEquals("Não é o ré. Confira no livro.", cena.tocar("F4"))
        assertEquals(PosicaoNoGrupo(2, 8), cena.alinhador.posicaoNoGrupo)
        assertEquals("Não é o ré. Confira no livro.", cena.tocar("G4"))
        // Três passos seguidos: o app acompanha. Conta como nota certa (o aviso some) e a posição pula.
        assertNull(cena.tocar("A4"))
        assertEquals(PosicaoNoGrupo(6, 8), cena.alinhador.posicaoNoGrupo)
        assertNull(cena.tocar("G4 F4 E4"))
    }

    @Test
    fun `erra e segue - se a sequencia quebra, as teclas dela contam como erradas`() {
        val cena = fase(1)
        cena.tocar("C4 D4 F4")
        assertEquals("Não é o ré. Confira no livro.", cena.tocar("G4"))
        // O si não é o lá: não era "seguir em frente". O fá e o sol foram erradas no mi.
        assertEquals("É o mi, dedo 2.", cena.tocar("B4"))
        assertEquals(PosicaoNoGrupo(2, 8), cena.alinhador.posicaoNoGrupo)
        assertNull(cena.tocar("E4"))
    }

    @Test
    fun `pulou a nota e seguiu - o aviso do pulo fica ate o app acompanhar`() {
        val cena = fase(1)
        assertEquals("Pulou o mi.", cena.tocar("C4 F4"))
        assertEquals("Pulou o mi.", cena.tocar("G4"))
        assertNull(cena.tocar("A4"))
        assertEquals(PosicaoNoGrupo(6, 8), cena.alinhador.posicaoNoGrupo)
    }

    @Test
    fun `maos juntas, pulou a nota, nao esperou a outra mao e a nota com a mao`() {
        val cena = fase(3)
        assertNull(cena.tocar("C4 C3"))
        // A direita tocou o mi e já foi para o fá, antes de a esquerda tocar o mi dela.
        assertEquals("A mão direita não esperou a esquerda. Toque a esquerda; depois, as duas juntas.", cena.tocar("E4 F4"))
        assertNull(cena.tocar("E3"))
        // A direita pulou o fá.
        assertEquals("Pulou o fá.", cena.tocar("G4"))
        assertNull(cena.tocar("F4 F3"))
        // A esquerda erra duas vezes o sol: a dica diz a mão, a nota e o dedo.
        assertEquals("Não é o sol♭. Confira no livro.", cena.tocar("F#3"))
        assertEquals("Mão esquerda: é o sol, dedo 2.", cena.tocar("F#3"))
        assertNull(cena.tocar("G3 G4"))
    }

    /**
     * Um passo das duas mãos com notas diferentes (o mi da direita e o dó da esquerda, sem dedo): no
     * Hanon, cada passo das mãos juntas é um par da mesma nota, e o par nunca dá mãos cruzadas.
     */
    private fun cenaCruzavel(): Cena {
        fun nota(tempo: Double, nome: String, mao: Mao, dedo: Int?) = NotaEsperada(tempo, notaDoNomeCientifico(nome), mao, dedo, 1.0, 1)
        return Cena(
            listOf(nota(0.0, "E4", Mao.DIREITA, 2), nota(0.0, "C3", Mao.ESQUERDA, null), nota(1.0, "F4", Mao.DIREITA, 3)),
            Maos.JUNTAS,
        )
    }

    @Test
    fun `a mesma nota com as maos cruzadas e a nota sem dedo`() {
        val cena = cenaCruzavel()
        assertEquals("Comece quando quiser, pelo mi.", cena.aviso.texto)
        val cruzadas = "As mãos se cruzaram. Ponha a esquerda abaixo da direita, como no livro."
        // A direita tocou o mi; o dó da esquerda acima do mi dela é a mão esquerda cruzada.
        assertEquals(cruzadas, cena.tocar("E4 C5"))
        // Cruzadas de novo: o mesmo aviso, e não a nota (as teclas cruzadas não contam para mostrá-la).
        assertEquals(cruzadas, cena.tocar("C5"))
        assertEquals(cruzadas, cena.tocar("C6"))
        // A primeira tecla errada de verdade no dó ainda é neutra; a segunda diz a nota.
        assertEquals("Não é o ré. Confira no livro.", cena.tocar("D3"))
        assertEquals("É o dó.", cena.tocar("D3"))
        assertNull(cena.tocar("C3"))
    }

    @Test
    fun `com as maos cruzadas o aviso e sempre o das maos cruzadas, mesmo depois de outras erradas`() {
        val cena = cenaCruzavel()
        val cruzadas = "As mãos se cruzaram. Ponha a esquerda abaixo da direita, como no livro."
        cena.tocar("E4")
        // Uma errada de verdade no dó da esquerda: a próxima já mostraria a nota, mas a cruzada não conta.
        assertEquals("Não é o ré. Confira no livro.", cena.tocar("D3"))
        assertEquals(cruzadas, cena.tocar("C5"))
        assertEquals(cruzadas, cena.tocar("C6"))
        assertEquals("É o dó.", cena.tocar("D3"))
        assertNull(cena.tocar("C3"))
    }
}
