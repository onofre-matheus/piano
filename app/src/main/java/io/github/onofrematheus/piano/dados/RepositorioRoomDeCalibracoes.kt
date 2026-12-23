package io.github.onofrematheus.piano.dados

import android.util.Log
import io.github.onofrematheus.piano.calibracao.CalibracoesObservaveis
import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.lerMedicaoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.paraJson
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * As calibrações do app ([CalibracoesObservaveis]), sobre o Room: só converte entre o modelo do
 * `:core` e as linhas da tabela `calibracao`. Tudo roda em [io] (por padrão, `Dispatchers.IO`): pode
 * ser chamado (e observado) da main thread.
 *
 * Uma linha que não pode ser lida (a medição corrompida, um valor impossível) é pulada, com um aviso
 * no log, e as outras seguem: uma linha ruim não derruba a lista nem a tela.
 */
class RepositorioRoomDeCalibracoes(
    private val dao: CalibracaoDao,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : CalibracoesObservaveis {

    override suspend fun salvar(calibracao: Calibracao): Long = withContext(io) {
        dao.inserir(
            CalibracaoEntidade(
                inicioEpochMs = calibracao.inicioEpochMs,
                atrasoNs = calibracao.atrasoNs,
                dispersaoNs = calibracao.dispersaoNs,
                cliquesCasados = calibracao.cliquesCasados,
                cliques = calibracao.cliques,
                saidaDeAudio = calibracao.saida.codigo,
                versaoDoApp = calibracao.versaoDoApp,
                versaoDasRegras = calibracao.versaoDasRegras,
                medicaoJson = calibracao.medicao.paraJson(),
            ),
        )
    }

    override suspend fun ultimasPorSaida(): List<CalibracaoSalva> = withContext(io) {
        dao.ultimasPorSaida().mapNotNull(::lida)
    }

    override fun observarUltimasPorSaida(): Flow<List<CalibracaoSalva>> =
        dao.observarUltimasPorSaida().map { linhas -> linhas.mapNotNull(::lida) }.flowOn(io)

    /** A [linha] no modelo do `:core`, ou `null` (com um aviso no log) se ela não pode ser lida. */
    private fun lida(linha: CalibracaoEntidade): CalibracaoSalva? =
        runCatching { paraOCore(linha) }
            .onFailure { Log.w(TAG, "Calibração ${linha.id} ignorada: não foi possível lê-la", it) }
            .getOrNull()

    private fun paraOCore(linha: CalibracaoEntidade): CalibracaoSalva = CalibracaoSalva(
        id = linha.id,
        calibracao = Calibracao(
            inicioEpochMs = linha.inicioEpochMs,
            atrasoNs = linha.atrasoNs,
            dispersaoNs = linha.dispersaoNs,
            cliquesCasados = linha.cliquesCasados,
            cliques = linha.cliques,
            saida = SaidaDeAudio.doCodigo(linha.saidaDeAudio),
            versaoDoApp = linha.versaoDoApp,
            versaoDasRegras = linha.versaoDasRegras,
            medicao = lerMedicaoDaCalibracao(linha.medicaoJson),
        ),
    )

    private companion object {
        const val TAG = "PianoCoach"
    }
}
