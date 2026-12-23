package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes
import kotlinx.coroutines.flow.Flow

/**
 * As calibrações do app: as do `:core` e, para o Início se atualizar sozinho (uma calibração guardada
 * enquanto ele já está à vista), as últimas de cada saída do som como um `Flow`. O `Flow` fica no
 * `:app` porque o `:core` não usa coroutines.
 */
interface CalibracoesObservaveis : RepositorioDeCalibracoes {

    /** As últimas de cada saída do som (como [ultimasPorSaida]), de novo a cada calibração guardada. Pode falhar ao ler. */
    fun observarUltimasPorSaida(): Flow<List<CalibracaoSalva>>
}
