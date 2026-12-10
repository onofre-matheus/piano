package io.github.onofrematheus.piano.core.midi

private val NOMES_CIENTIFICOS = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val NOMES_EM_SOLFEJO = arrayOf("dó", "dó#", "ré", "ré#", "mi", "fá", "fá#", "sol", "sol#", "lá", "lá#", "si")

/**
 * Nome da [nota] MIDI em notação científica, com sustenidos: 60 = `C4` (o dó central),
 * 66 = `F#4`. Vai de `C-1` (0) a `G9` (127).
 */
fun nomeCientifico(nota: Int): String {
    exigirNotaMidi(nota)
    return NOMES_CIENTIFICOS[nota % 12] + (nota / 12 - 1)
}

/** Nome da [nota] para exibir: notação científica e solfejo, como `C4 (dó)` e `F#3 (fá#)`. */
fun nomeDaNota(nota: Int): String = "${nomeCientifico(nota)} (${NOMES_EM_SOLFEJO[nota % 12]})"

private fun exigirNotaMidi(nota: Int) = require(nota in 0..127) { "Nota MIDI fora de 0..127: $nota" }
