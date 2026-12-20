package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.gravacao.GravacaoMidi
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.ProgressoDoMundo
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import io.github.onofrematheus.piano.core.progressao.progresso

/**
 * Onde as execuções ficam guardadas. No app, o Room (em `Dispatchers.IO`); nos testes do `:core`,
 * uma lista em memória. As regras (veredito, conclusão da fase, progresso) ficam no `:core`; a
 * implementação só guarda e devolve (docs/decisoes/0005-execucoes-salvas.md).
 *
 * "Da mais antiga para a mais recente" é a ordem em que as execuções foram salvas, não o relógio de
 * parede (que o aluno pode mudar).
 */
interface RepositorioDeExecucoes {

    /**
     * Salva a [execucao] e devolve o id dela (crescente: uma salva depois tem id maior). No app, use
     * [salvarDoModoEspera] ou [salvarInterrompidaDoModoEspera], que montam a execução com o histórico
     * certo ([MontagemManualDaExecucao]).
     */
    @MontagemManualDaExecucao
    suspend fun salvar(execucao: Execucao): Long

    /** As execuções do [exercicio] na [fase], da mais antiga para a mais recente, sem os eventos brutos. */
    suspend fun historico(exercicio: String, fase: Int): List<ExecucaoSalva>

    /** Os eventos brutos ([Execucao.eventosBrutos]) da execução [id], ou `null` se ela não existe. */
    suspend fun eventosBrutos(id: Long): ByteArray?

    /**
     * Para cada fase do [exercicio] com alguma execução, o [RegistroDeExecucao] de cada uma (situação e
     * se concluiu a fase), da mais antiga para a mais recente. É o que a regra de progresso usa
     * ([progressoDoMundo]).
     */
    suspend fun registrosPorFase(exercicio: String): Map<Int, List<RegistroDeExecucao>>
}

/**
 * Onde o aluno está no mundo [exercicio] (a fase atual, o "1 de 3" de cada fase), pela regra do
 * `:core` ([progresso]) sobre as execuções salvas: o progresso não é guardado à parte.
 */
suspend fun RepositorioDeExecucoes.progressoDoMundo(exercicio: String, progressao: Progressao): ProgressoDoMundo =
    progressao.progresso(registrosPorFase(exercicio))

/**
 * Monta a execução de uma tentativa da [fase] no modo espera ([execucaoDoModoEspera]) com o histórico
 * da fase lido deste repositório, salva e a devolve como ficou salva (com o veredito e a marca de
 * fase concluída, para o relatório). **É a forma de o app salvar uma execução que chegou ao fim**; a
 * interrompida no meio vai por [salvarInterrompidaDoModoEspera]. Comprime os
 * eventos brutos: chame fora da main thread.
 *
 * Supõe uma execução salva por vez (o app só avalia uma de cada vez): o histórico lido é o de antes
 * desta execução.
 */
@OptIn(MontagemManualDaExecucao::class)
suspend fun RepositorioDeExecucoes.salvarDoModoEspera(
    exercicio: String,
    fase: Fase,
    inicioEpochMs: Long,
    resultado: ResultadoModoEspera,
    gravacao: GravacaoMidi,
    versaoDoApp: String,
    aparelhoMidi: String?,
    pianoDesconectou: Boolean,
): ExecucaoSalva {
    val execucao = execucaoDoModoEspera(
        exercicio = exercicio,
        fase = fase,
        inicioEpochMs = inicioEpochMs,
        resultado = resultado,
        gravacao = gravacao,
        versaoDoApp = versaoDoApp,
        aparelhoMidi = aparelhoMidi,
        pianoDesconectou = pianoDesconectou,
        historicoDaFase = registrosPorFase(exercicio)[fase.numero].orEmpty(),
    )
    return execucao.salva(salvar(execucao))
}

/**
 * Salva uma tentativa da [fase] interrompida no meio pelo [motivo] (o piano desconectou, blocos se
 * perderam): ela **não conta** ([execucaoInterrompidaDoModoEspera]), mas os eventos brutos ficam
 * guardados (regra 5). O [resultadoAteAgora] é o das notas tocadas até a interrupção. Com
 * [salvarDoModoEspera], é a única forma de o app salvar. Comprime os eventos: fora da main thread.
 */
@OptIn(MontagemManualDaExecucao::class)
suspend fun RepositorioDeExecucoes.salvarInterrompidaDoModoEspera(
    exercicio: String,
    fase: Fase,
    inicioEpochMs: Long,
    resultadoAteAgora: ResultadoModoEspera,
    gravacao: GravacaoMidi,
    versaoDoApp: String,
    aparelhoMidi: String?,
    motivo: MotivoDeNaoContar,
): ExecucaoSalva {
    val execucao = execucaoInterrompidaDoModoEspera(
        exercicio = exercicio,
        fase = fase,
        inicioEpochMs = inicioEpochMs,
        resultadoAteAgora = resultadoAteAgora,
        gravacao = gravacao,
        versaoDoApp = versaoDoApp,
        aparelhoMidi = aparelhoMidi,
        motivo = motivo,
        historicoDaFase = registrosPorFase(exercicio)[fase.numero].orEmpty(),
    )
    return execucao.salva(salvar(execucao))
}
