package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.ExtrasDeTeste
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.nomeCientifico
import io.github.onofrematheus.piano.midi.FakeNoteSource
import kotlinx.coroutines.flow.Flow

/** Teclas brancas de C4 a C5 (MIDI 60 a 72). */
private val TECLAS_BRANCAS = listOf(60, 62, 64, 65, 67, 69, 71, 72)

/** Teclas pretas da mesma oitava. */
private val TECLAS_PRETAS = listOf(61, 63, 66, 68, 70)

/**
 * Teclado virtual da versão de teste: uma oitava (C4 a C5) e o pedal de sustentação, como botões
 * de texto. Segurar um botão abaixa a tecla (ou o pedal); soltar, solta.
 */
class TecladoVirtual(private val fonte: FakeNoteSource) : ExtrasDeTeste {

    override val eventos: Flow<MidiEvent> = fonte.eventos

    @Composable
    override fun Conteudo() {
        Column(
            modifier = Modifier.padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.teclado_virtual_titulo),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.teclado_virtual_instrucao),
                style = MaterialTheme.typography.bodyMedium,
            )
            FileiraDeTeclas(TECLAS_BRANCAS)
            FileiraDeTeclas(TECLAS_PRETAS)
            BotaoDeSegurar(
                texto = stringResource(R.string.teclado_virtual_pedal),
                aoAbaixar = { fonte.pedal(pressionado = true) },
                aoSoltar = { fonte.pedal(pressionado = false) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    private fun FileiraDeTeclas(notas: List<Int>) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (nota in notas) {
                BotaoDeSegurar(
                    texto = nomeCientifico(nota),
                    aoAbaixar = { fonte.abaixar(nota) },
                    aoSoltar = { fonte.soltar(nota) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Botão que avisa quando é pressionado e quando é solto (um clique comum só avisa no fim).
 * Se sair da tela ainda pressionado, avisa a soltura, para não deixar nota presa.
 */
@Composable
private fun BotaoDeSegurar(
    texto: String,
    aoAbaixar: () -> Unit,
    aoSoltar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interacoes = remember { MutableInteractionSource() }
    val abaixar by rememberUpdatedState(aoAbaixar)
    val soltar by rememberUpdatedState(aoSoltar)
    LaunchedEffect(interacoes) {
        var abaixado = false
        try {
            interacoes.interactions.collect { interacao ->
                if (interacao is PressInteraction.Press) {
                    abaixado = true
                    abaixar()
                } else if (abaixado && (interacao is PressInteraction.Release || interacao is PressInteraction.Cancel)) {
                    abaixado = false
                    soltar()
                }
            }
        } finally {
            if (abaixado) soltar()
        }
    }
    OutlinedButton(
        onClick = {},
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
        interactionSource = interacoes,
    ) {
        Text(text = texto, maxLines = 1, softWrap = false)
    }
}
