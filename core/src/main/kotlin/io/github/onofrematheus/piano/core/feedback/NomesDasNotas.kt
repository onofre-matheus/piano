package io.github.onofrematheus.piano.core.feedback

/** As teclas brancas na oitava (dó = 0) e o texto do nome de cada uma. */
private val BRANCAS = mapOf(
    0 to Texto.NOTA_C,
    2 to Texto.NOTA_D,
    4 to Texto.NOTA_E,
    5 to Texto.NOTA_F,
    7 to Texto.NOTA_G,
    9 to Texto.NOTA_A,
    11 to Texto.NOTA_B,
)

/**
 * A grafia de cada tecla preta quando não há uma nota esperada ao lado (decisão do professor,
 * Iteração 2): dó♯, mi♭, fá♯, sol♯, si♭. Cada uma: a tecla branca de referência e o acidente.
 */
private val PRETAS = mapOf(
    1 to (0 to Texto.SUSTENIDO),
    3 to (4 to Texto.BEMOL),
    6 to (5 to Texto.SUSTENIDO),
    8 to (7 to Texto.SUSTENIDO),
    10 to (11 to Texto.BEMOL),
)

/**
 * O nome da [nota] MIDI para o aluno, em solfejo e sem oitava (o app aceita qualquer oitava): as
 * brancas pelo nome (`mi`), as pretas com a grafia do professor (`dó♯`, `mi♭`, `fá♯`, `sol♯`, `si♭`).
 */
fun TextosDeFeedback.nomeDaNota(nota: Int): String {
    require(nota in 0..127) { "Nota MIDI fora de 0..127: $nota" }
    val classe = nota % 12
    BRANCAS[classe]?.let { return formatar(it) }
    val (branca, acidente) = PRETAS.getValue(classe)
    return formatar(acidente, "nota" to formatar(BRANCAS.getValue(branca)))
}

/**
 * O nome da tecla [tocada] quando a nota [esperada] era outra (decisão do professor): uma tecla preta
 * meio tom acima de uma esperada branca é o sustenido dela; meio tom abaixo, o bemol (esperado mi,
 * tocou ré♯: `mi♭`). Nos outros casos, [nomeDaNota]. Vale em qualquer oitava.
 */
fun TextosDeFeedback.nomeDaTecla(tocada: Int, esperada: Int): String {
    require(tocada in 0..127 && esperada in 0..127) { "Nota MIDI fora de 0..127: $tocada, $esperada" }
    val referencia = BRANCAS[esperada % 12]
    if (tocada % 12 !in BRANCAS && referencia != null) {
        when ((tocada - esperada).mod(12)) {
            1 -> return formatar(Texto.SUSTENIDO, "nota" to formatar(referencia))
            11 -> return formatar(Texto.BEMOL, "nota" to formatar(referencia))
        }
    }
    return nomeDaNota(tocada)
}
