package io.github.onofrematheus.piano.dados

import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.sessao.Mundo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Os arquivos de dados do `:core` (o exercício, o `progression.json` e o `feedback_pt.json`), lidos
 * uma vez em [io] (por padrão, `Dispatchers.IO`: `Recursos.lerTexto` lê de dentro do APK) e
 * guardados. Pode ser chamado da main thread.
 */
class DadosDoNucleo(private val io: CoroutineDispatcher = Dispatchers.IO) {

    private val trava = Mutex()
    private var mundo: Mundo? = null

    /** O mundo 1 (Hanon nº 1): o exercício, as fases e os textos das telas das fases. */
    suspend fun mundo(): Mundo = trava.withLock {
        mundo ?: withContext(io) { Mundo.primeiro() }.also { mundo = it }
    }

    /** As fases e os critérios de aprovação (PLANO §5). */
    suspend fun progressao(): Progressao = mundo().progressao
}
