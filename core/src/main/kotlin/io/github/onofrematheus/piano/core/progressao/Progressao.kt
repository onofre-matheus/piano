package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.model.Fase

/**
 * As fases de um mundo, em ordem (PLANO §5), lidas do `progression.json` por [lerProgressao].
 *
 * Por enquanto só a parte pura da US-05: aprovar uma execução, contar as aprovadas seguidas e saber
 * a próxima fase. Recuo, escada de tempo, nivelamento e transferência entre mundos vêm com as
 * fases 4 a 6 e as iterações seguintes.
 */
data class Progressao(val fases: List<Fase>) {
    init {
        require(fases.isNotEmpty()) { "nenhuma fase" }
        require(fases.map { it.numero } == (1..fases.size).toList()) {
            "as fases devem vir numeradas 1, 2, 3… em ordem: ${fases.map { it.numero }}"
        }
    }

    /** A fase de número [numero]. */
    fun fase(numero: Int): Fase {
        require(numero in 1..fases.size) { "Não existe a fase $numero; há ${fases.size}" }
        return fases[numero - 1]
    }

    /** A fase que vem depois de [fase], ou `null` se ela é a última que existe. */
    fun proxima(fase: Fase): Fase? {
        require(fase(fase.numero) == fase) { "A fase ${fase.numero} não é desta progressão" }
        return fases.getOrNull(fase.numero)
    }
}

/**
 * Como está uma fase, dado o histórico de execuções dela.
 *
 * - [aprovadasSeguidas]: execuções aprovadas seguidas no fim do histórico (o "1 de 3" do
 *   relatório). Uma reprovada zera a contagem.
 * - [exigidas]: quantas seguidas a fase pede (`execucoes_seguidas` do `progression.json`).
 * - [concluida]: se em algum momento houve [exigidas] aprovadas seguidas. Continua concluída mesmo
 *   que o aluno volte a ela depois e seja reprovado.
 */
data class SituacaoDaFase(val aprovadasSeguidas: Int, val exigidas: Int, val concluida: Boolean)

/**
 * Se uma execução com acerto na primeira tentativa [acertoPrimeira] (fração de 0 a 1) é aprovada
 * nesta fase: `acertoPrimeira >= acerto_primeira_minimo` do `progression.json`.
 */
fun Fase.aprova(acertoPrimeira: Double): Boolean {
    require(acertoPrimeira in 0.0..1.0) { "acertoPrimeira deve ser uma fração de 0 a 1: $acertoPrimeira" }
    return acertoPrimeira >= aprovacao.acertoPrimeiraMinimo
}

/**
 * A situação desta fase dado o [historico] das execuções dela, da mais antiga para a mais
 * recente: `true` para cada execução aprovada (ver [aprova]), `false` para cada reprovada.
 */
fun Fase.situacao(historico: List<Boolean>): SituacaoDaFase {
    val exigidas = aprovacao.execucoesSeguidas
    var seguidas = 0
    var concluida = false
    for (aprovada in historico) {
        seguidas = if (aprovada) seguidas + 1 else 0
        if (seguidas >= exigidas) concluida = true
    }
    return SituacaoDaFase(seguidas, exigidas, concluida)
}
