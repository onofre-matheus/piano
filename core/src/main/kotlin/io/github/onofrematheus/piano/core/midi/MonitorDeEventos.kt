package io.github.onofrematheus.piano.core.midi

/** Número do controle do pedal de sustentação (CC64). */
const val CONTROLE_PEDAL_DE_SUSTENTACAO = 64

/** Número do controle do pedal tonal (CC66). */
const val CONTROLE_PEDAL_TONAL = 66

/** Número do controle do pedal suave (CC67). */
const val CONTROLE_PEDAL_SUAVE = 67

/** Os pedais que a lista mostra pelo nome, cada um com o número de controle que o piano manda. */
enum class Pedal(val numeroDoControle: Int) {
    /** O da direita. */
    SUSTENTACAO(CONTROLE_PEDAL_DE_SUSTENTACAO),

    /** O do meio, quando o piano tem três. */
    TONAL(CONTROLE_PEDAL_TONAL),

    /** O da esquerda. */
    SUAVE(CONTROLE_PEDAL_SUAVE),
    ;

    companion object {
        /** O pedal que manda o controle [numero], ou `null` se não é um pedal conhecido. */
        fun doControle(numero: Int): Pedal? = entries.firstOrNull { it.numeroDoControle == numero }
    }
}

/**
 * Regra **de exibição** da lista de Testar o piano, não pedagógica: o pedal aparece pressionado
 * com qualquer valor acima de 0 e solto só com 0. Assim, mesmo um toque leve num piano com
 * meio-pedal aparece, e o aluno vê que o pedal funciona. Os eventos brutos guardam o valor exato;
 * quando a avaliação usar o pedal, o critério dela ficará em `progression.json`.
 */
fun pedalPressionadoNaLista(valor: Int): Boolean = valor > 0

/** Uma linha da lista da tela Testar o piano. Os textos ficam no `:app` (`strings.xml`). */
sealed interface LinhaDoMonitor {
    /** Tecla abaixada, com a força do toque (velocidade, de 1 a 127). */
    data class NotaTocada(val nota: Int, val forca: Int) : LinhaDoMonitor

    data class NotaSolta(val nota: Int) : LinhaDoMonitor

    /** Um dos pedais conhecidos mudou de lado (ver [pedalPressionadoNaLista]). */
    data class MudancaDePedal(val pedal: Pedal, val pressionado: Boolean) : LinhaDoMonitor

    /** Qualquer outro controle, com o número e o valor brutos. */
    data class OutroControle(val numero: Int, val valor: Int) : LinhaDoMonitor

    /** Marco na lista: um piano foi conectado com a tela aberta. */
    data object PianoConectado : LinhaDoMonitor

    /** Marco na lista: o piano voltou depois de uma desconexão. */
    data object PianoConectadoDeNovo : LinhaDoMonitor

    /** Marco na lista: o piano foi desconectado. */
    data object PianoDesconectado : LinhaDoMonitor
}

/** Como um evento aparece na lista da tela Testar o piano. */
fun linhaDoMonitor(evento: MidiEvent): LinhaDoMonitor = when (evento) {
    is MidiEvent.NotaLigada -> LinhaDoMonitor.NotaTocada(evento.nota, evento.velocidade)
    is MidiEvent.NotaDesligada -> LinhaDoMonitor.NotaSolta(evento.nota)
    is MidiEvent.Controle ->
        Pedal.doControle(evento.numero)
            ?.let { LinhaDoMonitor.MudancaDePedal(it, pedalPressionadoNaLista(evento.valor)) }
            ?: LinhaDoMonitor.OutroControle(evento.numero, evento.valor)
}

/**
 * Lista imutável das últimas linhas da tela Testar o piano: a mais recente primeiro, no máximo
 * [limite] linhas.
 *
 * - Cada pedal conhecido só entra quando muda de lado (de solto para pressionado ou o contrário).
 *   Pianos com meio-pedal mandam dezenas de valores a cada pisada; sem isso, eles empurrariam as
 *   notas para fora da lista.
 * - Com [comEstado], a lista ganha marcos quando a conexão muda com a tela aberta: piano
 *   desconectado, conectado, conectado de novo.
 */
class MonitorDeEventos private constructor(
    val linhas: List<LinhaDoMonitor>,
    /** Último lado mostrado de cada pedal; pedal ausente = ainda não apareceu. */
    private val pedais: Map<Pedal, Boolean>,
    /** Último estado da conexão recebido, ou `null` antes do primeiro. */
    private val estadoVisto: EstadoDoPiano?,
    /** Se já houve uma desconexão desde que a lista começou. */
    private val jaDesconectou: Boolean,
    val limite: Int,
) {
    constructor(limite: Int = LIMITE_PADRAO) : this(emptyList(), emptyMap(), null, false, limite)

    init {
        require(limite >= 1) { "O limite da lista deve ser positivo; recebido: $limite" }
    }

    /** A lista com [evento] em cima; devolve esta mesma lista se o evento não mudar nada. */
    fun com(evento: MidiEvent): MonitorDeEventos {
        val linha = linhaDoMonitor(evento)
        if (linha !is LinhaDoMonitor.MudancaDePedal) return comLinha(linha)
        if (pedais[linha.pedal] == linha.pressionado) return this
        return copia(linhas = acrescentar(linha), pedais = pedais + (linha.pedal to linha.pressionado))
    }

    /**
     * Registra o estado atual da conexão. O primeiro só é guardado (o status no topo da tela já o
     * mostra); depois, cada mudança que importa vira um marco na lista:
     * - de conectado para desconectado: [LinhaDoMonitor.PianoDesconectado];
     * - de qualquer outro para conectado: [LinhaDoMonitor.PianoConectadoDeNovo] se já houve uma
     *   desconexão (vista aqui ou já presente no primeiro estado), senão
     *   [LinhaDoMonitor.PianoConectado].
     *
     * A troca direta de um piano conectado por outro não vira marco.
     */
    fun comEstado(estado: EstadoDoPiano): MonitorDeEventos {
        if (estado == estadoVisto) return this
        val anterior = estadoVisto
        val marco = when {
            anterior == null -> null
            anterior is EstadoDoPiano.Conectado && estado is EstadoDoPiano.Desconectado ->
                LinhaDoMonitor.PianoDesconectado
            anterior !is EstadoDoPiano.Conectado && estado is EstadoDoPiano.Conectado ->
                if (jaDesconectou) LinhaDoMonitor.PianoConectadoDeNovo else LinhaDoMonitor.PianoConectado
            else -> null
        }
        return copia(
            linhas = if (marco != null) acrescentar(marco) else linhas,
            estadoVisto = estado,
            jaDesconectou = jaDesconectou || estado is EstadoDoPiano.Desconectado,
        )
    }

    private fun comLinha(linha: LinhaDoMonitor) = copia(linhas = acrescentar(linha))

    private fun acrescentar(linha: LinhaDoMonitor) = listOf(linha) + linhas.take(limite - 1)

    private fun copia(
        linhas: List<LinhaDoMonitor> = this.linhas,
        pedais: Map<Pedal, Boolean> = this.pedais,
        estadoVisto: EstadoDoPiano? = this.estadoVisto,
        jaDesconectou: Boolean = this.jaDesconectou,
    ) = MonitorDeEventos(linhas, pedais, estadoVisto, jaDesconectou, limite)

    companion object {
        /** Quantas linhas a tela Testar o piano mostra. */
        const val LIMITE_PADRAO = 50
    }
}
