package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.model.Trecho
import io.github.onofrematheus.piano.core.progressao.aprova
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao
import io.github.onofrematheus.piano.core.teste.Perturbacao.DedoFraco
import io.github.onofrematheus.piano.core.teste.Perturbacao.EsquerdaAntes
import io.github.onofrematheus.piano.core.teste.Perturbacao.ForcaDiferente
import io.github.onofrematheus.piano.core.teste.Perturbacao.MaosDesencontradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotaExtra
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.OitavaDeslocada
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O alinhador do modo espera com execuções do [PerformanceSynth], nas fases reais do `progression.json`. */
class AlinhadorComSynthTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))
    private val synth = PerformanceSynth(bpm = 60.0, forca = 80)

    private fun notasDa(fase: Fase) = gerarNotas(hanon1, fase.trecho, fase.maos)
    private val fase1 = notasDa(progressao.fase(1)) // MD, 32 notas; dedos 1 2 3 4 5 4 3 2 em cada grupo
    private val fase3 = notasDa(progressao.fase(3)) // juntas, 64 notas em 32 passos, MD nos índices pares
    // Juntos até 50 ms; alerta com a mediana acima de 150 ms e pelo menos 16 passos medidos.
    private val limitesDaFase3 = checkNotNull(progressao.fase(3).limitesDeSincronia)

    /** Passa os [eventos] pelo alinhador um a um e devolve as respostas e o resultado. */
    private fun alinhar(notas: List<NotaEsperada>, eventos: List<MidiEvent>): Pair<List<RespostaDoAlinhador>, ResultadoModoEspera> {
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
        val respostas = eventos.map { alinhador.receber(it) }
        assertTrue(alinhador.terminou, "a execução sintética não terminou")
        return respostas to alinhador.resultado()
    }

    private fun resultado(notas: List<NotaEsperada>, vararg perturbacoes: Perturbacao) =
        alinhar(notas, synth.tocar(notas, *perturbacoes)).second

    private fun ResultadoModoEspera.indicesSemAcerto() = notas.indices.filter { !notas[it].acertouNaPrimeira }

    @Test
    fun `execucao perfeita das fases 1 a 3 da 100 por cento`() {
        for (fase in progressao.fases) {
            val resultado = resultado(notasDa(fase))

            assertEquals(1.0, resultado.acertoPrimeira, fase.nome)
            assertEquals(0, resultado.notasErradas, fase.nome)
            assertEquals(mapOf(1 to 1.0, 2 to 1.0, 3 to 1.0, 4 to 1.0), resultado.acertoPrimeiraPorGrupo, fase.nome)
            assertTrue(fase.aprova(resultado.acertoPrimeira), fase.nome)
        }
    }

    @Test
    fun `cada passo concluido responde uma vez e o ultimo termina`() {
        val (respostas, _) = alinhar(fase3, synth.tocar(fase3))

        val certas = respostas.filterIsInstance<RespostaDoAlinhador.NotaCerta>()
        assertEquals(64, certas.size)
        assertEquals(32, certas.count { it.passoConcluido })
        assertEquals(RespostaDoAlinhador.NotaCerta(passoConcluido = true, terminou = true), certas.last())
        assertEquals(1, certas.count { it.terminou })
        assertEquals(64, respostas.count { it == RespostaDoAlinhador.Ignorado }) // as notas soltas
    }

    @Test
    fun `exercicio completo, maos juntas, perfeito`() {
        val completo = gerarNotas(hanon1, Trecho.Completo, Maos.JUNTAS)

        val resultado = resultado(completo, EsquerdaAntes, OitavaDeslocada(Mao.DIREITA, -1), OitavaDeslocada(Mao.ESQUERDA, -1))

        assertEquals(450, resultado.notas.size)
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(29, resultado.acertoPrimeiraPorGrupo.size)
    }

    @Test
    fun `erros conhecidos dao a porcentagem esperada`() {
        val resultado = resultado(fase1, NotasErradas(setOf(3, 17)))

        assertEquals(listOf(3, 17), resultado.indicesSemAcerto())
        assertEquals(30.0 / 32, resultado.acertoPrimeira)
        assertEquals(2, resultado.notasErradas)
        assertEquals(mapOf(1 to 7.0 / 8, 2 to 1.0, 3 to 7.0 / 8, 4 to 1.0), resultado.acertoPrimeiraPorGrupo)
        assertEquals(mapOf(Mao.DIREITA to 30.0 / 32), resultado.acertoPrimeiraPorMao)
        assertFalse(progressao.fase(1).aprova(resultado.acertoPrimeira)) // 93,75% < 95%
    }

    @Test
    fun `um erro em 32 notas ainda aprova`() {
        val resultado = resultado(fase1, NotasErradas(setOf(9), desvioSemitons = -1))

        assertEquals(31.0 / 32, resultado.acertoPrimeira)
        assertTrue(progressao.fase(1).aprova(resultado.acertoPrimeira))
    }

    @Test
    fun `com as maos juntas, o erro da direita nao tira o acerto da esquerda`() {
        // Índice 4: MD do 3º passo (F4). A tecla errada (F#4) chega antes da ME (F3).
        val resultado = resultado(fase3, NotasErradas(setOf(4)))

        assertEquals(listOf(4), resultado.indicesSemAcerto())
        assertEquals(mapOf(Mao.DIREITA to 31.0 / 32, Mao.ESQUERDA to 1.0), resultado.acertoPrimeiraPorMao)
    }

    @Test
    fun `nota extra entre dois passos conta para o passo seguinte`() {
        val resultado = resultado(fase1, NotaExtra(depoisDoIndice = 5, tecla = 30))

        assertEquals(listOf(6), resultado.indicesSemAcerto())
        assertEquals(1, resultado.notasErradas)
    }

    @Test
    fun `nota extra dentro do passo das maos juntas conta para a mao que falta`() {
        // Índices 10 e 11: MD e ME do 6º passo. A extra chega depois da MD e antes da ME.
        val resultado = resultado(fase3, NotaExtra(depoisDoIndice = 10, tecla = 30))

        assertEquals(listOf(11), resultado.indicesSemAcerto())
    }

    @Test
    fun `repetir a ultima tecla aceita nao e erro, dentro ou depois do passo`() {
        // A MD repete o G4 antes de a ME tocar o G3 do 6º passo.
        val dentro = resultado(fase3, NotaExtra(depoisDoIndice = 10, tecla = fase3[10].alturaMidi))
        assertEquals(1.0, dentro.acertoPrimeira)
        assertEquals(0, dentro.notasErradas)
        assertEquals(1, dentro.repeticoesIgnoradas)

        // A ME repete o G3 depois de o 6º passo acabar, antes de tocar o F3 do 7º.
        val depois = resultado(fase3, NotaExtra(depoisDoIndice = 11, tecla = fase3[11].alturaMidi))
        assertEquals(1.0, depois.acertoPrimeira)
        assertEquals(0, depois.notasErradas)
        assertEquals(1, depois.repeticoesIgnoradas)
    }

    @Test
    fun `oitava deslocada nao penaliza`() {
        assertEquals(1.0, resultado(fase1, OitavaDeslocada(Mao.DIREITA, 1)).acertoPrimeira)
        assertEquals(emptyList(), resultado(fase1, OitavaDeslocada(Mao.DIREITA, 1)).mudancasDeOitava) // é a oitava desde o começo
        assertEquals(1.0, resultado(notasDa(progressao.fase(2)), OitavaDeslocada(Mao.ESQUERDA, -1)).acertoPrimeira)
        assertEquals(1.0, resultado(fase3, OitavaDeslocada(Mao.ESQUERDA, -2)).acertoPrimeira)
        assertEquals(1.0, resultado(fase3, OitavaDeslocada(Mao.DIREITA, 1), OitavaDeslocada(Mao.ESQUERDA, 1)).acertoPrimeira)
    }

    @Test
    fun `as duas maos deslocadas e a esquerda primeiro, cada mao com as suas teclas`() {
        for (oitavas in listOf(-1, 1)) {
            val resultado = resultado(fase3, EsquerdaAntes, OitavaDeslocada(Mao.DIREITA, oitavas), OitavaDeslocada(Mao.ESQUERDA, oitavas))

            assertEquals(1.0, resultado.acertoPrimeira)
            assertTrue(resultado.notas.all { it.teclaTocada == it.esperada.alturaMidi + 12 * oitavas }, "oitavas $oitavas")
        }
    }

    @Test
    fun `dedo fraco aparece na forca por dedo`() {
        val resultado = resultado(fase1, DedoFraco(Mao.DIREITA, dedo = 4, fator = 0.75))

        assertEquals(mapOf(1 to 80.0, 2 to 80.0, 3 to 80.0, 4 to 60.0, 5 to 80.0), resultado.forcaMediaPorDedo[Mao.DIREITA])
        // 24 notas com 80 e 8 (o 4º dedo, duas vezes por grupo) com 60: média 75, desvio padrão √75.
        assertEquals(sqrt(75.0) / 75.0, resultado.coeficienteDeVariacaoDaForca.getValue(Mao.DIREITA), 1e-12)
        assertEquals(1.0, resultado.acertoPrimeira) // a força não conta para a aprovação
    }

    @Test
    fun `forca so das notas acertadas de primeira`() {
        // As notas 3 e 11 (4º dedo) saem erradas e são corrigidas com força 127.
        val resultado = resultado(fase1, NotasErradas(setOf(3, 11)), ForcaDiferente(setOf(3, 11), forca = 127))

        assertEquals(listOf(3, 11), resultado.indicesSemAcerto())
        assertEquals(mapOf(1 to 80.0, 2 to 80.0, 3 to 80.0, 4 to 80.0, 5 to 80.0), resultado.forcaMediaPorDedo[Mao.DIREITA])
        assertEquals(0.0, resultado.coeficienteDeVariacaoDaForca.getValue(Mao.DIREITA))

        // Se todas as notas do 4º dedo forem corrigidas, ele fica de fora.
        val quartoDedo = fase1.indices.filter { fase1[it].dedo == 4 }.toSet()
        val semOQuarto = resultado(fase1, NotasErradas(quartoDedo), ForcaDiferente(quartoDedo, forca = 20))
        assertEquals(listOf(1, 2, 3, 5), semOQuarto.forcaMediaPorDedo.getValue(Mao.DIREITA).keys.toList())
        assertEquals(0.0, semOQuarto.coeficienteDeVariacaoDaForca.getValue(Mao.DIREITA))
    }

    @Test
    fun `a nota final, sem dedo, fica fora da forca da mao`() {
        val completo = gerarNotas(hanon1, Trecho.Completo, Maos.DIREITA)
        val resultado = resultado(completo, ForcaDiferente(setOf(completo.lastIndex), forca = 20))

        assertNull(completo.last().dedo)
        assertEquals(1.0, resultado.acertoPrimeira)
        assertEquals(0.0, resultado.coeficienteDeVariacaoDaForca.getValue(Mao.DIREITA))
        assertEquals(setOf(80.0), resultado.forcaMediaPorDedo.getValue(Mao.DIREITA).values.toSet())
    }

    @Test
    fun `forca igual em todos os dedos da coeficiente de variacao zero`() {
        val resultado = resultado(fase3)

        assertEquals(mapOf(Mao.DIREITA to 0.0, Mao.ESQUERDA to 0.0), resultado.coeficienteDeVariacaoDaForca)
    }

    @Test
    fun `dedo fraco da esquerda fica na esquerda, mesmo com as maos deslocadas e invertidas`() {
        val resultado = resultado(
            fase3,
            DedoFraco(Mao.ESQUERDA, dedo = 4, fator = 0.5),
            EsquerdaAntes,
            OitavaDeslocada(Mao.DIREITA, 1),
            OitavaDeslocada(Mao.ESQUERDA, 1),
        )

        assertEquals(40.0, resultado.forcaMediaPorDedo.getValue(Mao.ESQUERDA).getValue(4))
        assertEquals(setOf(80.0), resultado.forcaMediaPorDedo.getValue(Mao.DIREITA).values.toSet())
        assertEquals(0.0, resultado.coeficienteDeVariacaoDaForca.getValue(Mao.DIREITA))
    }

    @Test
    fun `pedal e notas sem par depois de o cabo cair nao mudam o resultado`() {
        val eventos = synth.tocar(fase3, NotasErradas(setOf(6)))
        val semPar = buildList {
            add(MidiEvent.NotaDesligada(70, 0, 0, 1L)) // tecla solta sem ter sido tocada
            add(MidiEvent.Controle(64, 0, 0, 2L)) // pedal solto sem ter sido pressionado
            for ((i, evento) in eventos.withIndex()) {
                if (i == eventos.size / 2) add(MidiEvent.Controle(64, 127, 0, evento.instanteNs))
                // Algumas teclas "tocadas" ficam sem a nota solta, como quando o cabo cai.
                if (evento is MidiEvent.NotaDesligada && evento.instanteNs % 3 == 0L) continue
                add(evento)
            }
        }

        assertTrue(semPar.count { it is MidiEvent.NotaDesligada } < eventos.count { it is MidiEvent.NotaDesligada })
        assertEquals(alinhar(fase3, eventos).second, alinhar(fase3, semPar).second)
    }

    // Sincronia (fase 3): só informa, não conta para a aprovação.

    @Test
    fun `execucao perfeita das maos juntas esta toda junta`() {
        val sincronia = checkNotNull(resultado(fase3).sincronia(limitesDaFase3))

        assertEquals(ResumoDaSincronia(passosMedidos = 32, medianaMs = 3.0, fracaoJuntos = 1.0, alerta = false), sincronia)
    }

    @Test
    fun `alguns passos desencontrados nao mudam a mediana`() {
        // 8 dos 32 passos com a ME 80 ms depois da MD; os outros com 3 ms.
        val resultado = resultado(fase3, MaosDesencontradas(atrasoMs = 80, passos = (0 until 32 step 4).toSet()))

        assertEquals(ResumoDaSincronia(32, medianaMs = 3.0, fracaoJuntos = 0.75, alerta = false), resultado.sincronia(limitesDaFase3))
        assertEquals(1.0, resultado.acertoPrimeira)
    }

    @Test
    fun `maos desencontradas na maior parte dos passos dao alerta, mas aprovam`() {
        // 20 dos 32 passos com 200 ms entre as mãos.
        val resultado = resultado(fase3, MaosDesencontradas(atrasoMs = 200, passos = (0 until 20).toSet()))
        val sincronia = checkNotNull(resultado.sincronia(limitesDaFase3))

        assertEquals(ResumoDaSincronia(32, medianaMs = 200.0, fracaoJuntos = 12.0 / 32, alerta = true), sincronia)
        assertTrue(progressao.fase(3).aprova(resultado.acertoPrimeira)) // a sincronia não conta para a aprovação
    }

    @Test
    fun `limites da sincronia, com a esquerda antes da direita`() {
        fun sincronia(atrasoMs: Int) = checkNotNull(resultado(fase3, EsquerdaAntes, MaosDesencontradas(atrasoMs)).sincronia(limitesDaFase3))

        assertEquals(1.0, sincronia(50).fracaoJuntos) // até 50 ms é junto
        assertEquals(0.0, sincronia(51).fracaoJuntos)
        assertFalse(sincronia(150).alerta) // alerta só acima de 150 ms
        assertTrue(sincronia(151).alerta)
        assertEquals(151.0, sincronia(151).medianaMs)
    }

    @Test
    fun `passo com tecla errada entre os dois toques fica fora da sincronia`() {
        // Índices 10 e 11: MD e ME do 6º passo. A extra chega entre as duas.
        val resultado = resultado(fase3, MaosDesencontradas(atrasoMs = 100, passos = setOf(5)), NotaExtra(depoisDoIndice = 10, tecla = 30))

        assertEquals(31, resultado.diferencasEntreAsMaosNs.size)
        assertEquals(ResumoDaSincronia(31, medianaMs = 3.0, fracaoJuntos = 1.0, alerta = false), resultado.sincronia(limitesDaFase3))
    }

    @Test
    fun `sem o minimo de passos medidos, a sincronia nao da alerta`() {
        val passo = gerarNotas(hanon1, Trecho.PrimeiroGrupo(1), Maos.JUNTAS).first()
        fun resumo(passos: Int) = ResultadoModoEspera(
            notas = listOf(NotaAvaliada(passo, true, passo.alturaMidi, 80, 0L)),
            notasErradas = 0,
            diferencasEntreAsMaosNs = List(passos) { 200_000_000L },
        ).sincronia(limitesDaFase3)

        assertEquals(ResumoDaSincronia(15, medianaMs = 200.0, fracaoJuntos = 0.0, alerta = false), resumo(15))
        assertEquals(ResumoDaSincronia(16, medianaMs = 200.0, fracaoJuntos = 0.0, alerta = true), resumo(16))
    }

    @Test
    fun `numa mao so nao ha sincronia`() {
        assertNull(resultado(fase1).sincronia(limitesDaFase3))
    }
}
