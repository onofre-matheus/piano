package io.github.onofrematheus.piano.core.model

/** A mão que toca uma nota. */
enum class Mao {
    DIREITA,
    ESQUERDA,
}

/** Com que mãos um trecho é tocado (cada fase define a sua). */
enum class Maos(private val incluidas: Set<Mao>) {
    /** Só a mão direita. */
    DIREITA(setOf(Mao.DIREITA)),

    /** Só a mão esquerda. */
    ESQUERDA(setOf(Mao.ESQUERDA)),

    /** As duas mãos ao mesmo tempo. */
    JUNTAS(setOf(Mao.DIREITA, Mao.ESQUERDA)),
    ;

    /** Se [mao] toca neste trecho: `Mao.DIREITA in Maos.JUNTAS`. */
    operator fun contains(mao: Mao): Boolean = mao in incluidas
}
