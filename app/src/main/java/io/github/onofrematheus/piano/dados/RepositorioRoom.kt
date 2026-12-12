package io.github.onofrematheus.piano.dados

import io.github.onofrematheus.piano.core.execucao.Execucao
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.MetadadosDaExecucao
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.execucao.lerResumoDoModoEspera
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * O [RepositorioDeExecucoes] do app, sobre o Room. Só converte entre o modelo do `:core` e as linhas
 * da tabela; as regras (aprovação, progresso, resumo) são do `:core`. Tudo roda em [io] (por padrão,
 * `Dispatchers.IO`), inclusive ler e escrever o JSON do resumo: pode ser chamado da main thread.
 */
class RepositorioRoom(
    private val dao: ExecucaoDao,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : RepositorioDeExecucoes {

    override suspend fun salvar(execucao: Execucao): Long = withContext(io) {
        dao.inserir(
            ExecucaoEntidade(
                exercicio = execucao.exercicio,
                fase = execucao.fase,
                inicioEpochMs = execucao.inicioEpochMs,
                aprovada = execucao.aprovada,
                acertoPrimeira = execucao.acertoPrimeira,
                resumoJson = execucao.resumo.paraJson(),
                eventosBrutos = execucao.eventosBrutos,
                versaoDoApp = execucao.metadados.versaoDoApp,
                aparelhoMidi = execucao.metadados.aparelhoMidi,
                versaoDoFormato = execucao.metadados.versaoDoFormato,
                versaoDasRegras = execucao.metadados.versaoDasRegras,
                blocosPerdidos = execucao.metadados.blocosPerdidos,
            ),
        )
    }

    override suspend fun historico(exercicio: String, fase: Int): List<ExecucaoSalva> = withContext(io) {
        dao.historico(exercicio, fase).map { linha ->
            ExecucaoSalva(
                id = linha.id,
                exercicio = linha.exercicio,
                fase = linha.fase,
                inicioEpochMs = linha.inicioEpochMs,
                aprovada = linha.aprovada,
                resumo = lerResumoDoModoEspera(linha.resumoJson),
                metadados = MetadadosDaExecucao(
                    versaoDoApp = linha.versaoDoApp,
                    aparelhoMidi = linha.aparelhoMidi,
                    versaoDoFormato = linha.versaoDoFormato,
                    versaoDasRegras = linha.versaoDasRegras,
                    blocosPerdidos = linha.blocosPerdidos,
                ),
            )
        }
    }

    override suspend fun eventosBrutos(id: Long): ByteArray? = withContext(io) { dao.eventosBrutos(id) }

    override suspend fun aprovacoesPorFase(exercicio: String): Map<Int, List<Boolean>> = withContext(io) {
        dao.aprovacoes(exercicio).groupBy({ it.fase }, { it.aprovada })
    }
}
