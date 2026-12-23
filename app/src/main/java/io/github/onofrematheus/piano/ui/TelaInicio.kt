package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.feedback.TextoDoInicio
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.precisaDeAjudaComOCabo
import io.github.onofrematheus.piano.fases.TelaDasFases

/**
 * Tela Início: estado do piano (com a ajuda do cabo enquanto ele não chega), o bloco "Hoje" (a fase
 * atual e o botão "Abrir a fase N") ou, com todas as fases concluídas, o bloco "Revisão" (um botão
 * "Revisar a fase N" por fase), os botões Testar o piano e Calibrar o atraso, a linha do atraso
 * calibrado e a versão instalada.
 */
@Composable
fun TelaInicio(
    estado: EstadoDoPiano,
    inicio: TelaDasFases.Inicio,
    versao: String,
    aoAbrirFase: (Int) -> Unit,
    aoTestarPiano: () -> Unit,
    aoCalibrar: () -> Unit,
) {
    ColunaDaTela {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
        )
        StatusDoPiano(estado)
        if (estado.precisaDeAjudaComOCabo()) AjudaComOCabo()
        if (inicio.falhou) TextoDaTela(stringResource(R.string.inicio_nao_abriu))
        // O título só aparece com o bloco: antes de carregar, ainda não se sabe se é "Hoje" ou "Revisão".
        inicio.hoje?.let { hoje ->
            Text(
                text = stringResource(if (hoje.todasConcluidas != null) R.string.inicio_revisao else R.string.inicio_hoje),
                style = MaterialTheme.typography.titleLarge,
            )
            BlocoHoje(hoje, aoAbrirFase)
        }
        OutlinedButton(onClick = aoTestarPiano) {
            Text(stringResource(R.string.inicio_testar_piano))
        }
        OutlinedButton(onClick = aoCalibrar) {
            Text(stringResource(R.string.inicio_calibrar_atraso))
        }
        // "Atraso calibrado: 42 ms depois do clique (…)." ou um "ainda não calibrado"; nada enquanto carrega.
        inicio.atraso?.let { TextoDaTela(it) }
        Text(
            text = stringResource(R.string.inicio_versao, versao),
            style = MaterialTheme.typography.bodyLarge,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.inicio_como_atualizar),
                style = MaterialTheme.typography.bodyLarge,
            )
            // Só o endereço é copiável (toque longo), para colar no navegador sem o rótulo.
            // De propósito não é link: o app não abre nada.
            SelectionContainer {
                Text(
                    text = stringResource(R.string.inicio_endereco_atualizacao),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

/** "Mundo 1 · Hanon nº 1", a fase atual com o "Abrir a fase N" ou, com todas concluídas, um "Revisar a fase N" por fase. */
@Composable
private fun BlocoHoje(hoje: TextoDoInicio, aoAbrirFase: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextoDaTela(hoje.mundo)
        hoje.faseAtual?.let { fase ->
            Text(text = fase.texto, style = MaterialTheme.typography.titleMedium)
            hoje.maos?.let { TextoDaTela(it) }
            hoje.progresso?.let { TextoDaTela(it) }
            Button(onClick = { aoAbrirFase(fase.numero) }) {
                Text(stringResource(R.string.botao_abrir_fase, fase.numero))
            }
        }
        hoje.todasConcluidas?.let { TextoDaTela(it) }
        for (numero in hoje.revisar) {
            OutlinedButton(onClick = { aoAbrirFase(numero) }) {
                Text(stringResource(R.string.botao_revisar_fase, numero))
            }
        }
    }
}
