package io.github.onofrematheus.piano.dados

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Os arquivos de dados do `:core` (`progression.json`), lidos uma vez em [io] (por padrão,
 * `Dispatchers.IO`: `Recursos.lerTexto` lê de dentro do APK) e guardados. Pode ser chamado da main
 * thread.
 */
class DadosDoNucleo(private val io: CoroutineDispatcher = Dispatchers.IO) {

    private val trava = Mutex()
    private var progressao: Progressao? = null

    /** As fases e os critérios de aprovação (PLANO §5). */
    suspend fun progressao(): Progressao = trava.withLock {
        progressao ?: withContext(io) { lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO)) }.also { progressao = it }
    }
}
