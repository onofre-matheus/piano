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

private val FORMATO_CIENTIFICO = Regex("""([A-G]#?)(-?\d{1,2})""")

/**
 * Nota MIDI de um nome em notação científica, o inverso de [nomeCientifico]: `C4` = 60,
 * `F#3` = 54, `C-1` = 0. Usada para ler os arquivos de exercício.
 *
 * Aceita só o formato que o app escreve (letra maiúscula, `#` opcional, oitava); qualquer outra
 * coisa, ou uma nota fora de 0..127, lança [IllegalArgumentException] com o nome recebido.
 */
fun notaDoNomeCientifico(nome: String): Int {
    val partes = FORMATO_CIENTIFICO.matchEntire(nome)
        ?: throw IllegalArgumentException("Nome de nota inválido: \"$nome\" (use o formato C4, F#3)")
    val (classe, oitava) = partes.destructured
    val nota = (oitava.toInt() + 1) * 12 + NOMES_CIENTIFICOS.indexOf(classe)
    require(nota in 0..127) { "Nota fora do MIDI (0..127): \"$nome\"" }
    return nota
}

private fun exigirNotaMidi(nota: Int) = require(nota in 0..127) { "Nota MIDI fora de 0..127: $nota" }
