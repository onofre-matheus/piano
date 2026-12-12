package io.github.onofrematheus.piano.ui

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.fases.TelaDasFases

/**
 * Tela Preparação: a fase, o que tocar no livro, como tocar e por onde começar; o estado do piano e
 * o Começar, que só funciona com o piano conectado. No topo, o aviso de que a última tentativa foi
 * encerrada (tempo ou tamanho), se foi.
 */
@Composable
fun TelaPreparacao(
    estado: EstadoDoPiano,
    preparacao: TelaDasFases.Preparacao,
    aoComecar: () -> Unit,
    aoVoltar: () -> Unit,
) {
    val texto = preparacao.texto
    ColunaDaTela {
        preparacao.aviso?.let { TextoDaTela(it) }
        Text(text = texto.titulo, style = MaterialTheme.typography.headlineSmall)
        Text(text = texto.maos, style = MaterialTheme.typography.titleMedium)
        texto.revisao?.let { TextoDaTela(it) }
        TextoDaTela(texto.oQueTocar)
        TextoDaTela(texto.semMetronomo)
        TextoDaTela(texto.contraTensao)
        TextoDaTela(texto.comece)
        PianoComAjuda(estado)
        Button(onClick = aoComecar, enabled = estado is EstadoDoPiano.Conectado) {
            Text(stringResource(R.string.botao_comecar))
        }
        OutlinedButton(onClick = aoVoltar) {
            Text(stringResource(R.string.botao_voltar))
        }
    }
}
