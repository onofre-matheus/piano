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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.LinhaDoMonitor
import io.github.onofrematheus.piano.core.midi.MonitorDeEventos
import io.github.onofrematheus.piano.core.midi.Pedal
import io.github.onofrematheus.piano.core.midi.nomeDaNota
import io.github.onofrematheus.piano.core.midi.precisaDeAjudaComOCabo

/** Abaixo desta altura (o celular deitado), o topo fica compacto e a instrução vai para a lista. */
private val ALTURA_DA_TELA_BAIXA = 480.dp

/**
 * Tela Testar o piano. No topo, fixos: título e status (e, com o celular em pé, a instrução).
 * Embaixo, a única parte que rola: a dica curta (quando o piano não chega), a instrução (com o
 * celular deitado), o [conteudoDeTeste] da versão de teste (o teclado virtual; na release, nada) e
 * a lista dos últimos eventos, o mais recente em cima. A tela fica acesa enquanto está aberta.
 *
 * A lista ([monitor]) vem do [TestarPianoViewModel], para sobreviver ao giro do celular.
 */
@Composable
fun TelaTestarPiano(
    estado: EstadoDoPiano,
    monitor: MonitorDeEventos,
    conteudoDeTeste: @Composable () -> Unit = {},
) {
    // O aluno toca olhando para as teclas: sem isto, o celular apagaria a tela no meio do teste.
    ManterTelaAcesa()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        // Lidos aqui, no escopo do BoxWithConstraints: dentro da Column, o maxHeight não é visível.
        val telaBaixa = maxHeight < ALTURA_DA_TELA_BAIXA
        val alturaMaximaDoTopo = maxHeight / 2
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Rede de segurança para letra muito grande: o topo nunca passa da metade da
                    // altura e, só nesse caso, rola por dentro. Com a letra normal ele cabe (no
                    // celular deitado, cerca de 1/3 da altura) e não rola.
                    .heightIn(max = alturaMaximaDoTopo)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 24.dp,
                        top = if (telaBaixa) 12.dp else 24.dp,
                        end = 24.dp,
                        bottom = if (telaBaixa) 8.dp else 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (telaBaixa) 4.dp else 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.testar_titulo),
                    style = if (telaBaixa) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
                )
                StatusDoPiano(estado, textoSemPiano = R.string.piano_nenhum_testar)
                if (!telaBaixa) Instrucao()
            }
            HorizontalDivider()
            // Sem chaves nos itens, de propósito: com a lista no topo, cada evento novo aparece à
            // vista.
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 24.dp,
                    top = if (telaBaixa) 8.dp else 16.dp,
                    end = 24.dp,
                    bottom = 24.dp,
                ),
            ) {
                if (estado.precisaDeAjudaComOCabo()) {
                    // Uma linha só: a ajuda não pode esconder a lista (as dicas completas ficam no
                    // Início).
                    item {
                        Text(
                            text = stringResource(R.string.testar_dica),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                }
                if (telaBaixa) item { Instrucao(Modifier.padding(bottom = 12.dp)) }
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
private fun Instrucao(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.testar_instrucao),
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier,
    )
}

/** Mantém a tela acesa enquanto este composable estiver na tela; ao sair, devolve o normal. */
@Composable
private fun ManterTelaAcesa() {
    val vista = LocalView.current
    DisposableEffect(vista) {
        vista.keepScreenOn = true
        onDispose { vista.keepScreenOn = false }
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
