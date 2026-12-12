package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/** O [RepositorioDeExecucoes] dos testes do `:core`: uma lista em memória, na ordem em que foi salva. */
class RepositorioEmMemoria : RepositorioDeExecucoes {

    private val salvas = mutableListOf<Pair<Long, Execucao>>()

    @MontagemManualDaExecucao
    override suspend fun salvar(execucao: Execucao): Long {
        val id = salvas.size + 1L
        salvas += id to execucao
        return id
    }

    override suspend fun historico(exercicio: String, fase: Int): List<ExecucaoSalva> =
        salvas.filter { (_, e) -> e.exercicio == exercicio && e.fase == fase }.map { (id, e) -> e.salva(id) }

    override suspend fun eventosBrutos(id: Long): ByteArray? = salvas.firstOrNull { it.first == id }?.second?.eventosBrutos

    override suspend fun registrosPorFase(exercicio: String): Map<Int, List<RegistroDeExecucao>> =
        salvas.map { it.second }.filter { it.exercicio == exercicio }.groupBy({ it.fase }, { it.registro })
}

/**
 * Roda [bloco] até o fim na thread do teste. Serve às funções `suspend` que não suspendem de fato
 * (como as do [RepositorioEmMemoria]), sem precisar da biblioteca de corrotinas no `:core`.
 */
fun <T> rodar(bloco: suspend () -> T): T {
    var resultado: Result<T>? = null
    bloco.startCoroutine(Continuation(EmptyCoroutineContext) { resultado = it })
    return checkNotNull(resultado) { "o bloco suspendeu; use um repositório que não suspenda" }.getOrThrow()
}
