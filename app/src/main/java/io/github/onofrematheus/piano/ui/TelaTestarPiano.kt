package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor
import io.github.onofrematheus.piano.core.midi.MonitorDeEventos
import io.github.onofrematheus.piano.core.midi.Pedal
import io.github.onofrematheus.piano.core.midi.nomeDaNota
import io.github.onofrematheus.piano.core.midi.precisaDeAjudaComOCabo

/**
 * Tela Testar o piano. No topo, fixos: título, status e instrução. Embaixo, a parte que rola: a
 * ajuda do cabo (quando o piano não chega), o [conteudoDeTeste] da versão de teste (o teclado
 * virtual; na release, nada) e a lista dos últimos eventos, o mais recente em cima.
 *
 * A lista ([monitor]) vem do [TestarPianoViewModel], para sobreviver ao giro do celular.
 */
@Composable
fun TelaTestarPiano(
    estado: EstadoDoPiano,
    monitor: MonitorDeEventos,
    conteudoDeTeste: @Composable () -> Unit = {},
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        // O topo fica fixo, mas nunca passa da metade da altura: com letra grande ou o celular
        // deitado, ele rola por dentro e a lista continua com espaço.
        val alturaMaximaDoTopo = maxHeight / 2
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = alturaMaximaDoTopo)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.testar_titulo),
                    style = MaterialTheme.typography.headlineMedium,
                )
                StatusDoPiano(estado)
                Text(
                    text = stringResource(R.string.testar_instrucao),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            HorizontalDivider()
            // Sem chaves nos itens, de propósito: com a lista no topo, cada evento novo aparece à
            // vista.
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 24.dp),
            ) {
                if (estado.precisaDeAjudaComOCabo()) {
                    item { AjudaComOCabo(Modifier.padding(bottom = 16.dp)) }
                }
                item { conteudoDeTeste() }
                if (monitor.linhas.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.testar_nenhum_evento),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                } else {
                    items(monitor.linhas) { linha ->
                        Text(
                            text = textoDaLinha(linha),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun textoDaLinha(linha: LinhaDoMonitor): String = when (linha) {
    is LinhaDoMonitor.NotaTocada -> stringResource(R.string.evento_nota_tocada, nomeDaNota(linha.nota), linha.forca)
    is LinhaDoMonitor.NotaSolta -> stringResource(R.string.evento_nota_solta, nomeDaNota(linha.nota))
    is LinhaDoMonitor.MudancaDePedal -> stringResource(
        if (linha.pressionado) R.string.evento_pedal_pressionado else R.string.evento_pedal_solto,
        stringResource(nomeDoPedal(linha.pedal)),
    )
    is LinhaDoMonitor.OutroControle -> stringResource(R.string.evento_outro_controle, linha.numero, linha.valor)
    LinhaDoMonitor.PianoConectado -> stringResource(R.string.marco_piano_conectado)
    LinhaDoMonitor.PianoConectadoDeNovo -> stringResource(R.string.marco_piano_conectado_de_novo)
    LinhaDoMonitor.PianoDesconectado -> stringResource(R.string.marco_piano_desconectado)
}

/** Recurso de texto com o nome do [pedal]. */
private fun nomeDoPedal(pedal: Pedal): Int = when (pedal) {
    Pedal.SUSTENTACAO -> R.string.pedal_sustentacao
    Pedal.TONAL -> R.string.pedal_tonal
    Pedal.SUAVE -> R.string.pedal_suave
}
