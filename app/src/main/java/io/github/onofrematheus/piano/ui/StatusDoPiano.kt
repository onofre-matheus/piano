package io.github.onofrematheus.piano.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.eProblema

/**
 * Uma linha de texto com o estado do piano; aparece no Início e em Testar o piano. Os problemas
 * (desconectado, falha ao abrir, sem suporte) ficam na cor de erro do tema; o resto, inclusive
 * "nenhum piano", na cor normal.
 *
 * [textoSemPiano] é o texto de "nenhum piano", que diz onde estão as dicas em cada tela.
 */
@Composable
fun StatusDoPiano(
    estado: EstadoDoPiano,
    modifier: Modifier = Modifier,
    textoSemPiano: Int = R.string.piano_nenhum,
) {
    val texto = when (estado) {
        EstadoDoPiano.NenhumPiano -> stringResource(textoSemPiano)
        is EstadoDoPiano.Conectado -> stringResource(R.string.piano_conectado, nomeOuGenerico(estado.nome))
        is EstadoDoPiano.Desconectado ->
            stringResource(R.string.piano_desconectado, nomeOuGenerico(estado.nomeAnterior))
        is EstadoDoPiano.FalhaAoAbrir -> stringResource(R.string.piano_falha_ao_abrir, nomeOuGenerico(estado.nome))
        EstadoDoPiano.SemSuporteMidi -> stringResource(R.string.piano_sem_suporte)
    }
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        color = if (estado.eProblema()) MaterialTheme.colorScheme.error else Color.Unspecified,
        // O leitor de tela anuncia quando o piano conecta ou desconecta.
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** O nome que o aparelho informou ou, se ele não informou nenhum, o texto genérico. */
@Composable
private fun nomeOuGenerico(nome: String?): String = nome ?: stringResource(R.string.aparelho_sem_nome)
