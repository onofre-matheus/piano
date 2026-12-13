package io.github.onofrematheus.piano.core.model

/**
 * Um exercício do Hanon descrito pelo padrão (PLANO §6), como em `hanon-01.json`. É lido por
 * `lerExercicio` e expandido em notas por `gerarNotas` (pacote `exercicios`).
 *
 * Enquanto [conferido] for `false`, os valores são provisórios: ainda não foram comparados com a
 * partitura pelo Matheus e pelo agente professor.
 */
data class Exercicio(
    val id: String,
    val titulo: String,
    val fonte: String,
    /** Fórmula de compasso, como "2/4". Ainda só informativa: o metrônomo chega na Iteração 3. */
    val compasso: String,
    /** Tonalidade. Por enquanto só "C" (Dó maior), a dos Hanon 1 a 20. */
    val tonalidade: String,
    val subida: Segmento,
    val descida: Segmento,
    val notaFinal: NotaFinal,
    /** A mão esquerda toca a nota da direita [distanciaMaosSemitons] semitons abaixo. */
    val distanciaMaosSemitons: Int,
    val conferido: Boolean,
) {
    init {
        require(id.isNotBlank()) { "id vazio" }
        require(tonalidade == TONALIDADE_DE_DO) {
            "tonalidade \"$tonalidade\" ainda não é suportada; por enquanto só \"$TONALIDADE_DE_DO\" (Dó maior)"
        }
        require(distanciaMaosSemitons > 0) {
            "distancia_maos_semitons deve ser positiva (a mão esquerda abaixo da direita): $distanciaMaosSemitons"
        }
    }

    companion object {
        /** A única tonalidade suportada por enquanto. */
        const val TONALIDADE_DE_DO = "C"
    }
}

/**
 * A subida ou a descida de um exercício: um padrão de notas repetido [grupos] vezes, cada grupo
 * começando um grau acima (na subida) ou abaixo (na descida) do anterior.
 */
data class Segmento(
    /**
     * Graus de cada nota do padrão na escala de Dó maior, contados a partir da primeira nota do
     * grupo: 0 é ela mesma, 2 é uma terça acima, -2 uma terça abaixo.
     */
    val graus: List<Int>,
    /** Dedo de cada nota do padrão na mão direita, de 1 (polegar) a 5. */
    val dedosMd: List<Int>,
    /** Dedo de cada nota do padrão na mão esquerda, de 1 (polegar) a 5. */
    val dedosMe: List<Int>,
    /** Primeira nota do primeiro grupo, na mão direita (nota MIDI). */
    val notaInicial: Int,
    val grupos: Int,
) {
    init {
        require(graus.isNotEmpty()) { "graus vazio" }
        require(dedosMd.size == graus.size) { "dedos_md tem ${dedosMd.size} dedos, mas graus tem ${graus.size} notas" }
        require(dedosMe.size == graus.size) { "dedos_me tem ${dedosMe.size} dedos, mas graus tem ${graus.size} notas" }
        require((dedosMd + dedosMe).all { it in 1..5 }) { "dedos devem ir de 1 a 5: md $dedosMd, me $dedosMe" }
        require(notaInicial in 0..127) { "nota_inicial fora do MIDI (0..127): $notaInicial" }
        require(grupos >= 1) { "grupos deve ser pelo menos 1: $grupos" }
    }
}

/** A nota que fecha o exercício completo, na mão direita (a esquerda segue a distância entre as mãos). */
data class NotaFinal(
    /** Nota MIDI. */
    val nota: Int,
    /** Duração em tempos do compasso (batidas). */
    val duracaoTempos: Double,
) {
    init {
        require(nota in 0..127) { "nota fora do MIDI (0..127): $nota" }
        require(duracaoTempos > 0.0) { "duracao_tempos deve ser positiva: $duracaoTempos" }
    }
}
