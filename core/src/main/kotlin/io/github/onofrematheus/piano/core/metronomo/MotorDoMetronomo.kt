package io.github.onofrematheus.piano.core.metronomo

import kotlin.math.max
import kotlin.math.min

/** Em que parte da grade o metrônomo está, para a tela (que só muda de texto nessas passagens). */
enum class FaseDoMetronomo {
    /** Do Começar até o primeiro tempo avaliado (a contagem). */
    CONTAGEM,

    /** Os tempos avaliados. */
    AVALIADOS,

    /** Acabou: o último clique e o meio intervalo depois dele já soaram (ou o relógio não respondeu a tempo). */
    FIM,
}

/** Por onde o som saiu, pelo que o Android informa. O [codigo] é o que se guarda no banco. */
enum class SaidaDeAudio(val codigo: String) {
    ALTO_FALANTE("alto_falante"),
    FONE_COM_FIO("fone_com_fio"),
    BLUETOOTH("bluetooth"),

    /** Uma placa de som USB: pode ser o próprio piano. */
    USB("usb"),
    OUTRA("outra"),
    DESCONHECIDA("desconhecida"),
    ;

    companion object {
        fun doCodigo(codigo: String): SaidaDeAudio =
            entries.firstOrNull { it.codigo == codigo } ?: throw IllegalArgumentException("saída de áudio desconhecida: \"$codigo\"")
    }
}

/** O que uma sessão do metrônomo informa ao resto do app. */
sealed interface EstadoDoMetronomo {
    data object Contagem : EstadoDoMetronomo

    data object Avaliados : EstadoDoMetronomo

    /**
     * Acabou. [instantesNs]: o instante (domínio de `System.nanoTime()`) em que cada clique da grade
     * soou, na ordem da grade, ou `null` se o celular não informou. [saltosDoRelogio]: diagnóstico
     * ([RelogioDoAudio.saltos]).
     */
    data class Terminou(val instantesNs: List<Long?>, val saida: SaidaDeAudio, val saltosDoRelogio: Int) : EstadoDoMetronomo

    /** Não foi possível tocar o som (o Android recusou criar ou tocar o áudio). */
    data object Falhou : EstadoDoMetronomo
}

/**
 * O metrônomo sem o Android (docs/decisoes/0008-metronomo-e-calibracao.md, §1 a §4): gera os blocos
 * de som da [grade] a [taxa] frames por segundo, decide quando perguntar o timestamp ao `AudioTrack`,
 * passa os pares ao [RelogioDoAudio] e guarda o instante de cada clique quando ele soa.
 *
 * O laço do áudio, no `:app`, faz só isto, até [terminou]:
 * ```
 * motor.preencher(bloco, n); audioTrack.write(bloco, 0, n)
 * if (motor.querTimestamp() && audioTrack.getTimestamp(ts)) motor.registrarTimestamp(ts.framePosition, ts.nanoTime)
 * ```
 * Nada disso aloca (um teste mede). O frame 0 é o primeiro frame escrito; o primeiro clique vem
 * depois de [SILENCIO_ANTES_S] de silêncio. Depois do último clique, mais meio intervalo, para a
 * tecla desse clique chegar. Só a thread do áudio usa o motor; [instantesDosCliques] é para depois.
 */
class MotorDoMetronomo(val grade: GradeDoMetronomo, val taxa: Int) {

    private val som = SomDoClique(taxa)
    private val relogio = RelogioDoAudio(taxa)
    private val total = grade.totalDeTempos

    /** O frame em que começa cada clique, desde o primeiro frame escrito. */
    private val framesDosCliques = LongArray(total) { (SILENCIO_ANTES_S * taxa).toLong() + grade.frameDoTempo(it, taxa) }

    /** O último frame que interessa: meio intervalo depois do último clique (e nunca antes de ele acabar de soar). */
    val frameDoFim: Long = framesDosCliques[total - 1] + max(som.comprimento.toLong(), grade.intervaloNs * taxa / NS_POR_SEGUNDO / 2)

    private val instantes = LongArray(total)

    /** Quantos cliques, em ordem, já têm o instante em que soaram. */
    var confirmados: Int = 0
        private set

    /** O primeiro frame do próximo bloco (quantos frames já foram preenchidos). */
    var proximoFrame: Long = 0
        private set

    private var primeiroAtivo = 0
    private var framesNaUltimaPergunta = Long.MIN_VALUE / 2
    private val framesEntrePerguntas = taxa * INTERVALO_ENTRE_PERGUNTAS_MS / 1000L

    /** Os saltos do relógio (diagnóstico). */
    val saltosDoRelogio: Int get() = relogio.saltos

    /**
     * Acabou: o relógio confirmou que o [frameDoFim] soou ou, se os timestamps não vierem, já se
     * escreveram [ESPERA_MAXIMA_PELO_RELOGIO_S] de silêncio depois dele.
     */
    val terminou: Boolean
        get() = relogio.ultimoFrameAceito >= frameDoFim || proximoFrame >= frameDoFim + (ESPERA_MAXIMA_PELO_RELOGIO_S * taxa).toLong()

    /**
     * A parte da grade em que o som está, pelos frames já escritos: muda um pouco antes de o clique
     * soar (o tamanho do buffer), o que basta para um texto, e funciona mesmo sem timestamps.
     */
    val fase: FaseDoMetronomo
        get() = when {
            terminou -> FaseDoMetronomo.FIM
            proximoFrame > framesDosCliques[grade.primeiroTempoAvaliado] -> FaseDoMetronomo.AVALIADOS
            else -> FaseDoMetronomo.CONTAGEM
        }

    /** O frame em que começa o clique do tempo [indice] (desde o primeiro frame escrito). */
    fun frameDoClique(indice: Int): Long = framesDosCliques[indice]

    /**
     * Preenche `destino[0 until quantos]` com os próximos frames: silêncio e os cliques que caem
     * neles (somados, sem passar do máximo). Não aloca.
     */
    fun preencher(destino: ShortArray, quantos: Int) {
        require(quantos in 0..destino.size) { "quantos fora de 0 a ${destino.size}: $quantos" }
        destino.fill(0, 0, quantos)
        val inicio = proximoFrame
        val fim = inicio + quantos
        var k = primeiroAtivo
        while (k < total && framesDosCliques[k] < fim) {
            val comeco = framesDosCliques[k]
            val amostras = if (grade.acentuado(k)) som.acento else som.comum
            val de = (max(inicio, comeco) - inicio).toInt()
            val ate = (min(fim, comeco + amostras.size) - inicio).toInt()
            val desloc = (inicio - comeco).toInt()
            for (i in de until ate) {
                val soma = destino[i] + amostras[i + desloc]
                destino[i] = soma.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            k++
        }
        while (primeiroAtivo < total && framesDosCliques[primeiroAtivo] + som.comprimento <= fim) primeiroAtivo++
        proximoFrame = fim
    }

    /**
     * Se é hora de perguntar o timestamp: a cada bloco até o relógio ter dois pares, depois a cada
     * [INTERVALO_ENTRE_PERGUNTAS_MS] de som escrito. Responder `true` conta como pergunta feita.
     */
    fun querTimestamp(): Boolean {
        if (relogio.paresNaJanela >= 2 && proximoFrame - framesNaUltimaPergunta < framesEntrePerguntas) return false
        framesNaUltimaPergunta = proximoFrame
        return true
    }

    /** Um par do `getTimestamp`: o [frame] que soava no [instanteNs]. Confirma os cliques que já soaram. Não aloca. */
    fun registrarTimestamp(frame: Long, instanteNs: Long): RelogioDoAudio.Registro {
        val registro = relogio.registrar(frame, instanteNs)
        if (registro == RelogioDoAudio.Registro.ACEITO || registro == RelogioDoAudio.Registro.SALTO_ADOTADO) {
            while (confirmados < total && relogio.ultimoFrameAceito >= framesDosCliques[confirmados]) {
                instantes[confirmados] = relogio.instanteDoFrame(framesDosCliques[confirmados])
                confirmados++
            }
        }
        return registro
    }

    /** O instante em que cada clique soou (na ordem da grade), ou `null` se o relógio não o confirmou. Aloca: use depois do laço. */
    fun instantesDosCliques(): List<Long?> = List(total) { if (it < confirmados) instantes[it] else null }

    /** O estado final, com a [saida] do som. */
    fun terminou(saida: SaidaDeAudio): EstadoDoMetronomo.Terminou =
        EstadoDoMetronomo.Terminou(instantesDosCliques(), saida, relogio.saltos)

    companion object {
        /** Silêncio antes do primeiro clique, para o `getTimestamp` começar a responder. */
        const val SILENCIO_ANTES_S = 0.5

        /** De quanto em quanto som escrito perguntar o timestamp, depois dos dois primeiros pares. */
        const val INTERVALO_ENTRE_PERGUNTAS_MS = 50L

        /** Sem timestamps, quanto silêncio escrever depois do fim antes de desistir de esperar o relógio. */
        const val ESPERA_MAXIMA_PELO_RELOGIO_S = 2.0

        private const val NS_POR_SEGUNDO = 1_000_000_000L
    }
}
