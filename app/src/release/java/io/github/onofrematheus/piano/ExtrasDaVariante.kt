package io.github.onofrematheus.piano

import android.content.Context
import androidx.compose.runtime.Composable
import io.github.onofrematheus.piano.core.midi.MidiEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Release: sem extras de teste. O teclado virtual existe só na build debug
 * (`src/debug/.../ExtrasDaVariante.kt`, com a mesma função).
 */
@Suppress("UNUSED_PARAMETER") // mesma assinatura da versão de src/debug, que usa o contexto
fun criarExtrasDeTeste(contexto: Context): ExtrasDeTeste = SemExtrasDeTeste

private object SemExtrasDeTeste : ExtrasDeTeste {
    override val eventos: Flow<MidiEvent> = emptyFlow()

    @Composable
    override fun Conteudo() {
        // Nada a mostrar na release.
    }
}
