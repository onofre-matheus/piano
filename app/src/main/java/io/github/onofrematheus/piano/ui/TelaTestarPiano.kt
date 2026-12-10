package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

/**
 * Tela Testar o piano: status, instrução e a lista dos últimos eventos, o mais recente em cima.
 * A lista ([monitor]) vem do [TestarPianoViewModel], para sobreviver ao giro do celular.
 * [conteudoDeTeste] é o que a versão de teste acrescenta (o teclado virtual); na release, nada.
 */
@Composable
fun TelaTestarPiano(
    estado: EstadoDoPiano,
    monitor: MonitorDeEventos,
    conteudoDeTeste: @Composable () -> Unit = {},
) {
    // Uma única lista rolável: com letra grande ou o celular deitado, nada fica escondido.
    // Sem chaves nos itens, de propósito: com a lista no topo, cada evento novo aparece à vista.
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentPadding = PaddingValues(24.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.testar_titulo),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        item { StatusDoPiano(estado, Modifier.padding(bottom = 16.dp)) }
        item {
            Text(
                text = stringResource(R.string.testar_instrucao),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 16.dp),
            )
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
