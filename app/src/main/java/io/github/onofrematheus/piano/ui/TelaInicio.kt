package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.precisaDeAjudaComOCabo

/**
 * Tela Início: estado do piano (com a ajuda do cabo enquanto ele não chega), o que o app faz por
 * enquanto, o botão Testar o piano e a versão instalada.
 */
@Composable
fun TelaInicio(estado: EstadoDoPiano, versao: String, aoTestarPiano: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
        )
        StatusDoPiano(estado)
        if (estado.precisaDeAjudaComOCabo()) AjudaComOCabo()
        Text(
            text = stringResource(R.string.inicio_o_que_faz),
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(onClick = aoTestarPiano) {
            Text(stringResource(R.string.inicio_testar_piano))
        }
        Text(
            text = stringResource(R.string.inicio_versao, versao),
            style = MaterialTheme.typography.bodyLarge,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.inicio_como_atualizar),
                style = MaterialTheme.typography.bodyLarge,
            )
            // Só o endereço é copiável (toque longo), para colar no navegador sem o rótulo.
            // De propósito não é link: o app não abre nada.
            SelectionContainer {
                Text(
                    text = stringResource(R.string.inicio_endereco_atualizacao),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
