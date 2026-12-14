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
 * Tela Preparação: a fase, o que tocar no livro, o que é preciso para passar de fase, que o app espera
 * a nota certa e como tocar; o estado do piano, a linha "Quando estiver pronto, toque em Começar." e o
 * Começar, que só funciona com o piano conectado. No topo, o aviso de que a última tentativa foi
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
        texto.paraAprovar?.let { TextoDaTela(it) }
        TextoDaTela(texto.semMetronomo)
        TextoDaTela(texto.seErrar)
        TextoDaTela(texto.contraTensao)
        PianoComAjuda(estado)
        TextoDaTela(texto.quandoPronto)
        Button(onClick = aoComecar, enabled = estado is EstadoDoPiano.Conectado) {
            Text(stringResource(R.string.botao_comecar))
        }
        OutlinedButton(onClick = aoVoltar) {
            Text(stringResource(R.string.botao_voltar))
        }
    }
}
