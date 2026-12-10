package io.github.onofrematheus.piano

import androidx.compose.runtime.Composable
import io.github.onofrematheus.piano.core.midi.MidiEvent
import kotlinx.coroutines.flow.Flow

/**
 * O que só a versão de teste (build debug) acrescenta ao app: hoje, o teclado virtual na tela
 * Testar o piano.
 *
 * A instância vem de `criarExtrasDeTeste()`, que existe em dois arquivos com o mesmo nome:
 * `src/debug/.../ExtrasDaVariante.kt` (teclado virtual) e `src/release/.../ExtrasDaVariante.kt`
 * (nada). Assim o APK de release não contém nenhum código de teste; o CI confere isso.
 */
interface ExtrasDeTeste {

    /** Eventos que entram na lista de Testar o piano junto com os do piano. */
    val eventos: Flow<MidiEvent>

    /**
     * Conteúdo extra da tela Testar o piano: na parte que rola, logo antes dos eventos (depois da
     * dica curta e, com o celular deitado, da instrução, quando elas aparecem).
     */
    @Composable
    fun Conteudo()
}
