package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.Ignorado
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.NotaCerta
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.NotaErrada
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.notaDoNomeCientifico
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.model.Trecho
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Regras do modo espera com eventos escritos à mão. O primeiro grupo do Hanon nº 1:
 * MD C4 E4 F4 G4 A4 G4 F4 E4; ME uma oitava abaixo, C3 E3 F3 G3 A3 G3 F3 E3.
 */
class AlinhadorModoEsperaTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))

    private fun alinhador(maos: Maos, repeticoes: Int = 1) =
        AlinhadorModoEspera(gerarNotas(hanon1, Trecho.PrimeiroGrupo(repeticoes), maos))

    private var instante = 0L

    private fun ligada(nome: String, forca: Int = 64) =
        MidiEvent.NotaLigada(notaDoNomeCientifico(nome), forca, 0, (++instante) * 1_000_000L)

    /** Toca as teclas pelo nome ("C4 E3"), na ordem, e devolve as respostas. */
    private fun AlinhadorModoEspera.tocar(teclas: String): List<RespostaDoAlinhador> =
        teclas.split(" ").map { receber(ligada(it)) }

    private val certa = NotaCerta(passoConcluido = false, terminou = false)
    private val passou = NotaCerta(passoConcluido = true, terminou = false)
    private fun errada(nome: String) = NotaErrada(notaDoNomeCientifico(nome))

    /** As notas avaliadas da [mao], na ordem. */
    private fun ResultadoModoEspera.daMao(mao: Mao) = notas.filter { it.esperada.mao == mao }

    private fun ResultadoModoEspera.primeiraTentativa(mao: Mao) = daMao(mao).map { it.acertouNaPrimeira }

    private val todasNaPrimeira = List(8) { true }

    @Test
    fun `so a nota ligada conta`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(Ignorado, alinhador.receber(MidiEvent.NotaDesligada(60, 0, 0, 1L)))
        assertEquals(Ignorado, alinhador.receber(MidiEvent.Controle(64, 127, 0, 2L)))
        assertEquals(Ignorado, alinhador.receber(MidiEvent.NotaDesligada(72, 0, 0, 3L))) // sem par
        assertEquals(Ignorado, alinhador.receber(MidiEvent.Controle(64, 0, 0, 4L))) // pedal solto sem par
        assertEquals(passou, alinhador.receber(ligada("C4")))
    }

    @Test
    fun `uma mao, nota a nota, ate terminar`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(List(7) { passou }, alinhador.tocar("C4 E4 F4 G4 A4 G4 F4"))
        assertFalse(alinhador.terminou)
        assertEquals(NotaCerta(passoConcluido = true, terminou = true), alinhador.receber(ligada("E4")))
        assertTrue(alinhador.terminou)
        assertEquals(Ignorado, alinhador.receber(ligada("C4")))

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(0, resultado.notasErradas)
    }

    @Test
    fun `com as maos juntas, o passo espera as duas notas`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(listOf(certa, passou, certa, passou), alinhador.tocar("C4 C3 E4 E3"))
        // Dentro do passo, a ordem das mãos não importa.
        assertEquals(listOf(certa, passou), alinhador.tocar("F3 F4"))
    }

    @Test
    fun `tocar de novo uma tecla ja aceita no passo nao e erro`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        assertEquals(listOf(certa, Ignorado, Ignorado, passou), alinhador.tocar("E4 E4 E4 E3"))
        alinhador.tocar("F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")
        assertEquals(0, alinhador.resultado().notasErradas)
        assertEquals(1.0, alinhador.resultado().acertoPrimeira)
    }

    @Test
    fun `nota do passo seguinte antes de terminar o atual e errada`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // A MD já tocou E4 e adiantou o F4 antes de a ME tocar o E3.
        assertEquals(listOf(certa, errada("F4"), passou), alinhador.tocar("E4 F4 E3"))
        alinhador.tocar("F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(1, resultado.notasErradas)
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(listOf(true, false) + List(6) { true }, resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    @Test
    fun `a nota errada conta para a pendente mais proxima em altura`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // Esperadas no 2º passo: E4 (MD) e E3 (ME). D4 está a 2 semitons do E4 e a 10 do E3.
        assertEquals(listOf(errada("D4"), certa, errada("F#3"), passou), alinhador.tocar("D4 E4 F#3 E3"))
        alinhador.tocar("F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(2, resultado.notasErradas)
        assertEquals(listOf(true, false) + List(6) { true }, resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(listOf(true, false) + List(6) { true }, resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    @Test
    fun `empate na distancia, as duas perdem`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // A#3 está a 6 semitons do E4 e a 6 do E3.
        assertEquals(listOf(errada("A#3"), certa, passou), alinhador.tocar("A#3 E3 E4"))
        alinhador.tocar("F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(1, resultado.notasErradas)
        assertFalse(resultado.daMao(Mao.DIREITA)[1].acertouNaPrimeira)
        assertFalse(resultado.daMao(Mao.ESQUERDA)[1].acertouNaPrimeira)
    }

    @Test
    fun `o erro so tira o acerto da nota ainda pendente`() {
        val alinhador = alinhador(Maos.DIREITA)

        // Depois do C4, o erro vai para o E4 pendente, não para o C4 já tocado.
        assertEquals(listOf(passou, errada("C#4"), passou), alinhador.tocar("C4 C#4 E4"))
        alinhador.tocar("F4 G4 A4 G4 F4 E4")

        assertEquals(listOf(true, false) + List(6) { true }, alinhador.resultado().primeiraTentativa(Mao.DIREITA))
    }

    @Test
    fun `varias notas erradas na mesma nota contam todas no total`() {
        val alinhador = alinhador(Maos.DIREITA)

        alinhador.tocar("D4 B3 D4 C4 E4 F4 G4 A4 G4 F4 E4")

        val resultado = alinhador.resultado()
        assertEquals(3, resultado.notasErradas)
        assertEquals(7.0 / 8, resultado.acertoPrimeira)
    }

    @Test
    fun `oitava tolerante numa mao so, fixada pela primeira nota`() {
        val alinhador = alinhador(Maos.DIREITA)

        // O C5 vale pelo C4; dali em diante a mão direita toca uma oitava acima.
        assertEquals(listOf(passou, errada("E4"), passou), alinhador.tocar("C5 E4 E5"))
        alinhador.tocar("F5 G5 A5 G5 F5 E5")

        val resultado = alinhador.resultado()
        assertEquals(resultado.notas.map { it.esperada.alturaMidi + 12 }, resultado.notas.map { it.teclaTocada })
        assertEquals(1, resultado.notasErradas)
    }

    @Test
    fun `primeira nota da mao em outra classe de altura e erro e nao fixa a oitava`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(listOf(errada("D5"), passou, passou), alinhador.tocar("D5 C3 E3"))
    }

    @Test
    fun `as duas maos uma oitava acima, com a direita ou a esquerda primeiro`() {
        for (primeiroPasso in listOf("C5 C4", "C4 C5")) {
            val alinhador = alinhador(Maos.JUNTAS)

            assertEquals(listOf(certa, passou), alinhador.tocar(primeiroPasso))
            alinhador.tocar("E4 E5 F5 F4 G5 G4 A5 A4 G5 G4 F4 F5 E5 E4")

            val resultado = alinhador.resultado()
            assertEquals(1.0, resultado.acertoPrimeira, primeiroPasso)
            for (mao in Mao.entries) {
                val daMao = resultado.daMao(mao)
                assertEquals(daMao.map { it.esperada.alturaMidi + 12 }, daMao.map { it.teclaTocada }, "$primeiroPasso, $mao")
            }
        }
    }

    @Test
    fun `as duas maos uma oitava abaixo, com a direita primeiro`() {
        val alinhador = alinhador(Maos.JUNTAS)

        // O C3 é a nota escrita da ME, mas aqui é a MD que chega primeiro, uma oitava abaixo.
        assertEquals(listOf(certa, passou), alinhador.tocar("C3 C2"))
        alinhador.tocar("E3 E2 F3 F2 G3 G2 A3 A2 G3 G2 F3 F2 E3 E2")

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(60 - 12, resultado.daMao(Mao.DIREITA).first().teclaTocada)
        assertEquals(48 - 12, resultado.daMao(Mao.ESQUERDA).first().teclaTocada)
    }

    @Test
    fun `so a mao esquerda duas oitavas abaixo`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(listOf(certa, passou, certa, passou), alinhador.tocar("C4 C1 E1 E4"))
        // F2 está a 12 semitons do F1 esperado na ME (já deslocada) e a 24 do F4 da MD.
        assertEquals(listOf(errada("F2"), certa, passou), alinhador.tocar("F2 F1 F4"))
        alinhador.tocar("G4 G1 A4 A1 G4 G1 F4 F1 E4 E1")

        val resultado = alinhador.resultado()
        assertEquals(1, resultado.notasErradas)
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(listOf(true, true, false) + List(5) { true }, resultado.primeiraTentativa(Mao.ESQUERDA))
        assertEquals(resultado.daMao(Mao.ESQUERDA).map { it.esperada.alturaMidi - 24 }, resultado.daMao(Mao.ESQUERDA).map { it.teclaTocada })
    }

    @Test
    fun `ordem invertida, a esquerda antes da direita`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(
            List(7) { listOf(certa, passou) }.flatten() + listOf(certa, NotaCerta(passoConcluido = true, terminou = true)),
            alinhador.tocar("C3 C4 E3 E4 F3 F4 G3 G4 A3 A4 G3 G4 F3 F4 E3 E4"),
        )

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(48, resultado.daMao(Mao.ESQUERDA).first().teclaTocada)
        assertEquals(60, resultado.daMao(Mao.DIREITA).first().teclaTocada)
    }

    @Test
    fun `no primeiro passo a segunda tecla tem de ser outra`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(listOf(certa, Ignorado, passou), alinhador.tocar("C4 C4 C3"))
    }

    @Test
    fun `erro no primeiro passo antes de qualquer nota certa vai para a mais proxima na oitava escrita`() {
        val alinhador = alinhador(Maos.JUNTAS)

        // D4 está a 2 semitons do C4 (MD) e a 14 do C3 (ME).
        assertEquals(listOf(errada("D4"), certa, passou), alinhador.tocar("D4 C3 C4"))
        alinhador.tocar("E4 E3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(listOf(false) + List(7) { true }, resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    @Test
    fun `erro no primeiro passo depois da primeira tecla vai para a mao que toca por ultimo`() {
        // A MD toca C4, erra o D4 e a ME chega depois: perde a ME, que ficou com a segunda tecla.
        val alinhador = alinhador(Maos.JUNTAS)
        assertEquals(listOf(certa, errada("D4"), passou), alinhador.tocar("C4 D4 C3"))
        alinhador.tocar("E4 E3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")
        var resultado = alinhador.resultado()
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(listOf(false) + List(7) { true }, resultado.primeiraTentativa(Mao.ESQUERDA))

        // Com as duas mãos uma oitava abaixo e a ME primeiro, quem chega por último é a MD.
        val outro = alinhador(Maos.JUNTAS)
        assertEquals(listOf(certa, errada("D3"), passou), outro.tocar("C2 D3 C3"))
        outro.tocar("E3 E2 F3 F2 G3 G2 A3 A2 G3 G2 F3 F2 E3 E2")
        resultado = outro.resultado()
        assertEquals(listOf(false) + List(7) { true }, resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))
        assertEquals(1, resultado.notasErradas)
    }

    @Test
    fun `forca e instante sao os do toque certo`() {
        val alinhador = alinhador(Maos.DIREITA)

        alinhador.receber(MidiEvent.NotaLigada(62, 120, 0, 10L)) // D4, errada
        alinhador.receber(MidiEvent.NotaLigada(60, 70, 0, 20L)) // C4, certa
        alinhador.receber(MidiEvent.NotaLigada(64, 90, 0, 30L)) // E4
        alinhador.tocar("F4 G4 A4 G4 F4 E4")

        val (primeira, segunda) = alinhador.resultado().notas
        assertEquals(NotaAvaliada(primeira.esperada, false, 60, 70, 20L), primeira)
        assertEquals(NotaAvaliada(segunda.esperada, true, 64, 90, 30L), segunda)
    }

    @Test
    fun `no primeiro passo das maos juntas, cada mao fica com a forca da sua tecla`() {
        val alinhador = alinhador(Maos.JUNTAS)

        alinhador.receber(MidiEvent.NotaLigada(72, 100, 0, 10L)) // C5, MD uma oitava acima
        alinhador.receber(MidiEvent.NotaLigada(60, 40, 0, 11L)) // C4, ME uma oitava acima
        alinhador.tocar("E5 E4 F5 F4 G5 G4 A5 A4 G5 G4 F5 F4 E5 E4")

        val resultado = alinhador.resultado()
        assertEquals(100, resultado.daMao(Mao.DIREITA).first().forca)
        assertEquals(40, resultado.daMao(Mao.ESQUERDA).first().forca)
    }

    @Test
    fun `grupo atual acompanha as repeticoes`() {
        val alinhador = alinhador(Maos.DIREITA, repeticoes = 2)

        assertEquals(1, alinhador.grupoAtual)
        alinhador.tocar("C4 E4 F4 G4 A4 G4 F4 E4")
        assertEquals(2, alinhador.grupoAtual)
        alinhador.tocar("C4 E4 F4 G4 A4 G4 F4 E4")
        assertNull(alinhador.grupoAtual)
        assertEquals(mapOf(1 to 1.0, 2 to 1.0), alinhador.resultado().acertoPrimeiraPorGrupo)
    }

    @Test
    fun `resultado so depois de terminar`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertFailsWith<IllegalStateException> { alinhador.resultado() } // execução sem nenhum evento
        alinhador.tocar("C4 E4")
        val erro = assertFailsWith<IllegalStateException> { alinhador.resultado() }
        assertEquals("A execução ainda não terminou: faltam 6 passos", erro.message)
    }

    @Test
    fun `recusa execucao vazia e acorde numa mao`() {
        assertFailsWith<IllegalArgumentException> { AlinhadorModoEspera(emptyList()) }
        val acorde = listOf(
            NotaEsperada(0.0, 60, Mao.DIREITA, 1, 1.0, 1),
            NotaEsperada(0.0, 64, Mao.DIREITA, 3, 1.0, 1),
        )
        assertFailsWith<IllegalArgumentException> { AlinhadorModoEspera(acorde) }
    }

    @Test
    fun `passos seguem a ordem do tempo, mesmo com a lista fora de ordem`() {
        val notas = listOf(
            NotaEsperada(1.0, 64, Mao.DIREITA, 2, 1.0, 1),
            NotaEsperada(0.0, 60, Mao.DIREITA, 1, 1.0, 1),
        )
        val alinhador = AlinhadorModoEspera(notas)

        assertEquals(listOf(passou, NotaCerta(passoConcluido = true, terminou = true)), alinhador.tocar("C4 E4"))
        assertEquals(notas, alinhador.resultado().notas.map { it.esperada }) // o resultado segue a lista recebida
    }
}
