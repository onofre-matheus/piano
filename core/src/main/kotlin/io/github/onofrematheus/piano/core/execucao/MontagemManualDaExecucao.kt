package io.github.onofrematheus.piano.core.execucao

/**
 * Marca o que monta ou salva uma [Execucao] com o histórico da fase informado à mão:
 * [execucaoDoModoEspera] e [RepositorioDeExecucoes.salvar]. Se o histórico estiver errado (uma lista
 * vazia, a fase errada), a marca [Execucao.concluiuAFase] sai errada sem aviso, e ela é permanente.
 *
 * O app usa só [salvarDoModoEspera] e [salvarInterrompidaDoModoEspera], que leem o histórico do
 * próprio repositório, pelo caminho `ExecucaoParaSalvar.salvarEm` (pacote `sessao`). O compilador
 * recusa as funções marcadas sem `@OptIn(MontagemManualDaExecucao::class)`, que fica para os testes e
 * para o repositório (docs/decisoes/0005-execucoes-salvas.md).
 */
@RequiresOptIn(
    message = "Monta ou salva uma execução com o histórico da fase informado à mão: se ele estiver errado, " +
        "a marca \"concluiu a fase\" sai errada sem aviso. No app, use ExecucaoParaSalvar.salvarEm " +
        "(salvarDoModoEspera ou salvarInterrompidaDoModoEspera).",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.FUNCTION)
annotation class MontagemManualDaExecucao
