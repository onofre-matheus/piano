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
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.fases.TelaDasFases

/**
 * Tela Tocando: a fase e as mãos, a repetição e uma linha de aviso discreto, e o Parar. A tela fica
 * acesa. Sem teclado, sem partitura, sem animação: o aluno olha o livro.
 */
@Composable
fun TelaTocando(tocando: TelaDasFases.Tocando, aoParar: () -> Unit) {
    ManterTelaAcesa()
    ColunaDaTela {
        Text(text = tocando.titulo, style = MaterialTheme.typography.titleMedium)
        Text(text = tocando.repeticao, style = MaterialTheme.typography.headlineSmall)
        // A linha fica reservada (duas linhas) mesmo vazia: o Parar não pula quando o aviso some.
        Text(
            text = tocando.aviso.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            minLines = 2,
            // O leitor de tela anuncia o aviso quando ele muda.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(onClick = aoParar) {
            Text(stringResource(R.string.botao_parar))
        }
    }
}

/** A execução terminou e está sendo salva (um instante); logo vem o relatório. */
@Composable
fun TelaSalvando(salvando: TelaDasFases.Salvando) {
    ManterTelaAcesa()
    ColunaDaTela {
        Text(text = salvando.titulo, style = MaterialTheme.typography.titleMedium)
        TextoDaTela(stringResource(R.string.tocando_salvando))
    }
}

/**
 * A execução foi interrompida (o piano desconectou, ou parte do que foi tocado não chegou): o texto
 * do professor, o estado do piano e o Começar de novo, que só funciona com o piano de volta.
 */
@Composable
fun TelaInterrompida(
    interrompida: TelaDasFases.Interrompida,
    estado: EstadoDoPiano,
    aoComecarDeNovo: () -> Unit,
    aoVoltarAoInicio: () -> Unit,
) {
    ColunaDaTela {
        Text(text = interrompida.titulo, style = MaterialTheme.typography.titleMedium)
        TextoDaTela(interrompida.texto)
        if (interrompida.naoGuardou) TextoDaTela(stringResource(R.string.tocando_nao_guardou))
        PianoComAjuda(estado)
        Button(onClick = aoComecarDeNovo, enabled = estado is EstadoDoPiano.Conectado) {
            Text(stringResource(R.string.botao_comecar_de_novo))
        }
        OutlinedButton(onClick = aoVoltarAoInicio) {
            Text(stringResource(R.string.botao_voltar_ao_inicio))
        }
    }
}

/** A execução terminou, mas não foi possível salvá-la. */
@Composable
fun TelaNaoSalvou(naoSalvou: TelaDasFases.NaoSalvou, aoVoltarAoInicio: () -> Unit) {
    ColunaDaTela {
        Text(text = naoSalvou.titulo, style = MaterialTheme.typography.titleMedium)
        TextoDaTela(stringResource(R.string.tocando_nao_salvou))
        OutlinedButton(onClick = aoVoltarAoInicio) {
            Text(stringResource(R.string.botao_voltar_ao_inicio))
        }
    }
}
