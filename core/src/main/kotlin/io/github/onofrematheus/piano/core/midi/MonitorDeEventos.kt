package io.github.onofrematheus.piano.core.midi

/** Número do controle do pedal de sustentação (CC64). */
const val CONTROLE_PEDAL_DE_SUSTENTACAO = 64

/**
 * Pelo padrão MIDI, o pedal de sustentação está pressionado com valor 64 ou mais e solto abaixo
 * disso. É uma regra do protocolo, não um limiar pedagógico (esses ficam em `progression.json`).
 */
const val VALOR_MINIMO_DO_PEDAL_PRESSIONADO = 64

/** Uma linha da lista da tela Testar o piano. Os textos ficam no `:app` (`strings.xml`). */
sealed interface LinhaDoMonitor {
    /** Tecla abaixada, com a força do toque (velocidade, de 1 a 127). */
    data class NotaTocada(val nota: Int, val forca: Int) : LinhaDoMonitor

    data class NotaSolta(val nota: Int) : LinhaDoMonitor

    /** Pedal de sustentação (CC64). */
    data class Pedal(val pressionado: Boolean) : LinhaDoMonitor

    /** Qualquer outro controle, como os pedais suave e tonal, se o piano tiver. */
    data class OutroControle(val numero: Int, val valor: Int) : LinhaDoMonitor
}

/** Como um evento aparece na lista da tela Testar o piano. */
fun linhaDoMonitor(evento: MidiEvent): LinhaDoMonitor = when (evento) {
    is MidiEvent.NotaLigada -> LinhaDoMonitor.NotaTocada(evento.nota, evento.velocidade)
    is MidiEvent.NotaDesligada -> LinhaDoMonitor.NotaSolta(evento.nota)
    is MidiEvent.Controle ->
        if (evento.numero == CONTROLE_PEDAL_DE_SUSTENTACAO) {
            LinhaDoMonitor.Pedal(pressionado = evento.valor >= VALOR_MINIMO_DO_PEDAL_PRESSIONADO)
        } else {
            LinhaDoMonitor.OutroControle(evento.numero, evento.valor)
        }
}

/**
 * Lista imutável das últimas linhas da tela Testar o piano: a mais recente primeiro, no máximo
 * [limite] linhas.
 *
 * O pedal de sustentação só entra quando muda de lado (de solto para pressionado ou o contrário).
 * Pianos com meio-pedal mandam dezenas de valores a cada pisada; sem isso, eles empurrariam as
 * notas para fora da lista.
 */
class MonitorDeEventos private constructor(
    val linhas: List<LinhaDoMonitor>,
    private val pedalPressionado: Boolean?,
    val limite: Int,
) {
    constructor(limite: Int = LIMITE_PADRAO) : this(emptyList(), null, limite)

    init {
        require(limite >= 1) { "O limite da lista deve ser positivo; recebido: $limite" }
    }

    /** A lista com [evento] em cima; devolve esta mesma lista se o evento não mudar nada. */
    fun com(evento: MidiEvent): MonitorDeEventos {
        val linha = linhaDoMonitor(evento)
        val pedal = if (linha is LinhaDoMonitor.Pedal) linha.pressionado else pedalPressionado
        if (linha is LinhaDoMonitor.Pedal && linha.pressionado == pedalPressionado) return this
        return MonitorDeEventos(listOf(linha) + linhas.take(limite - 1), pedal, limite)
    }

    companion object {
        /** Quantas linhas a tela Testar o piano mostra. */
        const val LIMITE_PADRAO = 50
    }
}
