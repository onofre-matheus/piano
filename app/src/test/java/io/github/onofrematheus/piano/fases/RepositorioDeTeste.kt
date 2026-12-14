package io.github.onofrematheus.piano.fases

import io.github.onofrematheus.piano.core.execucao.Execucao
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.MontagemManualDaExecucao
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao

/**
 * As execuções numa lista em memória, como o Room as devolveria. Com [falhar], salvar dá erro; com
 * [falharDepoisDeSalvar], a próxima execução é salva, mas ler o progresso depois dela dá erro.
 */
class RepositorioDeTeste : RepositorioDeExecucoes {

    private val salvas = mutableListOf<Pair<Long, Execucao>>()

    var falhar = false

    var falharDepoisDeSalvar = false
    private var salvouParaFalhar = false

    /** As execuções salvas, na ordem. */
    val execucoes: List<ExecucaoSalva> get() = synchronized(salvas) { salvas.map { (id, e) -> e.salva(id) } }

    @MontagemManualDaExecucao
    override suspend fun salvar(execucao: Execucao): Long = synchronized(salvas) {
        check(!falhar) { "falha simulada ao salvar" }
        val id = salvas.size + 1L
        salvas += id to execucao
        if (falharDepoisDeSalvar) salvouParaFalhar = true
        id
    }

    override suspend fun historico(exercicio: String, fase: Int): List<ExecucaoSalva> =
        execucoes.filter { it.exercicio == exercicio && it.fase == fase }

    override suspend fun eventosBrutos(id: Long): ByteArray? =
        synchronized(salvas) { salvas.firstOrNull { it.first == id }?.second?.eventosBrutos }

    override suspend fun registrosPorFase(exercicio: String): Map<Int, List<RegistroDeExecucao>> =
        synchronized(salvas) {
            check(!salvouParaFalhar) { "falha simulada ao ler o progresso" }
            salvas.map { it.second }.filter { it.exercicio == exercicio }.groupBy({ it.fase }, { it.registro })
        }
}
