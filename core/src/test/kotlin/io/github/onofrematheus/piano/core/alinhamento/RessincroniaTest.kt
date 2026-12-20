package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.NotaCerta
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.NotaErrada
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.Pendente
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador.Reavaliadas
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.nomeCientifico
import io.github.onofrematheus.piano.core.midi.notaDoNomeCientifico
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao.ErraESegue
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A ressincronia do modo espera (decisão do professor no PR #6; docs/decisoes/0004-alinhamento-modo-espera.md):
 * o aluno erra, segue tocando o trecho olhando o livro, e o alinhador passa a acompanhá-lo, com os
 * números do `progression.json` (3 passos seguidos, começando até 2 passos adiante).
 */
class RessincroniaTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))

    private fun alinhador(fase: Int): AlinhadorModoEspera {
        val daFase = progressao.fase(fase)
        return AlinhadorModoEspera(gerarNotas(hanon1, daFase.trecho, daFase.maos), RESSINCRONIA)
    }

    private var instante = 0L

    /** Toca as teclas pelo nome ("C4 E3"), na ordem, e devolve as respostas. */
    private fun AlinhadorModoEspera.tocar(teclas: String): List<RespostaDoAlinhador> =
        teclas.split(" ").map { receber(MidiEvent.NotaLigada(notaDoNomeCientifico(it), 64, 0, (++instante) * 1_000_000L)) }

    private val grupoMd = "C4 E4 F4 G4 A4 G4 F4 E4"
    private val grupoJuntas = "C4 C3 E4 E3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3"
    private val passou = NotaCerta(passoConcluido = true, terminou = false)
    private val ressincronizou = NotaCerta(passoConcluido = true, terminou = false, ressincronizou = true)
    private fun errada(nome: String, mao: Mao = Mao.DIREITA, adiantada: Boolean = false) =
        NotaErrada(notaDoNomeCientifico(nome), mao, adiantada)

    @Test
    fun `fase 1, o cenario do usuario - do, re no lugar do mi, e segue`() {
        val alinhador = alinhador(1)

        assertEquals(listOf(passou, errada("D4")), alinhador.tocar("C4 D4"))
        assertEquals(PosicaoNoGrupo(2, 8), alinhador.posicaoNoGrupo)
        // O fá, o sol e o lá seguem o trecho: ficam pendentes, e o app continua esperando o mi.
        assertEquals(listOf(Pendente, Pendente), alinhador.tocar("F4 G4"))
        assertEquals(PosicaoNoGrupo(2, 8), alinhador.posicaoNoGrupo)
        assertEquals(listOf("E4"), alinhador.devidas.map { nomeCientifico(it.alturaMidi) })
        // No terceiro passo seguido, o app passa a acompanhar o aluno: a posição pula para o sol.
        assertEquals(listOf(ressincronizou), alinhador.tocar("A4"))
        assertEquals(PosicaoNoGrupo(6, 8), alinhador.posicaoNoGrupo)

        alinhador.tocar("G4 F4 E4 $grupoMd $grupoMd $grupoMd")
        assertTrue(alinhador.terminou)
        val resultado = alinhador.resultado()
        assertEquals(32, resultado.notas.size)
        assertEquals(31, resultado.notas.count { it.acertouNaPrimeira })
        assertEquals(1, resultado.notasErradas)
        assertEquals(listOf(Ressincronia(grupo = 1, passo = 2, passosPerdidos = 1, notasPerdidas = 1)), resultado.ressincronias)
        val perdida = resultado.notas[1]
        assertTrue(perdida.perdida)
        assertEquals(null, perdida.teclaTocada)
        assertEquals(mapOf(1 to 7.0 / 8, 2 to 1.0, 3 to 1.0, 4 to 1.0), resultado.acertoPrimeiraPorGrupo)
        // As notas da sequência contam como certas de primeira.
        assertTrue(resultado.notas.subList(2, 5).all { it.acertouNaPrimeira })
    }

    @Test
    fun `fase 3, o cenario do usuario com as duas maos`() {
        val alinhador = alinhador(3)

        assertEquals(listOf(errada("D4"), errada("D3", Mao.ESQUERDA)), alinhador.tocar("C4 C3 D4 D3").drop(2))
        assertEquals(List(5) { Pendente } + ressincronizou, alinhador.tocar("F4 F3 G4 G3 A4 A3"))
        assertEquals(PosicaoNoGrupo(6, 8), alinhador.posicaoNoGrupo)

        alinhador.tocar("G4 G3 F4 F3 E4 E3 $grupoJuntas $grupoJuntas $grupoJuntas")
        val resultado = alinhador.resultado()
        assertEquals(62, resultado.notas.count { it.acertouNaPrimeira })
        assertEquals(64, resultado.notas.size)
        assertEquals(2, resultado.notasErradas)
        assertEquals(listOf(Ressincronia(1, 2, 1, 2)), resultado.ressincronias)
        assertEquals(listOf("E4", "E3"), resultado.notas.filter { it.perdida }.map { nomeCientifico(it.esperada.alturaMidi) })
        // O primeiro passo da sequência vem depois de um erro: fica fora da sincronia; os outros entram.
        assertEquals(32 - 2, resultado.diferencasEntreAsMaosNs.size)
    }

    @Test
    fun `maos juntas, so perde o acerto a nota que ainda era devida`() {
        val alinhador = alinhador(3)

        // A esquerda tocou o mi certo; a direita tocou ré no lugar do mi e seguiu com a esquerda.
        alinhador.tocar("C4 C3 E3 D4 F4 F3 G4 G3 A4 A3")
        alinhador.tocar("G4 G3 F4 F3 E4 E3 $grupoJuntas $grupoJuntas $grupoJuntas")
        val resultado = alinhador.resultado()
        assertEquals(63, resultado.notas.count { it.acertouNaPrimeira })
        assertEquals(listOf(Ressincronia(1, 2, 1, 1)), resultado.ressincronias)
        val mi = resultado.notas.subList(2, 4).associate { it.esperada.mao to it }
        assertTrue(mi.getValue(Mao.DIREITA).perdida)
        assertTrue(mi.getValue(Mao.ESQUERDA).acertouNaPrimeira)
    }

    @Test
    fun `maos juntas, a primeira tecla de um par fica com a mao mais perto e a outra nota se perde`() {
        val alinhador = alinhador(3)

        // O mi da direita esperava o da esquerda; veio um ré na esquerda, e o aluno seguiu.
        alinhador.tocar("C4 C3 E4 D3 F4 F3 G4 G3 A4 A3 G4 G3 F4 F3 E4 E3 $grupoJuntas $grupoJuntas $grupoJuntas")
        val resultado = alinhador.resultado()
        val mi = resultado.notas.subList(2, 4).associate { it.esperada.mao to it }
        assertEquals(notaDoNomeCientifico("E4"), mi.getValue(Mao.DIREITA).teclaTocada)
        assertTrue(mi.getValue(Mao.DIREITA).acertouNaPrimeira)
        assertTrue(mi.getValue(Mao.ESQUERDA).perdida)
        assertEquals(63, resultado.notas.count { it.acertouNaPrimeira })
    }

    @Test
    fun `a sequencia que quebra conta as teclas dela como erradas, como antes`() {
        val alinhador = alinhador(1)

        alinhador.tocar("C4 D4")
        assertEquals(listOf(Pendente, Pendente), alinhador.tocar("F4 G4"))
        // O si quebra a sequência: o fá, o sol e o si contam agora como erradas, uma vez cada.
        val quebrou = alinhador.tocar("B4").single()
        assertEquals(
            Reavaliadas(
                listOf(
                    Reavaliada(alinhador.devidas, errada("F4", adiantada = true)),
                    Reavaliada(alinhador.devidas, errada("G4")),
                    Reavaliada(alinhador.devidas, errada("B4")),
                ),
            ),
            quebrou,
        )
        assertEquals(PosicaoNoGrupo(2, 8), alinhador.posicaoNoGrupo)
        // O app continua esperando o mi.
        assertEquals(listOf(passou), alinhador.tocar("E4"))

        alinhador.tocar("F4 G4 A4 G4 F4 E4 $grupoMd $grupoMd $grupoMd")
        val resultado = alinhador.resultado()
        assertEquals(4, resultado.notasErradas)
        assertEquals(31, resultado.notas.count { it.acertouNaPrimeira })
        assertTrue(resultado.ressincronias.isEmpty())
    }

    @Test
    fun `a sequencia que quebra pode recomecar numa tecla seguinte`() {
        val alinhador = alinhador(1)

        alinhador.tocar("C4 D4 F4")
        // O si quebra a sequência que começou no fá; depois, o sol começa outra, dois passos adiante do mi.
        val respostas = alinhador.tocar("B4 G4 A4 G4")
        assertEquals(listOf(Pendente, Pendente, ressincronizou), respostas.drop(1))
        assertEquals(PosicaoNoGrupo(7, 8), alinhador.posicaoNoGrupo)
        alinhador.tocar("F4 E4 $grupoMd $grupoMd $grupoMd")
        val resultado = alinhador.resultado()
        assertEquals(listOf(Ressincronia(1, 2, 2, 2)), resultado.ressincronias)
        assertEquals(3, resultado.notasErradas) // ré, fá e si
        assertEquals(30, resultado.notas.count { it.acertouNaPrimeira })
    }

    @Test
    fun `comeco dois passos adiante - o mi e o fa ficam perdidos`() {
        val alinhador = alinhador(1)

        alinhador.tocar("C4 D4")
        assertEquals(listOf(Pendente, Pendente, ressincronizou), alinhador.tocar("G4 A4 G4"))
        assertEquals(PosicaoNoGrupo(7, 8), alinhador.posicaoNoGrupo)
        alinhador.tocar("F4 E4 $grupoMd $grupoMd $grupoMd")
        val resultado = alinhador.resultado()
        assertEquals(listOf(Ressincronia(1, 2, 2, 2)), resultado.ressincronias)
        assertEquals(30, resultado.notas.count { it.acertouNaPrimeira })
        assertEquals(listOf(true, false, false, true, true), resultado.notas.take(5).map { !it.perdida })
    }

    @Test
    fun `tres passos adiante nao ressincroniza`() {
        val alinhador = alinhador(1)

        alinhador.tocar("C4 D4")
        // Lá, sol, fá: os passos 5 a 7, três adiante do mi. O sol (dois adiante) tenta uma sequência e
        // quebra no fá; o fá (um adiante) ainda pode começar outra, que fica pendente.
        val respostas = alinhador.tocar("A4 G4 F4")
        assertTrue(respostas.none { it is NotaCerta }, "$respostas")
        assertEquals(PosicaoNoGrupo(2, 8), alinhador.posicaoNoGrupo)
        // Para a espera estrita, as quatro são erradas (a do fá ainda pode sair, se ele seguir).
        assertEquals(4, checkNotNull(alinhador.resultadoAteAgora()).notasErradas)
    }

    @Test
    fun `a sequencia atravessa a passagem de uma repeticao para a seguinte`() {
        val alinhador = alinhador(1)

        alinhador.tocar("$grupoMd C4 E4 F4 G4 A4 G4 D4")
        // Fá errado no fim da 2ª repetição; o aluno segue: mi, e a 3ª repetição.
        assertEquals(listOf(Pendente, Pendente, ressincronizou), alinhador.tocar("E4 C4 E4"))
        assertEquals(3, alinhador.grupoAtual)
        assertEquals(PosicaoNoGrupo(3, 8), alinhador.posicaoNoGrupo)
        alinhador.tocar("F4 G4 A4 G4 F4 E4 $grupoMd")
        assertEquals(listOf(Ressincronia(2, 7, 1, 1)), alinhador.resultado().ressincronias)
    }

    @Test
    fun `repeticao e mudanca de oitava continuam valendo dentro da sequencia`() {
        val alinhador = alinhador(1)

        alinhador.tocar("C4 D4")
        // O fá repetido é ignorado; o sol e o lá numa oitava acima mudam a oitava da mão.
        val respostas = alinhador.tocar("F4 F4 G5 A5")
        assertEquals(NotaCerta(passoConcluido = true, terminou = false, mudouDeOitava = true, ressincronizou = true), respostas.last())
        alinhador.tocar("G5 F5 E5 $grupoMd $grupoMd $grupoMd")
        val resultado = alinhador.resultado()
        assertEquals(1, resultado.repeticoesIgnoradas)
        assertEquals(listOf(Ressincronia(1, 2, 1, 1)), resultado.ressincronias)
        assertEquals(31, resultado.notas.count { it.acertouNaPrimeira })
    }

    @Test
    fun `perto do fim, basta tocar ate o ultimo passo`() {
        val penultimo = alinhador(1)
        val quaseTudo = "$grupoMd $grupoMd $grupoMd C4 E4 F4 G4 A4 G4"
        penultimo.tocar(quaseTudo)
        assertEquals(listOf(errada("D4"), NotaCerta(passoConcluido = true, terminou = true, ressincronizou = true)), penultimo.tocar("D4 E4"))
        assertEquals(listOf(Ressincronia(4, 7, 1, 1)), penultimo.resultado().ressincronias)

        // Do antepenúltimo, pulando o penúltimo: o último sozinho basta.
        val antepenultimo = alinhador(1)
        antepenultimo.tocar("$grupoMd $grupoMd $grupoMd C4 E4 F4 G4 A4")
        assertEquals(
            listOf(errada("B4"), NotaCerta(passoConcluido = true, terminou = true, ressincronizou = true)),
            antepenultimo.tocar("B4 E4"),
        )
        assertEquals(listOf(Ressincronia(4, 6, 2, 2)), antepenultimo.resultado().ressincronias)
    }

    @Test
    fun `no ultimo passo a espera continua estrita`() {
        val alinhador = alinhador(1)
        alinhador.tocar("$grupoMd $grupoMd $grupoMd C4 E4 F4 G4 A4 G4 F4")
        assertEquals(listOf(errada("D4"), errada("C4"), errada("F#4")), alinhador.tocar("D4 C4 F#4"))
        assertFalse(alinhador.terminou)
        assertEquals(NotaCerta(passoConcluido = true, terminou = true), alinhador.tocar("E4").single())
        assertTrue(alinhador.resultado().ressincronias.isEmpty())
    }

    @Test
    fun `quem pula uma nota - a tecla adiantada mostra o aviso, conta como errada e comeca a sequencia`() {
        val alinhador = alinhador(1)

        // O aluno pulou o mi: o fá é a tecla errada de sempre ("Pulou o mi.")...
        assertEquals(errada("F4", adiantada = true), alinhador.tocar("C4 F4")[1])
        // ...e também o primeiro passo da sequência: fá, sol, lá.
        assertEquals(listOf(Pendente, ressincronizou), alinhador.tocar("G4 A4"))
        assertEquals(PosicaoNoGrupo(6, 8), alinhador.posicaoNoGrupo)
        alinhador.tocar("G4 F4 E4 $grupoMd $grupoMd $grupoMd")
        val resultado = alinhador.resultado()
        assertEquals(listOf(Ressincronia(1, 2, 1, 1)), resultado.ressincronias)
        assertEquals(1, resultado.notasErradas)
        assertEquals(31, resultado.notas.count { it.acertouNaPrimeira })
    }

    @Test
    fun `uma mao andando um passo a frente da outra nao ressincroniza`() {
        val alinhador = alinhador(3)
        alinhador.tocar("C4 C3 E4 E3")

        // A direita anda um passo à frente da esquerda: fá, sol (não esperou), fá da esquerda, lá, sol...
        val respostas = alinhador.tocar("F4 G4 F3 A4 G3 G4 A3 F4 G3 E4 F3")
        assertTrue(errada("G4", adiantada = true) in respostas, "$respostas")
        assertTrue(respostas.none { it is NotaCerta && it.ressincronizou }, "$respostas")
        val ateAgora = checkNotNull(alinhador.resultadoAteAgora())
        assertTrue(ateAgora.ressincronias.isEmpty())
        assertTrue(ateAgora.notas.none { it.perdida })
    }

    @Test
    fun `erra e segue com o sintetizador, nas tres fases`() {
        for (numero in 1..3) {
            val fase = progressao.fase(numero)
            val notas = gerarNotas(hanon1, fase.trecho, fase.maos)
            val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
            // Em cada repetição, o fá do 3º dedo (da direita, nas mãos juntas) sai fá sustenido, e o aluno segue.
            val indices = (0 until 4).map { repeticao -> notas.indexOfFirst { it.grupo == repeticao + 1 && it.dedo == 3 } }.toSet()
            PerformanceSynth().tocar(notas, ErraESegue(indices)).forEach { alinhador.receber(it) }

            assertTrue(alinhador.terminou, "fase $numero")
            val resultado = alinhador.resultado()
            assertEquals(4, resultado.ressincronias.size, "fase $numero")
            assertEquals(notas.size - 4, resultado.notas.count { it.acertouNaPrimeira }, "fase $numero")
            assertEquals(4, resultado.notasErradas, "fase $numero")
        }
    }
}
