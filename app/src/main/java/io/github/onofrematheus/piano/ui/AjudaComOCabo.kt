package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.R

/** Itens da ajuda, na ordem em que aparecem. */
private val ITENS_DA_AJUDA = listOf(R.string.ajuda_porta, R.string.ajuda_cabo, R.string.ajuda_otg)

/**
 * Ajuda "Se o piano não aparecer:", com três itens curtos (porta, cabo, OTG). O Início a mostra
 * logo abaixo do status quando `EstadoDoPiano.precisaDeAjudaComOCabo()`. Testar o piano mostra só
 * uma dica curta, para não esconder a lista.
 */
@Composable
fun AjudaComOCabo(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.ajuda_titulo),
            style = MaterialTheme.typography.titleSmall,
        )
        for (item in ITENS_DA_AJUDA) {
            Row {
                Text(
                    text = stringResource(R.string.marcador_de_lista),
                    style = MaterialTheme.typography.bodyLarge,
                    // O leitor de tela lê só o texto do item, sem o marcador.
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clearAndSetSemantics {},
                )
                Text(
                    text = stringResource(item),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
