package io.github.onofrematheus.piano.core.model

/**
 * Uma nota que o aluno deve tocar, gerada a partir de um exercício (PLANO §6).
 *
 * - [tempoEmBatidas]: posição desde o começo do trecho, em batidas (os tempos do compasso),
 *   começando em 0. Notas com a mesma posição são simultâneas: com as mãos juntas, a nota da
 *   mão direita e a da esquerda. Nas fases sem figura rítmica (1 a 3), cada nota do padrão vale
 *   1 batida, e a posição só diz a ordem.
 * - [alturaMidi]: a nota MIDI, na oitava escrita no arquivo do exercício. O alinhamento aceita
 *   outra oitava (oitava tolerante, PLANO §6).
 * - [dedo]: de 1 (polegar) a 5 (mínimo); `null` quando o exercício não informa (hoje, a nota
 *   final do Hanon).
 * - [duracaoBatidas]: duração escrita, em batidas.
 * - [grupo]: o bloco do trecho a que a nota pertence, contado a partir de 1, para o relatório
 *   dizer "no grupo 3". No trecho "primeiro grupo × N repetições", é a repetição. A nota final
 *   do exercício completo forma um grupo só dela.
 */
data class NotaEsperada(
    val tempoEmBatidas: Double,
    val alturaMidi: Int,
    val mao: Mao,
    val dedo: Int?,
    val duracaoBatidas: Double,
    val grupo: Int,
) {
    init {
        require(tempoEmBatidas >= 0.0) { "Posição negativa: $tempoEmBatidas batidas" }
        require(alturaMidi in 0..127) { "Nota fora do MIDI (0..127): $alturaMidi" }
        require(dedo == null || dedo in 1..5) { "Dedo fora de 1..5: $dedo" }
        require(duracaoBatidas > 0.0) { "Duração deve ser positiva: $duracaoBatidas batidas" }
        require(grupo >= 1) { "Grupo deve ser contado a partir de 1: $grupo" }
    }
}
