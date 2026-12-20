package io.github.onofrematheus.piano.dados

import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes
import io.github.onofrematheus.piano.core.calibracao.lerMedicaoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.paraJson
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * O [RepositorioDeCalibracoes] do app, sobre o Room: só converte entre o modelo do `:core` e as
 * linhas da tabela `calibracao`. Tudo roda em [io] (por padrão, `Dispatchers.IO`): pode ser chamado
 * da main thread.
 */
class RepositorioRoomDeCalibracoes(
    private val dao: CalibracaoDao,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : RepositorioDeCalibracoes {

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

    override suspend fun ultima(): CalibracaoSalva? = withContext(io) {
        dao.ultima()?.let { linha ->
            CalibracaoSalva(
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
        }
    }
}
