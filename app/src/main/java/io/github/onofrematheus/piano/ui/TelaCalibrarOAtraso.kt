package io.github.onofrematheus.piano.ui

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.calibracao.TelaDaCalibracao
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano

/**
 * Tela Calibrar o atraso: as instruções e o Começar (só com o piano conectado), com o aviso de volume
 * de mídia baixo logo acima; durante a calibração, uma linha que muda só uma vez (no último clique da
 * contagem) e o Parar; no fim, o atraso medido ou por que não mediu, com Calibrar de novo e Voltar.
 * Só texto: nada pisca no ritmo, o único som é o clique do metrônomo. A tela fica acesa enquanto o
 * metrônomo toca.
 */
@Composable
fun TelaCalibrarOAtraso(
    estado: EstadoDoPiano,
    calibracao: TelaDaCalibracao,
    aoComecar: () -> Unit,
    aoParar: () -> Unit,
    aoVoltar: () -> Unit,
) {
    val conectado = estado is EstadoDoPiano.Conectado
    ColunaDaTela {
        Text(
            text = stringResource(R.string.calibrar_titulo),
            style = MaterialTheme.typography.headlineMedium,
        )
        when (calibracao) {
            TelaDaCalibracao.Carregando -> PianoComAjuda(estado)
            is TelaDaCalibracao.Pronta -> {
                PianoComAjuda(estado)
                calibracao.aviso?.let { TextoDaTela(it) }
                calibracao.atual?.let { Text(text = it, style = MaterialTheme.typography.titleMedium) }
                TextoDaTela(calibracao.texto.paraQue)
                TextoDaTela(calibracao.texto.como)
                TextoDaTela(calibracao.texto.volume)
                TextoDaTela(calibracao.texto.bluetooth)
                calibracao.volumeBaixo?.let { AvisoDeVolume(it) }
                Button(onClick = aoComecar, enabled = conectado) {
                    Text(stringResource(R.string.botao_comecar))
                }
                OutlinedButton(onClick = aoVoltar) {
                    Text(stringResource(R.string.botao_voltar))
                }
            }
            is TelaDaCalibracao.Ouvindo -> {
                // As mãos estão no piano: sem isto, o celular poderia apagar a tela no meio.
                ManterTelaAcesa()
                StatusDoPiano(estado)
                Text(
                    text = calibracao.fase,
                    style = MaterialTheme.typography.titleLarge,
                    // O leitor de tela anuncia a troca da contagem para o tocar junto.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextoDaTela(calibracao.durante)
                OutlinedButton(onClick = aoParar) {
                    Text(stringResource(R.string.botao_parar))
                }
            }
            TelaDaCalibracao.Salvando -> {
                ManterTelaAcesa()
                TextoDaTela(stringResource(R.string.calibrar_guardando))
            }
            is TelaDaCalibracao.Medida -> {
                Text(text = calibracao.texto.atraso, style = MaterialTheme.typography.titleLarge)
                calibracao.texto.saida?.let { TextoDaTela(it) }
                TextoDaTela(calibracao.texto.variacao)
                TextoDaTela(calibracao.texto.guardado)
                PianoComAjuda(estado)
                Button(onClick = aoVoltar) {
                    Text(stringResource(R.string.botao_voltar))
                }
                OutlinedButton(onClick = aoComecar, enabled = conectado) {
                    Text(stringResource(R.string.botao_calibrar_de_novo))
                }
            }
            is TelaDaCalibracao.NaoMedida -> {
                calibracao.titulo?.let { Text(text = it, style = MaterialTheme.typography.titleLarge) }
                TextoDaTela(calibracao.motivo)
                calibracao.continuaValendo?.let { TextoDaTela(it) }
                PianoComAjuda(estado)
                calibracao.volumeBaixo?.let { AvisoDeVolume(it) }
                Button(onClick = aoComecar, enabled = conectado) {
                    Text(stringResource(R.string.botao_calibrar_de_novo))
                }
                OutlinedButton(onClick = aoVoltar) {
                    Text(stringResource(R.string.botao_voltar))
                }
            }
            TelaDaCalibracao.NaoAbriu -> {
                TextoDaTela(stringResource(R.string.calibrar_nao_abriu))
                OutlinedButton(onClick = aoVoltar) {
                    Text(stringResource(R.string.botao_voltar))
                }
            }
        }
    }
}

/** O aviso de volume de mídia baixo, logo acima do botão que começa a calibração. O leitor de tela o anuncia quando aparece. */
@Composable
private fun AvisoDeVolume(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
