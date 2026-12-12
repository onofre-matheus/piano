package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.ProgressoDoMundo
import io.github.onofrematheus.piano.core.progressao.progresso

/**
 * Onde as execuções ficam guardadas. No app, o Room (em `Dispatchers.IO`); nos testes do `:core`,
 * uma lista em memória. As regras (aprovação, progresso) ficam no `:core`; a implementação só guarda
 * e devolve (docs/decisoes/0005-execucoes-salvas.md).
 *
 * "Da mais antiga para a mais recente" é a ordem em que as execuções foram salvas, não o relógio de
 * parede (que o aluno pode mudar).
 */
interface RepositorioDeExecucoes {

    /** Salva a [execucao] e devolve o id dela (crescente: uma salva depois tem id maior). */
    suspend fun salvar(execucao: Execucao): Long

    /** As execuções do [exercicio] na [fase], da mais antiga para a mais recente, sem os eventos brutos. */
    suspend fun historico(exercicio: String, fase: Int): List<ExecucaoSalva>

    /** Os eventos brutos ([Execucao.eventosBrutos]) da execução [id], ou `null` se ela não existe. */
    suspend fun eventosBrutos(id: Long): ByteArray?

    /**
     * Para cada fase do [exercicio] com alguma execução, se cada uma foi aprovada, da mais antiga para
     * a mais recente. É o que a regra de progresso usa ([progressoDoMundo]).
     */
    suspend fun aprovacoesPorFase(exercicio: String): Map<Int, List<Boolean>>
}

/**
 * Onde o aluno está no mundo [exercicio] (a fase atual, o "1 de 3" de cada fase), pela regra do
 * `:core` ([progresso]) sobre as execuções salvas: o progresso não é guardado à parte.
 */
suspend fun RepositorioDeExecucoes.progressoDoMundo(exercicio: String, progressao: Progressao): ProgressoDoMundo =
    progressao.progresso(aprovacoesPorFase(exercicio))
