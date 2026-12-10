package io.github.onofrematheus.piano.core.midi

/**
 * Evento MIDI que interessa ao app, já interpretado a partir dos bytes (ver [LeitorMidi]).
 *
 * - [canal] vai de 0 a 15, como no protocolo: o "canal 1" dos manuais é o 0.
 * - [instanteNs] está em nanossegundos no domínio de `System.nanoTime()`, o mesmo relógio do
 *   metrônomo. Nunca use `System.currentTimeMillis()` para medir uma execução.
 */
sealed interface MidiEvent {
    val canal: Int
    val instanteNs: Long

    /** Tecla abaixada. [velocidade] (a força do toque) vai de 1 a 127. */
    data class NotaLigada(
        val nota: Int,
        val velocidade: Int,
        override val canal: Int,
        override val instanteNs: Long,
    ) : MidiEvent {
        init {
            exigirNota(nota)
            require(velocidade in 1..127) { "Velocidade de nota ligada fora de 1..127: $velocidade" }
            exigirCanal(canal)
        }
    }

    /**
     * Tecla solta. [velocidade] é a velocidade de soltura (0 a 127), e **0 quer dizer "não
     * informada"**: é o que vem quando o piano solta a tecla com "nota ligada com velocidade 0",
     * o jeito mais comum. Métricas e feedback não devem usar este valor; ele só é guardado
     * junto com os eventos brutos.
     */
    data class NotaDesligada(
        val nota: Int,
        val velocidade: Int,
        override val canal: Int,
        override val instanteNs: Long,
    ) : MidiEvent {
        init {
            exigirNota(nota)
            exigirDado(velocidade, "Velocidade de nota desligada")
            exigirCanal(canal)
        }
    }

    /** Mudança de controle (control change), por exemplo o pedal de sustentação (controle 64). */
    data class Controle(
        val numero: Int,
        val valor: Int,
        override val canal: Int,
        override val instanteNs: Long,
    ) : MidiEvent {
        init {
            exigirDado(numero, "Número de controle")
            exigirDado(valor, "Valor de controle")
            exigirCanal(canal)
        }
    }
}

private fun exigirNota(nota: Int) = exigirDado(nota, "Nota")

private fun exigirDado(valor: Int, oQue: String) = require(valor in 0..127) { "$oQue fora de 0..127: $valor" }

private fun exigirCanal(canal: Int) = require(canal in 0..15) { "Canal fora de 0..15: $canal" }
