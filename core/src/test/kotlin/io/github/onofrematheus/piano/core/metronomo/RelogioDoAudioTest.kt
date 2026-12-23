package io.github.onofrematheus.piano.core.metronomo

import io.github.onofrematheus.piano.core.metronomo.RelogioDoAudio.Registro
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.lang.management.ManagementFactory
import java.util.Random
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * O relógio do áudio com pares sintéticos: um "celular" em que o frame `f` soa em
 * `inicio + f × 10⁹ / taxa × (1 + deriva)`, com ruído e pares absurdos, como o `getTimestamp` às
 * vezes devolve.
 */
class RelogioDoAudioTest {

    private val taxa = 48_000
    private val inicio = 7_000_000_000L

    /** 50 ms de som entre um par e outro, como o motor pergunta. */
    private val passo = 2_400L

    /** O instante verdadeiro do [frame], com a [derivaPpm] do relógio do áudio e um [saltoNs] (o som falhou). */
    private fun verdade(frame: Long, derivaPpm: Double = 0.0, saltoNs: Long = 0): Long =
        inicio + saltoNs + (frame * 1e9 / taxa * (1 + derivaPpm / 1e6)).roundToLong()

    private fun assertPerto(esperado: Long, obtido: Long, toleranciaNs: Long, oQue: String = "") {
        assertTrue(abs(esperado - obtido) <= toleranciaNs, "$oQue: esperava $esperado ± $toleranciaNs, veio $obtido (diferença ${obtido - esperado})")
    }

    @Test
    fun `sem par nenhum, o relogio nao converte`() {
        val relogio = RelogioDoAudio(taxa)
        assertFalse(relogio.pronto)
        assertEquals(-1, relogio.ultimoFrameAceito)
        assertFailsWith<IllegalStateException> { relogio.instanteDoFrame(0) }
        assertEquals(-1, relogio.primeiroFrameDoSalto)
    }

    @Test
    fun `pares exatos dao o instante de cada frame`() {
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 20) assertEquals(Registro.ACEITO, relogio.registrar(i * passo, verdade(i * passo)))
        assertEquals(8, relogio.paresNaJanela)
        for (frame in listOf(0L, 12_345L, 48_000L, 100_000L)) {
            assertPerto(verdade(frame), relogio.instanteDoFrame(frame), 1, "frame $frame")
        }
        assertEquals(19 * passo, relogio.ultimoFrameAceito)
        assertEquals(0, relogio.saltos)
    }

    @Test
    fun `pares com ruido de ate 1 ms dao o instante com menos de 1 ms de erro`() {
        val aleatorio = Random(20261220)
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 200) {
            val ruido = ((aleatorio.nextDouble() * 2 - 1) * 1_000_000).roundToLong()
            assertEquals(Registro.ACEITO, relogio.registrar(i * passo, verdade(i * passo) + ruido))
            val agora = i * passo
            assertPerto(verdade(agora), relogio.instanteDoFrame(agora), 1_000_000, "par $i")
        }
    }

    @Test
    fun `um par repetido e ignorado, sem mudar nada`() {
        val relogio = RelogioDoAudio(taxa)
        relogio.registrar(0, verdade(0))
        relogio.registrar(passo, verdade(passo))
        assertEquals(Registro.REPETIDO, relogio.registrar(passo, verdade(passo)))
        assertEquals(2, relogio.paresNaJanela)
    }

    @Test
    fun `pares absurdos sao descartados e nao mudam a conversao`() {
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 10) relogio.registrar(i * passo, verdade(i * passo))
        val antes = relogio.instanteDoFrame(48_000)
        val ultimo = 9 * passo

        assertEquals(Registro.RECUSADO, relogio.registrar(-1, verdade(0)))
        assertEquals(Registro.RECUSADO, relogio.registrar(ultimo + passo, 0))
        // O frame voltou atrás.
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(ultimo - passo, verdade(ultimo + passo)))
        // O mesmo frame, mais tarde.
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(ultimo, verdade(ultimo) + 20_000_000))
        // Um par 80 ms fora da curva, sozinho.
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(ultimo + passo, verdade(ultimo + passo) + 80_000_000))
        // O instante voltou atrás.
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(ultimo + 2 * passo, verdade(ultimo) - 1_000_000))

        assertEquals(antes, relogio.instanteDoFrame(48_000))
        assertEquals(ultimo, relogio.ultimoFrameAceito)
        // O próximo par bom entra normalmente.
        assertEquals(Registro.ACEITO, relogio.registrar(ultimo + 3 * passo, verdade(ultimo + 3 * passo)))
        assertEquals(0, relogio.saltos)
    }

    @Test
    fun `dois pares fora da curva seguidos de um bom nao fazem salto`() {
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 10) relogio.registrar(i * passo, verdade(i * passo))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(10 * passo, verdade(10 * passo) + 30_000_000))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(11 * passo, verdade(11 * passo) + 30_000_000))
        assertEquals(Registro.ACEITO, relogio.registrar(12 * passo, verdade(12 * passo)))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(13 * passo, verdade(13 * passo) + 30_000_000))
        assertEquals(0, relogio.saltos)
        assertPerto(verdade(13 * passo), relogio.instanteDoFrame(13 * passo), 1)
    }

    @Test
    fun `pares fora da curva que discordam entre si nao fazem salto`() {
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 10) relogio.registrar(i * passo, verdade(i * passo))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(10 * passo, verdade(10 * passo) + 30_000_000))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(11 * passo, verdade(11 * passo) - 40_000_000))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(12 * passo, verdade(12 * passo) + 70_000_000))
        assertEquals(0, relogio.saltos)
    }

    @Test
    fun `um salto de verdade, o som falhou por 30 ms, e adotado no terceiro par`() {
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 10) relogio.registrar(i * passo, verdade(i * passo))
        val salto = 30_000_000L
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(10 * passo, verdade(10 * passo, saltoNs = salto)))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(11 * passo, verdade(11 * passo, saltoNs = salto)))
        assertPerto(verdade(11 * passo), relogio.instanteDoFrame(11 * passo), 1, "antes de adotar, o modelo antigo")
        assertEquals(-1, relogio.primeiroFrameDoSalto)
        assertEquals(Registro.SALTO_ADOTADO, relogio.registrar(12 * passo, verdade(12 * passo, saltoNs = salto)))
        assertEquals(1, relogio.saltos)
        assertEquals(3, relogio.paresNaJanela)
        assertEquals(12 * passo, relogio.ultimoFrameAceito)
        // Entre o último par bom (9 × passo) e o primeiro do salto, não se sabe de que lado o som estava.
        assertEquals(10 * passo, relogio.primeiroFrameDoSalto)
        assertPerto(verdade(13 * passo, saltoNs = salto), relogio.instanteDoFrame(13 * passo), 1, "depois do salto")
        assertEquals(Registro.ACEITO, relogio.registrar(13 * passo, verdade(13 * passo, saltoNs = salto)))
    }

    @Test
    fun `um primeiro par ruim e corrigido pelos tres seguintes`() {
        val relogio = RelogioDoAudio(taxa)
        assertEquals(Registro.ACEITO, relogio.registrar(0, verdade(0) + 80_000_000))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(passo, verdade(passo)))
        assertEquals(Registro.FORA_DA_CURVA, relogio.registrar(2 * passo, verdade(2 * passo)))
        assertEquals(Registro.SALTO_ADOTADO, relogio.registrar(3 * passo, verdade(3 * passo)))
        assertPerto(verdade(4 * passo), relogio.instanteDoFrame(4 * passo), 1)
    }

    @Test
    fun `um primeiro par com o frame muito adiante nao trava o relogio`() {
        val relogio = RelogioDoAudio(taxa)
        relogio.registrar(10_000_000, verdade(0))
        for (i in 1L..3) relogio.registrar(i * passo, verdade(i * passo))
        assertEquals(1, relogio.saltos)
        assertEquals(3 * passo, relogio.ultimoFrameAceito)
        assertPerto(verdade(4 * passo), relogio.instanteDoFrame(4 * passo), 1)
    }

    @Test
    fun `deriva de 100 ppm entre o audio e o sistema, por 10 minutos, fica abaixo de 1 ms`() {
        val relogio = RelogioDoAudio(taxa)
        val aleatorio = Random(108)
        val pares = 10 * 60 * 20L // 10 minutos, um par a cada 50 ms
        var piorNs = 0L
        for (i in 0L until pares) {
            val frame = i * passo
            val ruido = ((aleatorio.nextDouble() * 2 - 1) * 500_000).roundToLong()
            relogio.registrar(frame, verdade(frame, derivaPpm = 100.0) + ruido)
            // O clique que está soando agora, convertido com o modelo de agora.
            piorNs = maxOf(piorNs, abs(relogio.instanteDoFrame(frame) - verdade(frame, derivaPpm = 100.0)))
        }
        assertEquals(0, relogio.saltos)
        assertTrue(piorNs < 1_000_000, "pior erro: $piorNs ns")
        // A deriva total, sem acompanhar: 60 ms em 10 minutos.
        val total = verdade(pares * passo, derivaPpm = 100.0) - verdade(pares * passo)
        assertTrue(total > 59_000_000, "deriva total: $total")
    }

    @Test
    fun `registrar e converter nao alocam`() {
        val memoria = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        assumeTrue(
            memoria != null && memoria.isThreadAllocatedMemorySupported && memoria.isThreadAllocatedMemoryEnabled,
            "esta JVM não mede a memória alocada por thread",
        )
        memoria!!
        val relogio = RelogioDoAudio(taxa)
        for (i in 0L until 10) relogio.registrar(i * passo, verdade(i * passo))
        val thread = Thread.currentThread().id
        val antes = memoria.getThreadAllocatedBytes(thread)
        var soma = 0L
        for (i in 10L until 100_010) {
            val frame = i * passo
            // Um par fora da curva a cada 10, para passar também por esse caminho.
            relogio.registrar(frame, verdade(frame) + if (i % 10 == 0L) 50_000_000 else 0)
            soma += relogio.instanteDoFrame(frame)
        }
        val alocados = memoria.getThreadAllocatedBytes(thread) - antes
        assertTrue(soma != 0L)
        assertTrue(alocados < 100_000, "o relógio alocou $alocados bytes em 100 mil pares")
    }
}
