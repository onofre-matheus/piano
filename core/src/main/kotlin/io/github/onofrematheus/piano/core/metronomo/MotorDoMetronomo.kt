package io.github.onofrematheus.piano.core.metronomo

import kotlin.math.max
import kotlin.math.min

/** Em que parte da grade o metrônomo está, para a tela (que só muda de texto nessas passagens). */
enum class FaseDoMetronomo {
    /** Do Começar até o último clique da contagem (exclusive). */
    CONTAGEM,

    /**
     * Do último clique da contagem em diante: a hora de tocar junto. Começa um tempo antes do primeiro
     * clique avaliado, para o aluno ter tempo de ler o texto novo (sem contagem, no primeiro clique).
     */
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

        /** A ordem de [provavel]: a primeira conectada é a que o Android costuma usar para música. */
        private val PREFERENCIA = listOf(BLUETOOTH, FONE_COM_FIO, USB, ALTO_FALANTE)

        /**
         * A saída provável do som de mídia quando o Android não diz qual é (antes do Android 13), pelas
         * saídas [conectadas]: Bluetooth, senão fone com fio, senão USB, senão o alto-falante; nenhuma
         * dessas, [DESCONHECIDA]. É uma aproximação (o Android pode preferir a última conectada): no
         * Android 13 em diante, o app pergunta direto.
         */
        fun provavel(conectadas: Collection<SaidaDeAudio>): SaidaDeAudio =
            PREFERENCIA.firstOrNull { it in conectadas } ?: DESCONHECIDA

        /**
         * A primeira das [candidatas] que se sabe qual é (nem `null`, nem [DESCONHECIDA]), na ordem; nenhuma,
         * [DESCONHECIDA]. No fim do metrônomo: a do `AudioTrack` no fim, senão a do começo, senão a de agora
         * pelo `AudioManager` (a saída do começo vem antes, para uma estimativa não parecer uma troca).
         */
        fun conhecida(vararg candidatas: SaidaDeAudio?): SaidaDeAudio =
            candidatas.firstOrNull { it != null && it != DESCONHECIDA } ?: DESCONHECIDA

        /**
         * A saída do som mudou de [antes] para [depois]: as duas se sabe quais são (nem `null`, nem
         * [DESCONHECIDA]) e são diferentes. Uma leitura que falhou não é uma troca.
         */
        fun mudou(antes: SaidaDeAudio?, depois: SaidaDeAudio?): Boolean =
            antes != null && antes != DESCONHECIDA && depois != null && depois != DESCONHECIDA && antes != depois
    }
}

/** O que uma sessão do metrônomo informa ao resto do app. */
sealed interface EstadoDoMetronomo {
    data object Contagem : EstadoDoMetronomo

    data object Avaliados : EstadoDoMetronomo

    /**
     * Acabou. [instantesNs]: o instante (domínio de `System.nanoTime()`) em que cada clique da grade
     * soou, na ordem da grade, ou `null` se o celular não informou (ou se não dá para saber, perto de
     * um salto do relógio). [saida]: por onde o som saía no fim; [saidaNoInicio]: quando o primeiro
     * clique foi confirmado (`null` se nenhum foi). [saltosDoRelogio]: diagnóstico ([RelogioDoAudio.saltos]).
     */
    data class Terminou(
        val instantesNs: List<Long?>,
        val saida: SaidaDeAudio,
        val saltosDoRelogio: Int,
        val saidaNoInicio: SaidaDeAudio? = null,
    ) : EstadoDoMetronomo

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
 * depois de [SILENCIO_ANTES_S] de silêncio. Um par com frame ainda não escrito é recusado; um clique
 * só ganha instante com dois pares concordantes no relógio, e os que ficam entre o último par bom e um
 * salto ficam sem instante (não se sabe de que lado do salto soaram). Depois do último clique, mais meio intervalo, para a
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
    private val semInstante = BooleanArray(total)

    /** Quantos cliques, em ordem, o relógio já resolveu: com o instante em que soaram, ou sem (perto de um salto). */
    var confirmados: Int = 0
        private set

    /** Quantos dos [confirmados] têm instante. O primeiro é a hora de ler a saída do som do começo. */
    var cliquesComInstante: Int = 0
        private set

    /** O frame a partir do qual o texto da tela muda para "tocar junto": o do último clique da contagem. */
    private val frameDoAviso = framesDosCliques[max(grade.primeiroTempoAvaliado - 1, 0)]

    /** O primeiro frame do próximo bloco (quantos frames já foram preenchidos). */
    var proximoFrame: Long = 0
        private set

    private var primeiroAtivo = 0
    private var framesNaUltimaPergunta = Long.MIN_VALUE / 2
    private val framesEntrePerguntas = taxa * INTERVALO_ENTRE_PERGUNTAS_MS / 1000L

    /**
     * Acabou: o relógio (com pelo menos dois pares concordantes) confirmou que o [frameDoFim] soou ou,
     * se os timestamps não vierem, já se escreveram [ESPERA_MAXIMA_PELO_RELOGIO_S] de silêncio depois dele.
     */
    val terminou: Boolean
        get() = (relogio.paresNaJanela >= PARES_PARA_CONFIRMAR && relogio.ultimoFrameAceito >= frameDoFim) ||
            proximoFrame >= frameDoFim + (ESPERA_MAXIMA_PELO_RELOGIO_S * taxa).toLong()

    /**
     * A parte da grade em que o som está, pelos frames já escritos: muda um pouco antes de o clique
     * soar (o tamanho do buffer), o que basta para um texto, e funciona mesmo sem timestamps. A parte
     * de tocar junto começa no último clique da contagem ([FaseDoMetronomo.AVALIADOS]).
     */
    val fase: FaseDoMetronomo
        get() = when {
            terminou -> FaseDoMetronomo.FIM
            proximoFrame > frameDoAviso -> FaseDoMetronomo.AVALIADOS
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
        if (relogio.paresNaJanela >= PARES_PARA_CONFIRMAR && proximoFrame - framesNaUltimaPergunta < framesEntrePerguntas) return false
        framesNaUltimaPergunta = proximoFrame
        return true
    }

    /**
     * Um par do `getTimestamp`: o [frame] que soava no [instanteNs]. Recusa o frame que ainda nem foi
     * escrito (o som não pode estar tocando o que ainda não existe). Confirma os cliques que já soaram,
     * quando o relógio tem pelo menos [PARES_PARA_CONFIRMAR] pares concordantes; num salto adotado, os
     * cliques ainda não confirmados de antes do salto ficam sem instante. Não aloca.
     */
    fun registrarTimestamp(frame: Long, instanteNs: Long): RelogioDoAudio.Registro {
        if (frame > proximoFrame) return RelogioDoAudio.Registro.RECUSADO
        val registro = relogio.registrar(frame, instanteNs)
        if (registro == RelogioDoAudio.Registro.SALTO_ADOTADO) {
            while (confirmados < total && framesDosCliques[confirmados] < relogio.primeiroFrameDoSalto) {
                semInstante[confirmados] = true
                confirmados++
            }
        }
        if ((registro == RelogioDoAudio.Registro.ACEITO || registro == RelogioDoAudio.Registro.SALTO_ADOTADO) &&
            relogio.paresNaJanela >= PARES_PARA_CONFIRMAR
        ) {
            while (confirmados < total && relogio.ultimoFrameAceito >= framesDosCliques[confirmados]) {
                instantes[confirmados] = relogio.instanteDoFrame(framesDosCliques[confirmados])
                confirmados++
                cliquesComInstante++
            }
        }
        return registro
    }

    /**
     * O instante em que cada clique soou (na ordem da grade), ou `null` se o relógio não o confirmou
     * ou se ele ficou perto de um salto. Aloca: use depois do laço.
     */
    fun instantesDosCliques(): List<Long?> = List(total) { if (it < confirmados && !semInstante[it]) instantes[it] else null }

    /** O estado final, com a [saida] do som no fim e a [saidaNoInicio] (no primeiro clique confirmado). */
    fun terminou(saida: SaidaDeAudio, saidaNoInicio: SaidaDeAudio? = null): EstadoDoMetronomo.Terminou =
        EstadoDoMetronomo.Terminou(instantesDosCliques(), saida, relogio.saltos, saidaNoInicio)

    companion object {
        /** Silêncio antes do primeiro clique, para o `getTimestamp` começar a responder. */
        const val SILENCIO_ANTES_S = 0.5

        /** De quanto em quanto som escrito perguntar o timestamp, depois dos dois primeiros pares. */
        const val INTERVALO_ENTRE_PERGUNTAS_MS = 50L

        /** Sem timestamps, quanto silêncio escrever depois do fim antes de desistir de esperar o relógio. */
        const val ESPERA_MAXIMA_PELO_RELOGIO_S = 2.0

        /** Quantos pares concordantes o relógio precisa ter para um clique ganhar instante. */
        const val PARES_PARA_CONFIRMAR = 2

        private const val NS_POR_SEGUNDO = 1_000_000_000L
    }
}
