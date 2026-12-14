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
import io.github.onofrematheus.piano.core.feedback.CabecalhoDaFase
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.fases.TelaDasFases

/**
 * Tela Tocando: a fase e as mãos, a repetição, a nota que o app espera ("Nota 3 de 8") e uma linha de
 * aviso, na mesma letra grande, e o Parar. O aviso de tecla errada fica até a próxima nota certa. A
 * tela fica acesa. Sem teclado, sem partitura, sem animação, sem cor nem som: o aluno olha o livro.
 */
@Composable
fun TelaTocando(tocando: TelaDasFases.Tocando, aoParar: () -> Unit) {
    ManterTelaAcesa()
    ColunaDaTela {
        Cabecalho(tocando.cabecalho)
        Text(text = tocando.repeticao, style = MaterialTheme.typography.headlineSmall)
        Text(text = tocando.posicao, style = MaterialTheme.typography.headlineSmall)
        // A linha fica reservada (três linhas, o maior aviso numa tela estreita) mesmo vazia: o Parar
        // não pula quando o aviso some ou muda.
        Text(
            text = tocando.aviso.orEmpty(),
            style = MaterialTheme.typography.headlineSmall,
            minLines = 3,
            // O leitor de tela anuncia o aviso quando ele muda.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(onClick = aoParar) {
            Text(stringResource(R.string.botao_parar))
        }
    }
}

/** O topo das telas da execução, igual ao da Preparação: "Fase 1 · Reconhecimento" e, embaixo, "Mão direita". */
@Composable
private fun Cabecalho(cabecalho: CabecalhoDaFase) {
    Text(text = cabecalho.titulo, style = MaterialTheme.typography.headlineSmall)
    Text(text = cabecalho.maos, style = MaterialTheme.typography.titleMedium)
}

/** A execução terminou e está sendo salva (um instante); logo vem o relatório. */
@Composable
fun TelaSalvando(salvando: TelaDasFases.Salvando) {
    ManterTelaAcesa()
    ColunaDaTela {
        Cabecalho(salvando.cabecalho)
        TextoDaTela(stringResource(R.string.tocando_salvando))
    }
}

/**
 * A execução foi interrompida (o piano desconectou, ou parte do que foi tocado não chegou): o texto
 * do professor, a linha do estado do piano (sem a ajuda do cabo, para não esconder o texto) e o
 * Começar de novo, que só funciona com o piano de volta. A tela continua acesa: o aluno está ao piano.
 */
@Composable
fun TelaInterrompida(
    interrompida: TelaDasFases.Interrompida,
    estado: EstadoDoPiano,
    aoComecarDeNovo: () -> Unit,
    aoVoltarAoInicio: () -> Unit,
) {
    ManterTelaAcesa()
    ColunaDaTela {
        Cabecalho(interrompida.cabecalho)
        TextoDaTela(interrompida.texto)
        if (interrompida.naoGuardou) TextoDaTela(stringResource(R.string.tocando_nao_guardou))
        StatusDoPiano(estado)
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
        Cabecalho(naoSalvou.cabecalho)
        TextoDaTela(stringResource(R.string.tocando_nao_salvou))
        OutlinedButton(onClick = aoVoltarAoInicio) {
            Text(stringResource(R.string.botao_voltar_ao_inicio))
        }
    }
}

/** A execução foi salva, mas o relatório não pôde ser montado: o progresso aparece no Início. */
@Composable
fun TelaSemRelatorio(semRelatorio: TelaDasFases.SemRelatorio, aoVoltarAoInicio: () -> Unit) {
    ColunaDaTela {
        Cabecalho(semRelatorio.cabecalho)
        TextoDaTela(stringResource(R.string.tocando_sem_relatorio))
        Button(onClick = aoVoltarAoInicio) {
            Text(stringResource(R.string.botao_voltar_ao_inicio))
        }
    }
}
