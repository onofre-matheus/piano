package io.github.onofrematheus.piano.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano

/** Uma linha de texto com o estado do piano; aparece no Início e em Testar o piano. */
@Composable
fun StatusDoPiano(estado: EstadoDoPiano, modifier: Modifier = Modifier) {
    val texto = when (estado) {
        EstadoDoPiano.NenhumPiano -> stringResource(R.string.piano_nenhum)
        is EstadoDoPiano.Conectado -> stringResource(R.string.piano_conectado, estado.nome)
        is EstadoDoPiano.Desconectado -> stringResource(R.string.piano_desconectado, estado.nomeAnterior)
        EstadoDoPiano.SemSuporteMidi -> stringResource(R.string.piano_sem_suporte)
    }
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        // O leitor de tela anuncia quando o piano conecta ou desconecta.
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
