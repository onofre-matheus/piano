package io.github.onofrematheus.piano.core.metronomo

import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.lang.management.ManagementFactory
import java.util.Random
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * O motor do metrônomo contra um `AudioTrack` simulado: o laço do `:app` (preencher, escrever,
 * perguntar o timestamp), com um buffer de [buffer] frames e um celular em que o frame `f` soa em
 * `inicio + atraso + f × 10⁹ / taxa`, com ruído.
 */
class MotorDoMetronomoTest {

    private val taxa = 48_000
    private val grade = GradeDoMetronomo(bpm = 60, temposPorCompasso = 2, compassosDeContagem = 1, temposAvaliados = 8)
    private val inicio = 3_000_000_000L
    private val atrasoDoCelular = 37_000_000L

    /** 4 blocos de 192 frames: o som escrito vai à frente do que soa. */
    private val bloco = 192
    private val buffer = 4 * bloco

    private fun soa(frame: Long): Long = inicio + atrasoDoCelular + (frame * 1e9 / taxa).roundToLong()

    /** Roda o laço até o motor terminar; devolve o som inteiro e as fases, uma por bloco. */
    private fun tocar(motor: MotorDoMetronomo, comTimestamp: Boolean = true, ruidoNs: Long = 500_000): Pair<ShortArray, List<FaseDoMetronomo>> {
        val aleatorio = Random(60)
        val som = ArrayList<Short>()
        val fases = mutableListOf<FaseDoMetronomo>()
        val blocoDeSom = ShortArray(bloco)
        var voltas = 0
        while (!motor.terminou) {
            motor.preencher(blocoDeSom, bloco)
            blocoDeSom.forEach { som += it }
            // O que está soando agora: o que foi escrito, menos o que ainda está no buffer.
            val soando = motor.proximoFrame - buffer
            if (motor.querTimestamp() && comTimestamp && soando >= 0) {
                val ruido = ((aleatorio.nextDouble() * 2 - 1) * ruidoNs).roundToLong()
                motor.registrarTimestamp(soando, soa(soando) + ruido)
            }
            fases += motor.fase
            check(++voltas < 100_000) { "o motor não terminou" }
        }
        return som.toShortArray() to fases
    }

    @Test
    fun `cada clique ganha o instante em que soou, a menos de 1 ms`() {
        val motor = MotorDoMetronomo(grade, taxa)
        tocar(motor)
        assertEquals(10, motor.confirmados)
        assertEquals(10, motor.cliquesComInstante)
        val instantes = motor.instantesDosCliques()
        for (k in 0 until 10) {
            val instante = checkNotNull(instantes[k]) { "clique $k sem instante" }
            val erro = abs(instante - soa(motor.frameDoClique(k)))
            assertTrue(erro < 1_000_000, "clique $k: erro de $erro ns")
        }
        // Um segundo entre cliques, a 60 BPM.
        assertEquals(1_000_000_000.0, (instantes[9]!! - instantes[0]!!) / 9.0, 1_000_000.0)
        val fim = motor.terminou(SaidaDeAudio.ALTO_FALANTE, saidaNoInicio = SaidaDeAudio.ALTO_FALANTE)
        assertEquals(instantes, fim.instantesNs)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, fim.saida)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, fim.saidaNoInicio)
        assertEquals(0, fim.saltosDoRelogio)
        assertNull(motor.terminou(SaidaDeAudio.BLUETOOTH).saidaNoInicio)
    }

    @Test
    fun `o primeiro clique vem depois de meio segundo de silencio, e o fim, meio intervalo depois do ultimo`() {
        val motor = MotorDoMetronomo(grade, taxa)
        assertEquals(24_000L, motor.frameDoClique(0))
        assertEquals(24_000L + 9 * 48_000, motor.frameDoClique(9))
        assertEquals(motor.frameDoClique(9) + 24_000, motor.frameDoFim)
    }

    @Test
    fun `a fase muda so duas vezes, no ultimo clique da contagem e no fim`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val (_, fases) = tocar(motor)
        val mudancas = fases.zipWithNext().count { (a, b) -> a != b }
        assertEquals(2, mudancas)
        assertEquals(FaseDoMetronomo.CONTAGEM, fases.first())
        assertEquals(FaseDoMetronomo.FIM, fases.last())
        // A troca para "toque junto" vem no bloco do último clique da contagem (o clique 1), um tempo
        // antes do primeiro para tocar: dá tempo de ler.
        val primeiraAvaliada = fases.indexOf(FaseDoMetronomo.AVALIADOS)
        assertEquals(motor.frameDoClique(1) / bloco, primeiraAvaliada.toLong())
    }

    @Test
    fun `com dois compassos de contagem, a troca vem no quarto clique`() {
        val motor = MotorDoMetronomo(GradeDoMetronomo(bpm = 60, temposPorCompasso = 2, compassosDeContagem = 2, temposAvaliados = 12), taxa)
        val (_, fases) = tocar(motor)
        assertEquals(motor.frameDoClique(3) / bloco, fases.indexOf(FaseDoMetronomo.AVALIADOS).toLong())
    }

    @Test
    fun `sem contagem, a troca vem no primeiro clique`() {
        val motor = MotorDoMetronomo(GradeDoMetronomo(bpm = 60, temposPorCompasso = 2, compassosDeContagem = 0, temposAvaliados = 4), taxa)
        val (_, fases) = tocar(motor)
        assertEquals(motor.frameDoClique(0) / bloco, fases.indexOf(FaseDoMetronomo.AVALIADOS).toLong())
    }

    @Test
    fun `o som tem cada clique no frame certo, com o acento no primeiro tempo`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val (som, _) = tocar(motor)
        val clique = SomDoClique(taxa)
        for (k in 0 until 10) {
            val comeco = motor.frameDoClique(k).toInt()
            val esperado = if (k % 2 == 0) clique.acento else clique.comum
            assertEquals(0, som[comeco - 1].toInt(), "silêncio logo antes do clique $k")
            assertEquals(esperado.toList(), som.copyOfRange(comeco, comeco + clique.comprimento).toList(), "clique $k")
            assertEquals(0, som[comeco + clique.comprimento].toInt(), "silêncio logo depois do clique $k")
        }
        // Fora dos cliques, só silêncio.
        val nosCliques = (0 until 10).sumOf { k -> (0 until clique.comprimento).count { som[motor.frameDoClique(k).toInt() + it].toInt() != 0 } }
        assertEquals(nosCliques, som.count { it.toInt() != 0 })
    }

    @Test
    fun `o clique comeca forte e logo, e o acento e mais agudo e mais forte`() {
        val clique = SomDoClique(48_000)
        assertEquals(1_200, clique.comprimento)
        val picoDoAcento = clique.acento.maxOf { abs(it.toInt()) }
        val picoDoComum = clique.comum.maxOf { abs(it.toInt()) }
        // 65% contra 50% do volume máximo: o acento se destaca sem assustar.
        assertTrue(picoDoAcento > picoDoComum * 1.25, "acento $picoDoAcento, comum $picoDoComum")
        assertTrue(picoDoAcento < Short.MAX_VALUE * 0.66, "acento $picoDoAcento")
        assertTrue(picoDoAcento < Short.MAX_VALUE, "o acento não satura")
        // O pico vem no primeiro milissegundo (48 frames): o ouvido marca o tempo no começo do clique.
        val ondeEstaOPico = clique.acento.indices.maxBy { abs(clique.acento[it].toInt()) }
        assertTrue(ondeEstaOPico < 48, "pico no frame $ondeEstaOPico")
        // E some até o fim: o último milissegundo fica abaixo de 1% do volume máximo.
        assertTrue(clique.acento.takeLast(48).all { abs(it.toInt()) < Short.MAX_VALUE / 100 })
        // Mais agudo: o acento cruza o zero mais vezes no mesmo tempo.
        fun cruzamentos(som: ShortArray) = som.toList().zipWithNext().count { (a, b) -> (a < 0) != (b < 0) }
        assertTrue(cruzamentos(clique.acento) > cruzamentos(clique.comum))
    }

    @Test
    fun `o tamanho do bloco nao muda o som`() {
        val porBloco = MotorDoMetronomo(grade, taxa).let { motor -> tocarSemRelogio(motor, intArrayOf(192)) }
        val irregular = MotorDoMetronomo(grade, taxa).let { motor -> tocarSemRelogio(motor, intArrayOf(1, 1_000, 37, 4_096, 7)) }
        assertEquals(porBloco.size, irregular.size)
        assertTrue(porBloco.contentEquals(irregular))
    }

    /** Preenche até o fim do clique 9, com blocos dos [tamanhos], em rodízio. */
    private fun tocarSemRelogio(motor: MotorDoMetronomo, tamanhos: IntArray): ShortArray {
        val fim = (motor.frameDoClique(9) + 2_000).toInt()
        val som = ShortArray(fim)
        val bloco = ShortArray(tamanhos.max())
        var i = 0
        while (motor.proximoFrame < fim) {
            val n = minOf(tamanhos[i++ % tamanhos.size].toLong(), fim - motor.proximoFrame).toInt()
            val de = motor.proximoFrame.toInt()
            motor.preencher(bloco, n)
            bloco.copyInto(som, de, 0, n)
        }
        return som
    }

    @Test
    fun `sem timestamps, o motor termina 2 s depois do fim e os cliques ficam sem instante`() {
        val motor = MotorDoMetronomo(grade, taxa)
        tocar(motor, comTimestamp = false)
        assertTrue(motor.proximoFrame >= motor.frameDoFim + 2 * taxa)
        assertTrue(motor.proximoFrame < motor.frameDoFim + 2 * taxa + bloco)
        assertEquals(List(10) { null }, motor.instantesDosCliques())
    }

    @Test
    fun `pergunta o timestamp a cada bloco ate ter dois pares, depois a cada 50 ms`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val blocoDeSom = ShortArray(bloco)
        var perguntas = 0
        // Sem par nenhum: pergunta a cada bloco.
        repeat(10) {
            motor.preencher(blocoDeSom, bloco)
            if (motor.querTimestamp()) perguntas++
        }
        assertEquals(10, perguntas)
        motor.registrarTimestamp(0, soa(0))
        motor.preencher(blocoDeSom, bloco)
        assertTrue(motor.querTimestamp())
        motor.registrarTimestamp(bloco.toLong(), soa(bloco.toLong()))
        // Com dois pares: só depois de 50 ms (2400 frames, 12,5 blocos) de som escrito.
        perguntas = 0
        repeat(26) {
            motor.preencher(blocoDeSom, bloco)
            if (motor.querTimestamp()) perguntas++
        }
        assertEquals(2, perguntas)
    }

    @Test
    fun `um par com o frame ainda nao escrito e recusado, e nao confirma nem termina nada`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val blocoDeSom = ShortArray(bloco)
        motor.preencher(blocoDeSom, bloco)
        // O primeiro par diz que o frame 10 milhões (mais de 3 minutos à frente) já está soando.
        assertEquals(RelogioDoAudio.Registro.RECUSADO, motor.registrarTimestamp(10_000_000, soa(0)))
        assertFalse(motor.terminou)
        assertEquals(FaseDoMetronomo.CONTAGEM, motor.fase)
        assertEquals(0, motor.confirmados)
        // Coerente com o resto, mas à frente do que foi escrito: recusado também.
        repeat(20) { motor.preencher(blocoDeSom, bloco) }
        for (i in 0 until 5) motor.registrarTimestamp(i * 100L, soa(i * 100L))
        val adiante = motor.proximoFrame + 200_000
        assertEquals(RelogioDoAudio.Registro.RECUSADO, motor.registrarTimestamp(adiante, soa(adiante)))
        assertEquals(0, motor.confirmados)
        assertFalse(motor.terminou)
        // O frame que acabou de ser escrito ainda vale (é o limite).
        assertEquals(RelogioDoAudio.Registro.ACEITO, motor.registrarTimestamp(motor.proximoFrame, soa(motor.proximoFrame)))
        // E o resto da calibração corre normal.
        tocar(motor)
        val instantes = motor.instantesDosCliques()
        for (k in 0 until 10) assertTrue(abs(instantes[k]!! - soa(motor.frameDoClique(k))) < 1_000_000, "clique $k")
    }

    @Test
    fun `com um par so, nenhum clique e confirmado, e o segundo par concordante confirma`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val blocoDeSom = ShortArray(bloco)
        while (motor.proximoFrame < motor.frameDoClique(0) + 2_000) motor.preencher(blocoDeSom, bloco)
        val depoisDoClique = motor.frameDoClique(0) + 1_000
        motor.registrarTimestamp(depoisDoClique, soa(depoisDoClique))
        assertEquals(0, motor.confirmados)
        assertEquals(0, motor.cliquesComInstante)
        motor.registrarTimestamp(depoisDoClique + 500, soa(depoisDoClique + 500))
        assertEquals(1, motor.confirmados)
        assertEquals(1, motor.cliquesComInstante)
    }

    @Test
    fun `timestamps so depois de 0,6 s e o primeiro par 1,5 s errado nao estragam a medicao`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val blocoDeSom = ShortArray(bloco)
        var primeiro = true
        while (!motor.terminou) {
            motor.preencher(blocoDeSom, bloco)
            val soando = motor.proximoFrame - buffer
            // O celular só começa a responder depois de 0,6 s (frame 28 800), já depois do clique 0.
            if (motor.querTimestamp() && soando >= 28_800) {
                val erro = if (primeiro) 1_500_000_000L else 0L
                primeiro = false
                motor.registrarTimestamp(soando, soa(soando) + erro)
            }
        }
        assertEquals(1, motor.terminou(SaidaDeAudio.ALTO_FALANTE).saltosDoRelogio)
        val instantes = motor.instantesDosCliques()
        // O clique 0 só tinha o par errado para dizer quando soou: fica sem instante.
        assertNull(instantes[0])
        for (k in 1 until 10) {
            val erro = abs(instantes[k]!! - soa(motor.frameDoClique(k)))
            assertTrue(erro < 1_000_000, "clique $k: erro de $erro ns")
        }
        assertEquals(9, motor.cliquesComInstante)
        assertTrue(instantes.filterNotNull().zipWithNext().all { (antes, depois) -> depois > antes }, "os instantes avançam")
        // A medição monta sem erro.
        MedicaoDaCalibracao(60, 2, 2, instantes, emptyList())
    }

    @Test
    fun `um tropeco 5 ms depois de um clique deixa esse clique sem instante, e nenhum com erro`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val blocoDeSom = ShortArray(bloco)
        val tropeco = 30_000_000L
        // O clique 5 soou no tempo certo; 5 ms (240 frames) depois, o som tropeça 30 ms.
        val depois = motor.frameDoClique(5) + 240
        fun soaComTropeco(frame: Long) = soa(frame) + if (frame >= depois) tropeco else 0
        val framesDosPares = mutableListOf<Long>()
        while (!motor.terminou) {
            motor.preencher(blocoDeSom, bloco)
            val soando = motor.proximoFrame - buffer
            if (motor.querTimestamp() && soando >= 0) {
                motor.registrarTimestamp(soando, soaComTropeco(soando))
                framesDosPares += soando
            }
        }
        // O cenário: nenhum par entre o clique 5 e o tropeço (o clique soou entre o último par bom e o salto).
        val entreOCliqueEOTropeco = framesDosPares.filter { it >= motor.frameDoClique(5) && it < depois }
        assertEquals(emptyList(), entreOCliqueEOTropeco, "pares entre o clique 5 e o tropeço")
        assertTrue(framesDosPares.any { it < motor.frameDoClique(5) } && framesDosPares.any { it >= depois })
        assertEquals(1, motor.terminou(SaidaDeAudio.ALTO_FALANTE).saltosDoRelogio)
        val instantes = motor.instantesDosCliques()
        assertNull(instantes[5], "não se sabe de que lado do tropeço o clique 5 soou")
        for (k in (0 until 10) - 5) {
            val erro = abs(instantes[k]!! - soaComTropeco(motor.frameDoClique(k)))
            assertTrue(erro < 1_000_000, "clique $k: erro de $erro ns")
        }
        assertEquals(10, motor.confirmados)
        assertEquals(9, motor.cliquesComInstante)
    }

    @Test
    fun `um tropeco do som de 30 ms e medido nos cliques seguintes`() {
        val motor = MotorDoMetronomo(grade, taxa)
        val blocoDeSom = ShortArray(bloco)
        val tropeco = 30_000_000L
        // Depois do clique 5, o som tropeça: tudo o que vem depois soa 30 ms mais tarde.
        val depois = motor.frameDoClique(5) + 4_800
        fun soaComTropeco(frame: Long) = soa(frame) + if (frame >= depois) tropeco else 0
        while (!motor.terminou) {
            motor.preencher(blocoDeSom, bloco)
            val soando = motor.proximoFrame - buffer
            if (motor.querTimestamp() && soando >= 0) motor.registrarTimestamp(soando, soaComTropeco(soando))
        }
        assertEquals(1, motor.terminou(SaidaDeAudio.ALTO_FALANTE).saltosDoRelogio)
        val instantes = motor.instantesDosCliques()
        for (k in 0 until 10) {
            val erro = abs(instantes[k]!! - soaComTropeco(motor.frameDoClique(k)))
            assertTrue(erro < 1_000_000, "clique $k: erro de $erro ns")
        }
        assertNotEquals(instantes[6]!! - instantes[5]!!, instantes[5]!! - instantes[4]!!)
    }

    @Test
    fun `o laco do audio nao aloca`() {
        val memoria = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        assumeTrue(
            memoria != null && memoria.isThreadAllocatedMemorySupported && memoria.isThreadAllocatedMemoryEnabled,
            "esta JVM não mede a memória alocada por thread",
        )
        memoria!!
        val longa = GradeDoMetronomo(bpm = 108, temposPorCompasso = 2, compassosDeContagem = 1, temposAvaliados = 1_080)
        val motor = MotorDoMetronomo(longa, taxa)
        val blocoDeSom = ShortArray(bloco)
        val thread = Thread.currentThread().id
        val antes = memoria.getThreadAllocatedBytes(thread)
        var fases = 0
        while (!motor.terminou) {
            motor.preencher(blocoDeSom, bloco)
            val soando = motor.proximoFrame - buffer
            if (motor.querTimestamp() && soando >= 0) motor.registrarTimestamp(soando, soa(soando))
            if (motor.fase == FaseDoMetronomo.AVALIADOS) fases++
        }
        val alocados = memoria.getThreadAllocatedBytes(thread) - antes
        assertTrue(fases > 0)
        assertEquals(longa.totalDeTempos, motor.confirmados)
        // 10 minutos de som (cerca de 150 mil blocos) sem alocar.
        assertTrue(alocados < 100_000, "o laço alocou $alocados bytes")
    }
}
