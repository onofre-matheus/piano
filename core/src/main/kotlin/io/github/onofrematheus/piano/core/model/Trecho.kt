package io.github.onofrematheus.piano.core.model

/** Que parte do exercício se toca (cada fase define a sua; ver `gerarNotas`). */
sealed interface Trecho {
    /** O padrão do primeiro grupo da subida, tocado [repeticoes] vezes seguidas. */
    data class PrimeiroGrupo(val repeticoes: Int) : Trecho {
        init {
            require(repeticoes >= 1) { "repeticoes deve ser pelo menos 1: $repeticoes" }
        }
    }

    /** Só a subida, todos os grupos. */
    data object Subida : Trecho

    /** A subida, a descida e a nota final. */
    data object Completo : Trecho
}
