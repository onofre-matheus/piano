package io.github.onofrematheus.piano.dados

import io.github.onofrematheus.piano.core.execucao.Execucao
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.MetadadosDaExecucao
import io.github.onofrematheus.piano.core.execucao.MontagemManualDaExecucao
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.execucao.lerResumoDoModoEspera
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * O [RepositorioDeExecucoes] do app, sobre o Room. Só converte entre o modelo do `:core` e as linhas
 * da tabela; as regras (veredito, conclusão da fase, progresso, resumo) são do `:core`. Tudo roda em
 * [io] (por padrão, `Dispatchers.IO`), inclusive ler e escrever o JSON do resumo: pode ser chamado da
 * main thread.
 */
class RepositorioRoom(
    private val dao: ExecucaoDao,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : RepositorioDeExecucoes {

    /**
     * Recusa ([IllegalArgumentException]) eventos brutos acima de [MAXIMO_DE_BYTES_DOS_EVENTOS_BRUTOS]:
     * o banco os guardaria, mas [eventosBrutos] não conseguiria lê-los de volta.
     */
    @MontagemManualDaExecucao
    override suspend fun salvar(execucao: Execucao): Long = withContext(io) {
        val tamanho = execucao.eventosBrutos.size
        require(tamanho <= MAXIMO_DE_BYTES_DOS_EVENTOS_BRUTOS) {
            "Execução não salva: os eventos brutos têm $tamanho bytes, e o banco só devolve até " +
                "$MAXIMO_DE_BYTES_DOS_EVENTOS_BRUTOS por execução (a CursorWindow do Android tem cerca de 2 MB)."
        }
        dao.inserir(
            ExecucaoEntidade(
                exercicio = execucao.exercicio,
                fase = execucao.fase,
                inicioEpochMs = execucao.inicioEpochMs,
                situacao = execucao.situacao.codigo,
                concluiuAFase = execucao.concluiuAFase,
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
                situacao = SituacaoDaExecucao.doCodigo(linha.situacao),
                concluiuAFase = linha.concluiuAFase,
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

    override suspend fun registrosPorFase(exercicio: String): Map<Int, List<RegistroDeExecucao>> = withContext(io) {
        dao.registros(exercicio).groupBy(
            { it.fase },
            { RegistroDeExecucao(SituacaoDaExecucao.doCodigo(it.situacao), it.concluiuAFase) },
        )
    }

    companion object {
        /**
         * Os eventos brutos de uma execução vão numa linha só, e o Android lê cada linha numa
         * `CursorWindow` de cerca de 2 MB: acima disso, ler a linha lança `SQLiteBlobTooBigException`.
         * 1,8 MB deixa folga para as outras colunas. O `FormatoMidiBruto` já fica abaixo disso (no
         * máximo 1,5 MiB descomprimido); esta é a segunda barreira, no lugar em que o limite existe.
         */
        const val MAXIMO_DE_BYTES_DOS_EVENTOS_BRUTOS = 1_800_000
    }
}
