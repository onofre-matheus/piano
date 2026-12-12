package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.model.Fase

/**
 * As fases de um mundo, em ordem (PLANO §5), lidas do `progression.json` por [lerProgressao].
 *
 * Por enquanto só a parte pura da US-05: o veredito de uma execução, as aprovadas e reprovadas
 * seguidas, a conclusão da fase e a próxima fase. Recuo, escada de tempo, nivelamento e
 * transferência entre mundos vêm com as fases 4 a 6 e as iterações seguintes.
 *
 * **Os números das fases são permanentes:** as execuções salvas guardam o número. Fases novas só
 * entram no fim; nunca se renumera nem se tira uma fase do meio.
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
 * Como está uma fase, dado o histórico das execuções dela (docs/decisoes/0005-execucoes-salvas.md).
 * As execuções que [não contam][SituacaoDaExecucao.NaoConta] são puladas: não somam nem zeram nada.
 *
 * - [aprovadasSeguidas]: execuções aprovadas seguidas no fim do histórico (o "1 de 3" do
 *   relatório, que só interessa enquanto a fase não foi concluída). Uma reprovada zera a contagem.
 * - [reprovadasSeguidas]: execuções reprovadas seguidas no fim do histórico (a sugestão de
 *   consolidar, PLANO §5, vem com elas). Uma aprovada zera a contagem.
 * - [exigidas]: quantas aprovadas seguidas a fase pede **hoje** (`execucoes_seguidas` do
 *   `progression.json`).
 * - [concluida]: alguma execução da fase foi salva com a marca [RegistroDeExecucao.concluiuAFase].
 *   É permanente: não muda se `execucoes_seguidas` mudar, nem se o aluno voltar à fase e for
 *   reprovado.
 */
data class SituacaoDaFase(
    val aprovadasSeguidas: Int,
    val reprovadasSeguidas: Int,
    val exigidas: Int,
    val concluida: Boolean,
)

/**
 * Se uma execução com acerto na primeira tentativa [acertoPrimeira] (fração de 0 a 1) é aprovada
 * nesta fase: `acertoPrimeira >= acerto_primeira_minimo` do `progression.json`.
 */
fun Fase.aprova(acertoPrimeira: Double): Boolean {
    require(acertoPrimeira in 0.0..1.0) { "acertoPrimeira deve ser uma fração de 0 a 1: $acertoPrimeira" }
    return acertoPrimeira >= aprovacao.acertoPrimeiraMinimo
}

/**
 * O veredito de uma execução desta fase: [SituacaoDaExecucao.NaoConta] se houver um
 * [motivoParaNaoContar]; senão aprovada ou reprovada pelo [acertoPrimeira] ([aprova]).
 */
fun Fase.situacaoDaExecucao(acertoPrimeira: Double, motivoParaNaoContar: MotivoDeNaoContar?): SituacaoDaExecucao =
    when {
        motivoParaNaoContar != null -> SituacaoDaExecucao.NaoConta(motivoParaNaoContar)
        aprova(acertoPrimeira) -> SituacaoDaExecucao.Aprovada
        else -> SituacaoDaExecucao.Reprovada
    }

/** A situação desta fase dado o [historico] das execuções dela, da mais antiga para a mais recente. */
fun Fase.situacao(historico: List<RegistroDeExecucao>): SituacaoDaFase {
    var aprovadas = 0
    var reprovadas = 0
    for (registro in historico) {
        when (registro.situacao) {
            SituacaoDaExecucao.Aprovada -> {
                aprovadas++
                reprovadas = 0
            }
            SituacaoDaExecucao.Reprovada -> {
                reprovadas++
                aprovadas = 0
            }
            is SituacaoDaExecucao.NaoConta -> Unit
        }
    }
    return SituacaoDaFase(
        aprovadasSeguidas = aprovadas,
        reprovadasSeguidas = reprovadas,
        exigidas = aprovacao.execucoesSeguidas,
        concluida = historico.any { it.concluiuAFase },
    )
}

/**
 * Se uma execução nova com a situação [nova], salva depois do [historico] desta fase, **conclui** a
 * fase pela regra em vigor agora: a fase ainda não estava concluída e, com ela, há pelo menos
 * [exigidas][SituacaoDaFase.exigidas] aprovadas seguidas. É a marca
 * [RegistroDeExecucao.concluiuAFase], decidida ao salvar e nunca recalculada.
 */
fun Fase.concluiCom(historico: List<RegistroDeExecucao>, nova: SituacaoDaExecucao): Boolean {
    if (nova != SituacaoDaExecucao.Aprovada) return false
    val antes = situacao(historico)
    return !antes.concluida && antes.aprovadasSeguidas + 1 >= antes.exigidas
}

/**
 * Onde o aluno está num mundo (um exercício), calculado a partir das execuções salvas
 * (docs/decisoes/0005-execucoes-salvas.md): não há uma tabela de progresso para manter em dia.
 *
 * - [faseAtual]: a fase seguinte à **maior fase concluída**; a fase 1 se nenhuma foi concluída; a
 *   última, se ela foi concluída. Como a conclusão é permanente, a fase atual nunca volta. Escolher
 *   tocar uma fase anterior (recuo para consolidar) ou começar mais adiante (nivelamento) vai
 *   precisar de um registro próprio: esta regra não trata disso.
 * - [situacoes]: a [SituacaoDaFase] de cada fase da progressão, pelo número.
 * - [ultimaFaseConcluida]: a última fase que existe foi concluída (hoje, a 3; o mundo só fica
 *   "dominado" com a fase 6, que ainda não existe).
 */
data class ProgressoDoMundo(
    val faseAtual: Fase,
    val situacoes: Map<Int, SituacaoDaFase>,
    val ultimaFaseConcluida: Boolean,
)

/**
 * O progresso no mundo dado o histórico de cada fase: para cada número de fase, o
 * [RegistroDeExecucao] de cada execução, da mais antiga para a mais recente. Fases sem execução podem
 * faltar. Números de fase que não existem nesta progressão são ignorados (os números de fase são
 * permanentes e só se acrescentam fases no fim; isto é só uma defesa).
 */
fun Progressao.progresso(historicoPorFase: Map<Int, List<RegistroDeExecucao>>): ProgressoDoMundo {
    val situacoes = fases.associate { it.numero to it.situacao(historicoPorFase[it.numero].orEmpty()) }
    val maiorConcluida = fases.lastOrNull { situacoes.getValue(it.numero).concluida }
    val faseAtual = when (maiorConcluida) {
        null -> fases.first()
        else -> proxima(maiorConcluida) ?: maiorConcluida
    }
    return ProgressoDoMundo(faseAtual, situacoes, ultimaFaseConcluida = situacoes.getValue(fases.last().numero).concluida)
}
