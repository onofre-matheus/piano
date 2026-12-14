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
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Regras do modo espera com eventos escritos à mão (docs/decisoes/0004-alinhamento-modo-espera.md).
 * O primeiro grupo do Hanon nº 1: MD C4 E4 F4 G4 A4 G4 F4 E4; ME uma oitava abaixo, C3 E3 F3 G3
 * A3 G3 F3 E3. Cada tecla chega 1 ms depois da anterior.
 */
class AlinhadorModoEsperaTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))

    private fun alinhador(maos: Maos, repeticoes: Int = 1) =
        AlinhadorModoEspera(gerarNotas(hanon1, Trecho.PrimeiroGrupo(repeticoes), maos), RESSINCRONIA)

    private var instante = 0L

    private fun ligada(nome: String, forca: Int = 64) =
        MidiEvent.NotaLigada(notaDoNomeCientifico(nome), forca, 0, (++instante) * 1_000_000L)

    /** Toca as teclas pelo nome ("C4 E3"), na ordem, e devolve as respostas. */
    private fun AlinhadorModoEspera.tocar(teclas: String): List<RespostaDoAlinhador> =
        teclas.split(" ").map { receber(ligada(it)) }

    private val certa = NotaCerta(passoConcluido = false, terminou = false)
    private val passou = NotaCerta(passoConcluido = true, terminou = false)
    private val terminou = NotaCerta(passoConcluido = true, terminou = true)
    private val passouEmOutraOitava = NotaCerta(passoConcluido = true, terminou = false, mudouDeOitava = true)
    private fun errada(nome: String, mao: Mao, adiantada: Boolean = false) = NotaErrada(notaDoNomeCientifico(nome), mao, adiantada)

    private fun nota(tempo: Double, nome: String, mao: Mao) = NotaEsperada(tempo, notaDoNomeCientifico(nome), mao, 1, 1.0, 1)

    /** As notas avaliadas da [mao], na ordem. */
    private fun ResultadoModoEspera.daMao(mao: Mao) = notas.filter { it.esperada.mao == mao }

    private fun ResultadoModoEspera.primeiraTentativa(mao: Mao) = daMao(mao).map { it.acertouNaPrimeira }

    private val todasNaPrimeira = List(8) { true }

    /** Todas na primeira, menos a de índice [indice]. */
    private fun perdeu(indice: Int) = List(8) { it != indice }

    private val restoMd = "F4 G4 A4 G4 F4 E4"
    private val restoJuntas = "F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3"

    @Test
    fun `so a nota ligada conta`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(Ignorado, alinhador.receber(MidiEvent.NotaDesligada(60, 0, 0, 1L)))
        assertEquals(Ignorado, alinhador.receber(MidiEvent.Controle(64, 127, 0, 2L)))
        assertEquals(Ignorado, alinhador.receber(MidiEvent.NotaDesligada(72, 0, 0, 3L))) // sem par
        assertEquals(Ignorado, alinhador.receber(MidiEvent.Controle(64, 0, 0, 4L))) // pedal solto sem par
        assertEquals(passou, alinhador.receber(ligada("C4")))
        alinhador.tocar("E4 $restoMd")
        assertEquals(0, alinhador.resultado().teclasAntesDeComecar) // nota solta e pedal nem contam
    }

    @Test
    fun `uma mao, nota a nota, ate terminar`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(List(7) { passou }, alinhador.tocar("C4 E4 F4 G4 A4 G4 F4"))
        assertFalse(alinhador.terminou)
        assertEquals(terminou, alinhador.receber(ligada("E4")))
        assertTrue(alinhador.terminou)
        assertEquals(Ignorado, alinhador.receber(ligada("C4")))

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(0, resultado.notasErradas)
        assertEquals(emptyList(), resultado.diferencasEntreAsMaosNs) // uma mão só: sem sincronia
    }

    @Test
    fun `com as maos juntas, o passo espera as duas notas`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(listOf(certa, passou, certa, passou), alinhador.tocar("C4 C3 E4 E3"))
        // Dentro do passo, a ordem das mãos não importa.
        assertEquals(listOf(certa, passou), alinhador.tocar("F3 F4"))
    }

    // Começo da execução

    @Test
    fun `teclas erradas antes da primeira nota certa nao custam nada`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(listOf(Ignorado, Ignorado, Ignorado, passou), alinhador.tocar("D4 B3 D4 C4"))
        alinhador.tocar("E4 $restoMd")

        val resultado = alinhador.resultado()
        assertEquals(3, resultado.teclasAntesDeComecar)
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
    }

    @Test
    fun `com as maos juntas, a execucao comeca na primeira tecla que serve a uma das maos`() {
        val alinhador = alinhador(Maos.JUNTAS)

        // D4 e D5 antes de qualquer nota certa; o C3 já serve (as duas mãos esperam um dó).
        assertEquals(listOf(Ignorado, Ignorado, certa, passou), alinhador.tocar("D4 D5 C3 C4"))
        alinhador.tocar("E4 E3 $restoJuntas")

        val resultado = alinhador.resultado()
        assertEquals(2, resultado.teclasAntesDeComecar)
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
    }

    @Test
    fun `depois de comecar, a tecla errada conta`() {
        val alinhador = alinhador(Maos.DIREITA)

        // Depois do C4, o erro vai para o E4 pendente, não para o C4 já tocado.
        assertEquals(listOf(Ignorado, passou, errada("C#4", Mao.DIREITA), passou), alinhador.tocar("D5 C4 C#4 E4"))
        alinhador.tocar(restoMd)

        val resultado = alinhador.resultado()
        assertEquals(1, resultado.teclasAntesDeComecar)
        assertEquals(1, resultado.notasErradas)
        assertEquals(perdeu(1), resultado.primeiraTentativa(Mao.DIREITA))
    }

    @Test
    fun `varias teclas erradas na mesma nota contam todas no total, mas tiram o acerto so dela`() {
        val alinhador = alinhador(Maos.DIREITA)

        alinhador.tocar("C4 D4 D#4 D4 E4 $restoMd")

        val resultado = alinhador.resultado()
        assertEquals(3, resultado.notasErradas)
        assertEquals(7.0 / 8, resultado.acertoPrimeira)
    }

    // Regra A: a dona da tecla errada

    @Test
    fun `a nota errada vai para a mao mais perto em altura`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // No 2º passo: E4 (MD) e E3 (ME). D4 está a 2 semitons do E4 e a 10 do E3; F#3 está a 2
        // do E3 e a 10 do E4, que a MD já tocou.
        assertEquals(
            listOf(errada("D4", Mao.DIREITA), certa, errada("F#3", Mao.ESQUERDA), passou),
            alinhador.tocar("D4 E4 F#3 E3"),
        )
        alinhador.tocar(restoJuntas)

        val resultado = alinhador.resultado()
        assertEquals(2, resultado.notasErradas)
        assertEquals(perdeu(1), resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(perdeu(1), resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    @Test
    fun `direita adiantada com as maos juntas, o erro fica na direita e a esquerda segue certa`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // A MD toca o E4 e adianta o F4 (a próxima nota dela) antes de a ME tocar o E3.
        assertEquals(listOf(certa, errada("F4", Mao.DIREITA, adiantada = true), passou), alinhador.tocar("E4 F4 E3"))
        assertEquals(listOf(certa, passou), alinhador.tocar("F4 F3"))
        alinhador.tocar("G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(1, resultado.notasErradas)
        assertEquals(perdeu(2), resultado.primeiraTentativa(Mao.DIREITA)) // o F4, que veio antes da hora
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))
        assertEquals(mapOf(Mao.DIREITA to 7.0 / 8, Mao.ESQUERDA to 1.0), resultado.acertoPrimeiraPorMao)
    }

    @Test
    fun `mao que ja tocou no passo e erra outra tecla perde a proxima nota, sem ser adiantada`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // D#4 está a 1 semitom do E4 que a MD já tocou: é da MD, mas não é a próxima nota dela (F4).
        assertEquals(listOf(certa, errada("D#4", Mao.DIREITA), passou), alinhador.tocar("E4 D#4 E3"))
        alinhador.tocar(restoJuntas)

        val resultado = alinhador.resultado()
        assertEquals(perdeu(2), resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    @Test
    fun `mao que deve a nota e toca a seguinte tambem e adiantada`() {
        val alinhador = alinhador(Maos.DIREITA)

        // A MD pula o E4 e toca o F4: o E4 perde o acerto, e a resposta diz que o F4 foi adiantado.
        assertEquals(listOf(passou, errada("F4", Mao.DIREITA, adiantada = true), passou), alinhador.tocar("C4 F4 E4"))
        alinhador.tocar(restoMd)

        assertEquals(perdeu(1), alinhador.resultado().primeiraTentativa(Mao.DIREITA))
    }

    // Regra D: empate

    @Test
    fun `empate na distancia desempata pela ultima tecla de cada mao`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // 2º passo: A#3 está a 6 semitons do E4 e a 6 do E3. As mãos subiram (do C para o E): a
        // última tecla da MD (C4) está a 2 do A#3, a da ME (C3) a 10. Fica com a MD.
        assertEquals(listOf(errada("A#3", Mao.DIREITA), certa, passou), alinhador.tocar("A#3 E3 E4"))
        alinhador.tocar("F4 F3 G4 G3 A4 A3 G4 G3")
        // 7º passo: B3 está a 6 do F4 e a 6 do F3. As mãos desceram (do G para o F): a última
        // tecla da ME (G3) está a 4 do B3, a da MD (G4) a 8. Fica com a ME.
        assertEquals(listOf(errada("B3", Mao.ESQUERDA), certa, passou), alinhador.tocar("B3 F4 F3"))
        alinhador.tocar("E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(2, resultado.notasErradas)
        // Cada tecla tira o acerto de uma nota só.
        assertEquals(perdeu(1), resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(perdeu(6), resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    @Test
    fun `empate que persiste fica com a direita`() {
        val alinhador = alinhador(Maos.JUNTAS)

        // F#3 está a 6 semitons do C4 e do C3, e as últimas teclas das mãos são esses mesmos dós.
        // Fica com a MD, que já tinha tocado o C4: perde a próxima nota dela.
        assertEquals(listOf(certa, errada("F#3", Mao.DIREITA), passou), alinhador.tocar("C4 F#3 C3"))
        alinhador.tocar("E4 E3 $restoJuntas")

        val resultado = alinhador.resultado()
        assertEquals(1, resultado.notasErradas)
        assertEquals(perdeu(1), resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))
    }

    // Regra C: repetição

    @Test
    fun `repetir a ultima tecla aceita e ignorado e contado a parte`() {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3")

        // Dentro do passo (a MD repete o E4) e depois dele (a ME repete o E3 antes do F3).
        assertEquals(listOf(certa, Ignorado, Ignorado, passou, Ignorado), alinhador.tocar("E4 E4 E4 E3 E3"))
        alinhador.tocar(restoJuntas)

        val resultado = alinhador.resultado()
        assertEquals(3, resultado.repeticoesIgnoradas)
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
    }

    @Test
    fun `nota repetida na partitura conta como a nota seguinte`() {
        val umaMao = AlinhadorModoEspera(listOf(nota(0.0, "C4", Mao.DIREITA), nota(1.0, "C4", Mao.DIREITA), nota(2.0, "D4", Mao.DIREITA)), RESSINCRONIA)

        assertEquals(listOf(passou, passou, Ignorado, terminou), umaMao.tocar("C4 C4 C4 D4"))
        assertEquals(1, umaMao.resultado().repeticoesIgnoradas)
        assertEquals(1.0, umaMao.resultado().acertoPrimeira)

        // Com as mãos juntas, a MD repete o C4 antes de a ME tocar: é repetição; depois do passo, é a nota.
        val juntas = AlinhadorModoEspera(
            listOf(nota(0.0, "C4", Mao.DIREITA), nota(0.0, "C3", Mao.ESQUERDA), nota(1.0, "C4", Mao.DIREITA), nota(1.0, "D3", Mao.ESQUERDA)),
            RESSINCRONIA,
        )
        assertEquals(listOf(certa, Ignorado, passou, certa, terminou), juntas.tocar("C4 C4 C3 C4 D3"))
        assertEquals(1, juntas.resultado().repeticoesIgnoradas)
        assertEquals(1.0, juntas.resultado().acertoPrimeira)
    }

    @Test
    fun `no primeiro passo a segunda tecla tem de ser outra`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(listOf(certa, Ignorado, passou), alinhador.tocar("C4 C4 C3"))
    }

    // Regra B: mudança de oitava

    @Test
    fun `mudanca de oitava no meio da execucao, para cima e para baixo`() {
        val alinhador = alinhador(Maos.DIREITA, repeticoes = 2)

        // Grupo 1: sobe uma oitava no F e volta no segundo G.
        assertEquals(
            listOf(passou, passou, passouEmOutraOitava, passou, passou, passouEmOutraOitava, passou, passou),
            alinhador.tocar("C4 E4 F5 G5 A5 G4 F4 E4"),
        )
        // Grupo 2: começa uma oitava abaixo e segue lá.
        assertEquals(passouEmOutraOitava, alinhador.tocar("C3").single())
        alinhador.tocar("E3 F3 G3 A3 G3 F3 E3")

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira) // não é erro
        assertEquals(0, resultado.notasErradas)
        assertEquals(
            listOf(MudancaDeOitava(Mao.DIREITA, grupo = 1, oitavas = 1), MudancaDeOitava(Mao.DIREITA, 1, -1), MudancaDeOitava(Mao.DIREITA, 2, -1)),
            resultado.mudancasDeOitava,
        )
        assertEquals(listOf("C4", "E4", "F5", "G5", "A5", "G4", "F4", "E4").map(::notaDoNomeCientifico), resultado.notas.take(8).map { it.teclaTocada })
    }

    // Reposicionar a mão (cenários do professor)

    @Test
    fun `cenario 1 - do de teste em C1 e depois comeca em C4, sem erro`() {
        val alinhador = alinhador(Maos.DIREITA)

        // O C1 é a primeira nota certa (em qualquer oitava). O C4 logo depois é a mesma nota em
        // outra oitava: a mão se reposiciona, sem erro, e a primeira nota passa a ter o C4.
        assertEquals(listOf(passou, Ignorado, passou, passou), alinhador.tocar("C1 C4 E4 F4"))
        alinhador.tocar("G4 A4 G4 F4 E4")

        val resultado = alinhador.resultado()
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(listOf(MudancaDeOitava(Mao.DIREITA, 1, 3)), resultado.mudancasDeOitava)
        val primeira = resultado.notas.first()
        assertEquals(notaDoNomeCientifico("C4"), primeira.teclaTocada)
        assertTrue(primeira.reposicionada)
        // Fora da força: o 1º dedo só toca a primeira nota do grupo.
        assertEquals(listOf(2, 3, 4, 5), resultado.forcaMediaPorDedo.getValue(Mao.DIREITA).keys.toList())
    }

    @Test
    fun `cenario 2 - sobe uma oitava no F e se reposiciona de volta, sem erro`() {
        val alinhador = alinhador(Maos.DIREITA)

        assertEquals(
            listOf(passou, passou, passouEmOutraOitava, Ignorado, passou),
            alinhador.tocar("C4 E4 F5 F4 G4"),
        )
        alinhador.tocar("A4 G4 F4 E4")

        val resultado = alinhador.resultado()
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(listOf(MudancaDeOitava(Mao.DIREITA, 1, 1), MudancaDeOitava(Mao.DIREITA, 1, -1)), resultado.mudancasDeOitava)
        assertEquals(notaDoNomeCientifico("F4"), resultado.notas[2].teclaTocada) // o F passou a ter a tecla do reposicionamento
    }

    @Test
    fun `cenario 3 - nota repetida na partitura em outra oitava e a nota, nao reposicionamento`() {
        val alinhador = AlinhadorModoEspera(listOf(nota(0.0, "C4", Mao.DIREITA), nota(1.0, "C4", Mao.DIREITA), nota(2.0, "D4", Mao.DIREITA)), RESSINCRONIA)

        assertEquals(listOf(passou, passouEmOutraOitava, terminou), alinhador.tocar("C4 C5 D5"))

        val resultado = alinhador.resultado()
        assertEquals(listOf("C4", "C5", "D5").map(::notaDoNomeCientifico), resultado.notas.map { it.teclaTocada })
        assertEquals(listOf(false, false, false), resultado.notas.map { it.reposicionada })
        assertEquals(listOf(MudancaDeOitava(Mao.DIREITA, 1, 1)), resultado.mudancasDeOitava)
    }

    @Test
    fun `cenario 4 - do de teste com as maos juntas, o par e refeito sem erro`() {
        // C6 e C4 formam o primeiro par (ME no C4, MD no C6); o C3 refaz o par com o C4, a última
        // tecla da classe: ME no C3, MD no C4.
        val acima = alinhador(Maos.JUNTAS)
        assertEquals(listOf(certa, passou, Ignorado, certa, passou), acima.tocar("C6 C4 C3 E4 E3"))
        acima.tocar(restoJuntas)
        var resultado = acima.resultado()
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
        assertTrue(resultado.notas.all { it.teclaTocada == it.esperada.alturaMidi }) // MD na oitava 4, ME na 3
        assertEquals(listOf(MudancaDeOitava(Mao.ESQUERDA, 1, -1), MudancaDeOitava(Mao.DIREITA, 1, -2)), resultado.mudancasDeOitava)

        // C1 e C4 formam o par (ME no C1); o C3 refaz o par com o C4: só a ME muda.
        val abaixo = alinhador(Maos.JUNTAS)
        assertEquals(listOf(certa, passou, Ignorado, certa, passou), abaixo.tocar("C1 C4 C3 E4 E3"))
        abaixo.tocar(restoJuntas)
        resultado = abaixo.resultado()
        assertEquals(0, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
        assertTrue(resultado.notas.all { it.teclaTocada == it.esperada.alturaMidi })
        assertEquals(listOf(MudancaDeOitava(Mao.ESQUERDA, 1, 2)), resultado.mudancasDeOitava)
        assertEquals(listOf(false, true), resultado.notas.take(2).map { it.reposicionada }) // MD, ME
    }

    @Test
    fun `cenario 5 - reposicionamento que poria a esquerda acima da direita e nota errada`() {
        // Um passo só da ME no meio de um exercício de mãos juntas.
        val notas = listOf(
            nota(0.0, "C4", Mao.DIREITA), nota(0.0, "C3", Mao.ESQUERDA),
            nota(1.0, "D3", Mao.ESQUERDA),
            nota(2.0, "E4", Mao.DIREITA), nota(2.0, "E3", Mao.ESQUERDA),
        )

        // Depois do D3, o D5 seria a ME se reposicionando acima da MD (que espera o E4): é uma tecla
        // errada comum, e a regra A a dá à MD, cuja nota pendente (E4) está mais perto.
        val recusado = AlinhadorModoEspera(notas, RESSINCRONIA)
        assertEquals(listOf(certa, passou, passou, errada("D5", Mao.DIREITA)), recusado.tocar("C4 C3 D3 D5"))
        recusado.tocar("E4 E3")
        assertEquals(1, recusado.resultado().notasErradas)
        assertEquals(emptyList(), recusado.resultado().mudancasDeOitava)
        assertEquals(listOf(true, true, true, false, true), recusado.resultado().notas.map { it.acertouNaPrimeira })

        // O D2 continua abaixo da MD: a ME se reposiciona, sem erro.
        val aceito = AlinhadorModoEspera(notas, RESSINCRONIA)
        assertEquals(listOf(certa, passou, passou, Ignorado, certa, terminou), aceito.tocar("C4 C3 D3 D2 E4 E2"))
        assertEquals(0, aceito.resultado().notasErradas)
        assertEquals(listOf(MudancaDeOitava(Mao.ESQUERDA, 1, -1)), aceito.resultado().mudancasDeOitava)
    }

    // Travas que o senior encontrou com as mãos juntas: todas têm de terminar, sem erro

    /** Toca [teclas] nas mãos juntas e confere que a execução terminou sem erro, com as mãos na oitava escrita no fim. */
    private fun terminaSemErro(teclas: String) {
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar(teclas)

        assertTrue(alinhador.terminou, "não terminou: $teclas")
        val resultado = alinhador.resultado()
        assertEquals(0, resultado.notasErradas, teclas)
        assertEquals(1.0, resultado.acertoPrimeira, teclas)
        assertTrue(resultado.notas.takeLast(2).all { it.teclaTocada == it.esperada.alturaMidi }, teclas)
    }

    @Test
    fun `trava 1 - do de teste C1, a direita primeiro`() = terminaSemErro("C1 C4 C3 E4 E3 E3 E3 $restoJuntas")

    @Test
    fun `trava 2 - do de teste C2, a esquerda e a direita uma oitava abaixo`() = terminaSemErro("C2 C3 C4 E4 E3 E3 $restoJuntas")

    @Test
    fun `trava 3 - do de teste C6, a esquerda primeiro`() = terminaSemErro("C6 C3 C4 E3 E4 E4 $restoJuntas")

    @Test
    fun `trava 4 - do de teste C1, a esquerda primeiro no segundo passo`() = terminaSemErro("C1 C4 C3 E3 E4 E3 E3 $restoJuntas")

    @Test
    fun `trava 5 - as duas maos uma oitava acima, descendo, a direita primeiro`() = terminaSemErro("C5 C4 E4 E3 E3 $restoJuntas")

    @Test
    fun `trava 6 - esbarrao da esquerda aceito e depois o F3`() =
        terminaSemErro("C4 C3 E4 E1 F4 F3 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

    @Test
    fun `mudanca de oitava com as maos juntas`() {
        val alinhador = alinhador(Maos.JUNTAS)

        // A ME começa duas oitavas abaixo (C1) e, no F, sobe uma oitava (F2): ainda abaixo da MD. A
        // mudança vem na segunda tecla do par.
        assertEquals(listOf(certa, passou, certa, passou), alinhador.tocar("C4 C1 E1 E4"))
        assertEquals(listOf(certa, passouEmOutraOitava), alinhador.tocar("F2 F4"))
        alinhador.tocar("G4 G2 A4 A2 G4 G2 F4 F2 E4 E2")

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(listOf(MudancaDeOitava(Mao.ESQUERDA, 1, 1)), resultado.mudancasDeOitava)
        assertEquals(
            listOf(-24, -24, -12, -12, -12, -12, -12, -12),
            resultado.daMao(Mao.ESQUERDA).map { checkNotNull(it.teclaTocada) - it.esperada.alturaMidi },
        )
    }

    @Test
    fun `mudanca de oitava recusada quando a esquerda ficaria acima da direita`() {
        // Um passo só da ME no meio de um exercício de mãos juntas.
        val notas = listOf(
            nota(0.0, "C4", Mao.DIREITA), nota(0.0, "C3", Mao.ESQUERDA),
            nota(1.0, "D3", Mao.ESQUERDA),
            nota(2.0, "E4", Mao.DIREITA), nota(2.0, "E3", Mao.ESQUERDA),
        )

        // D5 tem a classe do D3 esperado, mas poria a ME acima da MD (que está no C4): é erro.
        val recusada = AlinhadorModoEspera(notas, RESSINCRONIA)
        recusada.tocar("C4 C3")
        assertEquals(listOf(errada("D5", Mao.ESQUERDA), passou), recusada.tocar("D5 D3"))
        recusada.tocar("E4 E3")
        assertEquals(listOf(true, true, false, true, true), recusada.resultado().notas.map { it.acertouNaPrimeira })
        assertEquals(emptyList(), recusada.resultado().mudancasDeOitava)

        // D2 continua abaixo da MD: é mudança de oitava, e a ME segue na oitava nova.
        val aceita = AlinhadorModoEspera(notas, RESSINCRONIA)
        aceita.tocar("C4 C3")
        assertEquals(listOf(passouEmOutraOitava, certa, terminou), aceita.tocar("D2 E4 E2"))
        assertEquals(1.0, aceita.resultado().acertoPrimeira)
        assertEquals(listOf(MudancaDeOitava(Mao.ESQUERDA, 1, -1)), aceita.resultado().mudancasDeOitava)
    }

    // Oitava da primeira nota de cada mão

    @Test
    fun `as duas maos uma oitava acima, com a direita ou a esquerda primeiro`() {
        for (primeiroPasso in listOf("C5 C4", "C4 C5")) {
            val alinhador = alinhador(Maos.JUNTAS)

            assertEquals(listOf(certa, passou), alinhador.tocar(primeiroPasso))
            alinhador.tocar("E4 E5 F5 F4 G5 G4 A5 A4 G5 G4 F4 F5 E5 E4")

            val resultado = alinhador.resultado()
            assertEquals(1.0, resultado.acertoPrimeira, primeiroPasso)
            assertEquals(emptyList(), resultado.mudancasDeOitava, primeiroPasso) // a primeira oitava não é mudança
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
    fun `ordem invertida, a esquerda antes da direita`() {
        val alinhador = alinhador(Maos.JUNTAS)

        assertEquals(
            List(7) { listOf(certa, passou) }.flatten() + listOf(certa, terminou),
            alinhador.tocar("C3 C4 E3 E4 F3 F4 G3 G4 A3 A4 G3 G4 F3 F4 E3 E4"),
        )

        val resultado = alinhador.resultado()
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(48, resultado.daMao(Mao.ESQUERDA).first().teclaTocada)
        assertEquals(60, resultado.daMao(Mao.DIREITA).first().teclaTocada)
    }

    @Test
    fun `erro no primeiro passo das maos juntas, entre a primeira e a segunda tecla`() {
        // A MD toca C4, erra o D4 e a ME chega depois. O D4 é da MD, que já tinha tocado: perde a
        // próxima nota dela.
        val alinhador = alinhador(Maos.JUNTAS)
        assertEquals(listOf(certa, errada("D4", Mao.DIREITA), passou), alinhador.tocar("C4 D4 C3"))
        alinhador.tocar("E4 E3 $restoJuntas")
        var resultado = alinhador.resultado()
        assertEquals(perdeu(1), resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))

        // As duas mãos uma oitava abaixo, a ME primeiro (C2). O D3 é da MD, que ainda não tinha
        // tocado: perde o C3 dela.
        val outro = alinhador(Maos.JUNTAS)
        assertEquals(listOf(certa, errada("D3", Mao.DIREITA), passou), outro.tocar("C2 D3 C3"))
        outro.tocar("E3 E2 F3 F2 G3 G2 A3 A2 G3 G2 F3 F2 E3 E2")
        resultado = outro.resultado()
        assertEquals(perdeu(0), resultado.primeiraTentativa(Mao.DIREITA))
        assertEquals(todasNaPrimeira, resultado.primeiraTentativa(Mao.ESQUERDA))
        assertEquals(1, resultado.notasErradas)
    }

    // Sincronia

    @Test
    fun `sincronia so dos passos limpos`() {
        val alinhador = alinhador(Maos.JUNTAS)

        alinhador.tocar("C4 C3") // limpo: 1 ms entre as mãos
        alinhador.tocar("D4 E4 E3") // o D4 erra antes do primeiro toque: fora
        alinhador.tocar("F4 F#3 F3") // o F#3 vem entre os dois toques: fora
        alinhador.tocar("G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        val resultado = alinhador.resultado()
        assertEquals(List(6) { 1_000_000L }, resultado.diferencasEntreAsMaosNs)
        assertEquals(2, resultado.notasErradas)
    }

    @Test
    fun `passo cuja nota perdeu o acerto por tecla adiantada no passo anterior fica fora da sincronia`() {
        val alinhador = alinhador(Maos.JUNTAS)

        // O F4 adiantado suja o 2º passo e tira o acerto do F4 do 3º: os dois ficam fora.
        alinhador.tocar("C4 C3 E4 F4 E3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")

        assertEquals(6, alinhador.resultado().diferencasEntreAsMaosNs.size)
    }

    @Test
    fun `tecla errada da mao que ja tocou tira do calculo o passo em que veio, fora de um par`() {
        // Uma nota de classe diferente em cada mão: não há par, e nenhuma nota deste passo perde o
        // acerto com o G4 (ele é da MD, que já tocou o D4). O passo sai da sincronia mesmo assim, e
        // o seguinte sai porque o E4 perdeu o acerto.
        val notas = listOf(
            nota(0.0, "C4", Mao.DIREITA), nota(0.0, "E3", Mao.ESQUERDA),
            nota(1.0, "D4", Mao.DIREITA), nota(1.0, "F3", Mao.ESQUERDA),
            nota(2.0, "E4", Mao.DIREITA), nota(2.0, "G3", Mao.ESQUERDA),
            nota(3.0, "F4", Mao.DIREITA), nota(3.0, "A3", Mao.ESQUERDA),
        )
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)

        assertEquals(listOf(certa, errada("G4", Mao.DIREITA), passou), alinhador.tocar("C4 E3 D4 G4 F3").drop(2))
        alinhador.tocar("E4 G3 F4 A3")

        val resultado = alinhador.resultado()
        assertEquals(List(2) { 1_000_000L }, resultado.diferencasEntreAsMaosNs) // o 1º e o 4º passos
        assertEquals(listOf(true, true, true, true, false, true, true, true), resultado.notas.map { it.acertouNaPrimeira })
    }

    @Test
    fun `teclas antes de comecar e repeticoes nao tiram o passo da sincronia, reposicionar tira`() {
        val semSujeira = alinhador(Maos.JUNTAS)
        semSujeira.tocar("D4 C4 C3 C3 E4 E4 E3 $restoJuntas")
        assertEquals(8, semSujeira.resultado().diferencasEntreAsMaosNs.size)

        // O C2 refaz o par do 1º passo: o 1º passo e o 2º (em que ele veio) ficam fora.
        val reposicionado = alinhador(Maos.JUNTAS)
        reposicionado.tocar("C3 C4 C2 E4 E3 $restoJuntas")
        val resultado = reposicionado.resultado()
        assertEquals(6, resultado.diferencasEntreAsMaosNs.size)
        assertEquals(0, resultado.notasErradas)
        assertEquals(listOf(MudancaDeOitava(Mao.ESQUERDA, 1, -1), MudancaDeOitava(Mao.ESQUERDA, 1, 1)), resultado.mudancasDeOitava)
    }

    @Test
    fun `erro no ultimo passo depois de a mao tocar nao custa acerto`() {
        // Decisão consciente (ADR 0004): a nota que perderia o acerto seria a próxima da mão, e ela
        // não existe. O erro conta no total.
        val alinhador = alinhador(Maos.JUNTAS)
        alinhador.tocar("C4 C3 E4 E3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3")

        assertEquals(listOf(certa, errada("D#4", Mao.DIREITA), terminou), alinhador.tocar("E4 D#4 E3"))
        val resultado = alinhador.resultado()
        assertEquals(1, resultado.notasErradas)
        assertEquals(1.0, resultado.acertoPrimeira)
    }

    // Força e instante

    @Test
    fun `forca e instante sao os do toque certo`() {
        val alinhador = alinhador(Maos.DIREITA)

        alinhador.receber(MidiEvent.NotaLigada(62, 120, 0, 10L)) // D4, antes de começar
        alinhador.receber(MidiEvent.NotaLigada(60, 70, 0, 20L)) // C4, certa
        alinhador.receber(MidiEvent.NotaLigada(65, 127, 0, 25L)) // F4, errada
        alinhador.receber(MidiEvent.NotaLigada(64, 90, 0, 30L)) // E4
        alinhador.tocar(restoMd)

        val (primeira, segunda) = alinhador.resultado().notas
        assertEquals(NotaAvaliada(primeira.esperada, true, 60, 70, 20L), primeira)
        assertEquals(NotaAvaliada(segunda.esperada, false, 64, 90, 30L), segunda)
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
    fun `nota avaliada recusa tecla e forca fora do MIDI`() {
        val esperada = nota(0.0, "C4", Mao.DIREITA)

        assertFailsWith<IllegalArgumentException> { NotaAvaliada(esperada, true, 128, 64, 0L) }
        assertFailsWith<IllegalArgumentException> { NotaAvaliada(esperada, true, -1, 64, 0L) }
        assertFailsWith<IllegalArgumentException> { NotaAvaliada(esperada, true, 60, 0, 0L) }
        assertFailsWith<IllegalArgumentException> { NotaAvaliada(esperada, true, 60, 128, 0L) }
        assertEquals(127, NotaAvaliada(esperada, true, 127, 127, 0L).forca)
    }

    // Andamento da execução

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
        assertFailsWith<IllegalArgumentException> { AlinhadorModoEspera(emptyList(), RESSINCRONIA) }
        val acorde = listOf(nota(0.0, "C4", Mao.DIREITA), nota(0.0, "E4", Mao.DIREITA))
        assertFailsWith<IllegalArgumentException> { AlinhadorModoEspera(acorde, RESSINCRONIA) }
    }

    @Test
    fun `passos seguem a ordem do tempo, mesmo com a lista fora de ordem`() {
        val notas = listOf(nota(1.0, "E4", Mao.DIREITA), nota(0.0, "C4", Mao.DIREITA))
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)

        assertEquals(listOf(passou, terminou), alinhador.tocar("C4 E4"))
        assertEquals(notas, alinhador.resultado().notas.map { it.esperada }) // o resultado segue a lista recebida
    }

    @Test
    fun `devidas, posicao no grupo, comecou e o resultado ate agora, so de leitura`() {
        val juntas = alinhador(Maos.JUNTAS)
        assertFalse(juntas.comecou)
        assertNull(juntas.resultadoAteAgora())
        assertEquals(listOf("C4", "C3"), juntas.devidas.map { nomeCientificoDe(it) })
        assertEquals(PosicaoNoGrupo(1, 8), juntas.posicaoNoGrupo)
        juntas.tocar("D4") // antes de começar
        assertFalse(juntas.comecou)
        assertNull(juntas.resultadoAteAgora())

        juntas.tocar("C4") // a primeira tecla do par: as duas notas continuam sem tecla, e o passo não muda
        assertTrue(juntas.comecou)
        assertEquals(PosicaoNoGrupo(1, 8), juntas.posicaoNoGrupo)
        // ...mas, pelo palpite, a direita já tocou: só a esquerda deve a nota.
        assertEquals(listOf("C3"), juntas.devidas.map { nomeCientificoDe(it) })
        // Começou: o resultado até agora já tem essa tecla, como a nota da mão mais perto (o mesmo palpite).
        val soAPrimeira = checkNotNull(juntas.resultadoAteAgora())
        assertEquals(listOf("C4"), soAPrimeira.notas.map { nomeCientificoDe(it.esperada) })
        assertEquals(Mao.DIREITA, soAPrimeira.notas.single().esperada.mao)
        juntas.tocar("C3")
        assertEquals(listOf("E4", "E3"), juntas.devidas.map { nomeCientificoDe(it) }) // nenhuma tecla do par do mi ainda
        assertEquals(PosicaoNoGrupo(2, 8), juntas.posicaoNoGrupo) // o passo das duas mãos
        juntas.tocar("E4")
        assertEquals(listOf("E3"), juntas.devidas.map { nomeCientificoDe(it) }) // o mi da direita já veio
        juntas.tocar("D3") // tecla errada da esquerda: ela perde o acerto do mi

        // O par do mi ainda não se completou: entram as notas do dó e o mi da direita.
        val parcial = checkNotNull(juntas.resultadoAteAgora())
        assertEquals(listOf("C4", "C3", "E4"), parcial.notas.map { nomeCientificoDe(it.esperada) })
        assertEquals(1, parcial.notasErradas)
        assertEquals(1, parcial.teclasAntesDeComecar)
        assertEquals(1, parcial.diferencasEntreAsMaosNs.size) // só o passo concluído

        juntas.tocar("E3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3")
        assertTrue(juntas.terminou)
        assertTrue(juntas.devidas.isEmpty())
        assertNull(juntas.posicaoNoGrupo)
        assertEquals(juntas.resultado(), juntas.resultadoAteAgora())
        assertEquals(listOf(true, true, true, false), juntas.resultado().notas.take(4).map { it.acertouNaPrimeira })
    }

    @Test
    fun `a posicao recomeca a cada repeticao do grupo`() {
        val direita = alinhador(Maos.DIREITA, repeticoes = 2)
        assertEquals(PosicaoNoGrupo(1, 8), direita.posicaoNoGrupo)
        direita.tocar("C4 E4 F4 G4 A4 G4 F4")
        assertEquals(PosicaoNoGrupo(8, 8), direita.posicaoNoGrupo)
        assertEquals(1, direita.grupoAtual)
        direita.tocar("E4")
        assertEquals(PosicaoNoGrupo(1, 8), direita.posicaoNoGrupo)
        assertEquals(2, direita.grupoAtual)
    }

    private fun nomeCientificoDe(nota: NotaEsperada) = io.github.onofrematheus.piano.core.midi.nomeCientifico(nota.alturaMidi)
}
