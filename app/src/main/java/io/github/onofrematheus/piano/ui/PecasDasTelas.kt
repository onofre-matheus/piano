package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.precisaDeAjudaComOCabo

/** A coluna das telas de texto: rola se não couber, longe das bordas e das barras do sistema. */
@Composable
internal fun ColunaDaTela(conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = conteudo,
    )
}

/** Um parágrafo de texto corrido. */
@Composable
internal fun TextoDaTela(texto: String, modifier: Modifier = Modifier) {
    Text(text = texto, style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}

/** O estado do piano e, se ele não está chegando, a ajuda do cabo (o "veja as dicas abaixo"). */
@Composable
internal fun PianoComAjuda(estado: EstadoDoPiano) {
    StatusDoPiano(estado)
    if (estado.precisaDeAjudaComOCabo()) AjudaComOCabo()
}
