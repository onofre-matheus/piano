package io.github.onofrematheus.piano.core.metronomo

/**
 * Liga os frames do som ao relógio dos eventos MIDI (`System.nanoTime()`), a partir dos pares
 * (frame, instante) que o `AudioTrack.getTimestamp` informa: o frame que estava soando naquele
 * instante (docs/decisoes/0008-metronomo-e-calibracao.md, §3).
 *
 * Modelo: `instante = deslocamento + frame × 10⁹ / taxa`. A inclinação é a [taxa] nominal; o
 * deslocamento é a **mediana** dos deslocamentos dos últimos [JANELA] pares aceitos. A janela é
 * recente, então a diferença entre o relógio do áudio e o do sistema (algumas dezenas de ppm) é
 * acompanhada.
 *
 * - Um par com frame ou instante negativo, ou instante zero, é recusado. Um par idêntico ao anterior
 *   (o Android repete o par quando é perguntado mais depressa do que atualiza) é ignorado.
 * - Um par que não avança em relação ao último aceito, ou que fica a mais de [TOLERANCIA_NS] do modelo,
 *   fica **fora da curva** e não muda nada. Se [PARES_PARA_SALTO] seguidos estão fora da curva mas
 *   concordam entre si (avançando e a menos de [TOLERANCIA_NS] uns dos outros), é um salto de
 *   verdade (o som falhou por um instante, a saída mudou): a janela recomeça com eles e o salto é
 *   contado em [saltos]; [primeiroFrameDoSalto] diz desde quando o modelo novo vale com certeza. Um
 *   par aceito descarta os que estavam fora da curva.
 * - O primeiro par entra na janela sem nada com que comparar: por isso quem usa o modelo espera
 *   [paresNaJanela] chegar a 2 (dois pares concordantes) antes de confiar nele.
 *
 * Não aloca depois de criado: [registrar] roda no laço do áudio. Não é seguro entre threads: só a
 * thread do áudio o usa.
 */
class RelogioDoAudio(val taxa: Int) {

    init {
        require(taxa in GradeDoMetronomo.TAXA_MINIMA..GradeDoMetronomo.TAXA_MAXIMA) { "taxa de amostragem inválida: $taxa" }
    }

    /** O resultado de [registrar]. */
    enum class Registro { ACEITO, SALTO_ADOTADO, REPETIDO, FORA_DA_CURVA, RECUSADO }

    private val deslocamentos = LongArray(JANELA)
    private var naJanela = 0
    private var proximaPosicao = 0
    private val ordenados = LongArray(JANELA)
    private var deslocamento = 0L

    private var ultimoInstanteAceito = Long.MIN_VALUE

    /** O frame do último par aceito no modelo; −1 antes do primeiro. */
    var ultimoFrameAceito: Long = -1
        private set

    private val framesSuspeitos = LongArray(PARES_PARA_SALTO)
    private val instantesSuspeitos = LongArray(PARES_PARA_SALTO)
    private var suspeitos = 0

    /** Quantos saltos de verdade foram adotados (diagnóstico: o som falhou ou a saída mudou). */
    var saltos: Int = 0
        private set

    /**
     * O frame do primeiro par do último salto adotado (−1 antes do primeiro salto). Entre o último par
     * aceito antes do salto e este frame, não se sabe de que lado do salto o som estava.
     */
    var primeiroFrameDoSalto: Long = -1
        private set

    /** Já há um modelo: [instanteDoFrame] pode ser usado. */
    val pronto: Boolean get() = naJanela > 0

    /** Quantos pares formam o modelo agora (de 0 a [JANELA]). */
    val paresNaJanela: Int get() = naJanela

    /** Entrega um par do `getTimestamp`: o [frame] que soava no [instanteNs] (domínio de `System.nanoTime()`). */
    fun registrar(frame: Long, instanteNs: Long): Registro {
        if (frame < 0 || instanteNs <= 0) return Registro.RECUSADO
        if (!pronto) {
            aceitar(frame, instanteNs)
            return Registro.ACEITO
        }
        if (frame == ultimoFrameAceito && instanteNs == ultimoInstanteAceito) return Registro.REPETIDO
        if (suspeitos > 0 && frame == framesSuspeitos[suspeitos - 1] && instanteNs == instantesSuspeitos[suspeitos - 1]) {
            return Registro.REPETIDO
        }
        val doPar = instanteNs - nsDoFrame(frame)
        val avanca = frame > ultimoFrameAceito && instanteNs > ultimoInstanteAceito
        if (avanca && distancia(doPar, deslocamento) <= TOLERANCIA_NS) {
            suspeitos = 0
            aceitar(frame, instanteNs)
            return Registro.ACEITO
        }
        return if (suspeito(frame, instanteNs, doPar)) Registro.SALTO_ADOTADO else Registro.FORA_DA_CURVA
    }

    /** O instante (domínio de `System.nanoTime()`) em que o [frame] soou ou vai soar, pelo modelo de agora. */
    fun instanteDoFrame(frame: Long): Long {
        check(pronto) { "o relógio do áudio ainda não recebeu nenhum par" }
        return deslocamento + nsDoFrame(frame)
    }

    private fun nsDoFrame(frame: Long): Long = frame * NS_POR_SEGUNDO / taxa

    private fun aceitar(frame: Long, instanteNs: Long) {
        deslocamentos[proximaPosicao] = instanteNs - nsDoFrame(frame)
        proximaPosicao = (proximaPosicao + 1) % JANELA
        if (naJanela < JANELA) naJanela++
        ultimoFrameAceito = frame
        ultimoInstanteAceito = instanteNs
        deslocamento = mediana()
    }

    /** Guarda o par fora da curva; se for o [PARES_PARA_SALTO]º seguido e concordante, recomeça a janela com eles. */
    private fun suspeito(frame: Long, instanteNs: Long, doPar: Long): Boolean {
        if (suspeitos > 0) {
            val anterior = suspeitos - 1
            val concorda = frame > framesSuspeitos[anterior] && instanteNs > instantesSuspeitos[anterior] &&
                distancia(doPar, instantesSuspeitos[0] - nsDoFrame(framesSuspeitos[0])) <= TOLERANCIA_NS
            if (!concorda) suspeitos = 0
        }
        framesSuspeitos[suspeitos] = frame
        instantesSuspeitos[suspeitos] = instanteNs
        suspeitos++
        if (suspeitos < PARES_PARA_SALTO) return false
        naJanela = 0
        proximaPosicao = 0
        for (i in 0 until PARES_PARA_SALTO) aceitar(framesSuspeitos[i], instantesSuspeitos[i])
        primeiroFrameDoSalto = framesSuspeitos[0]
        suspeitos = 0
        saltos++
        return true
    }

    /** A mediana da janela, sem alocar (ordenação por inserção numa cópia; a janela é pequena). */
    private fun mediana(): Long {
        for (i in 0 until naJanela) {
            val valor = deslocamentos[i]
            var j = i - 1
            while (j >= 0 && ordenados[j] > valor) {
                ordenados[j + 1] = ordenados[j]
                j--
            }
            ordenados[j + 1] = valor
        }
        val meio = naJanela / 2
        return if (naJanela % 2 == 1) ordenados[meio] else mediaSemEstouro(ordenados[meio - 1], ordenados[meio])
    }

    companion object {
        /** Quantos pares recentes formam o modelo (cerca de 0,4 s, perguntando a cada 50 ms). */
        const val JANELA = 8

        /** Quanto um par pode se afastar do modelo e ainda entrar nele. */
        const val TOLERANCIA_NS = 5_000_000L

        /** Quantos pares seguidos e concordantes, fora da curva, fazem um salto de verdade. */
        const val PARES_PARA_SALTO = 3

        private const val NS_POR_SEGUNDO = 1_000_000_000L

        private fun distancia(a: Long, b: Long): Long = if (a >= b) a - b else b - a

        private fun mediaSemEstouro(a: Long, b: Long): Long = a / 2 + b / 2 + (a % 2 + b % 2) / 2
    }
}
