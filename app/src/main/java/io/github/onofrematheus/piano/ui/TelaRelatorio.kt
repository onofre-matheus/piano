package io.github.onofrematheus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.fases.TelaDasFases

/**
 * Tela Relatório: o veredito, as notas de primeira, quanto aprova e onde errou, a dica principal (ou a
 * sugestão de consolidar) e até duas outras, o volume dos dedos (só referência, na aprovada), os
 * comentários e o progresso. Só texto, sem cor de vitória. Os botões:
 * - a execução concluiu a fase e há uma próxima: "Ir para a fase N" (principal) e De novo;
 * - nos outros casos: De novo (principal) e Voltar ao Início.
 * O De novo (a mesma fase, direto no Tocando) só funciona com o piano conectado. A tela fica acesa:
 * o aluno está ao piano, lendo o relatório antes de tocar de novo.
 */
@Composable
fun TelaRelatorio(
    tela: TelaDasFases.Relatorio,
    estado: EstadoDoPiano,
    aoDeNovo: () -> Unit,
    aoIrParaAProximaFase: () -> Unit,
    aoVoltarAoInicio: () -> Unit,
) {
    ManterTelaAcesa()
    val relatorio = tela.relatorio
    ColunaDaTela {
        Text(text = relatorio.fase, style = MaterialTheme.typography.titleMedium)
        Text(text = relatorio.titulo, style = MaterialTheme.typography.headlineSmall)
        Paragrafos(relatorio.resumo)
        relatorio.dicaPrincipal?.let { dica ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = stringResource(R.string.relatorio_dica_principal), style = MaterialTheme.typography.titleSmall)
                TextoDaTela(dica)
            }
        }
        if (relatorio.outrasDicas.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = stringResource(R.string.relatorio_tambem), style = MaterialTheme.typography.titleSmall)
                Paragrafos(relatorio.outrasDicas)
            }
        }
        Paragrafos(relatorio.volume)
        Paragrafos(relatorio.comentarios)
        Paragrafos(relatorio.progresso)
        // O De novo precisa do piano: sem ele, o estado diz por quê.
        val conectado = estado is EstadoDoPiano.Conectado
        if (!conectado) PianoComAjuda(estado)
        val proxima = relatorio.proximaFase
        if (proxima != null) {
            Button(onClick = aoIrParaAProximaFase) {
                Text(stringResource(R.string.botao_ir_para_fase, proxima))
            }
            OutlinedButton(onClick = aoDeNovo, enabled = conectado) {
                Text(stringResource(R.string.botao_de_novo))
            }
        } else {
            Button(onClick = aoDeNovo, enabled = conectado) {
                Text(stringResource(R.string.botao_de_novo))
            }
            OutlinedButton(onClick = aoVoltarAoInicio) {
                Text(stringResource(R.string.botao_voltar_ao_inicio))
            }
        }
    }
}

@Composable
private fun Paragrafos(linhas: List<String>) {
    if (linhas.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (linha in linhas) TextoDaTela(linha)
    }
}
