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
 * Tela Relatório: o veredito, as notas de primeira e onde errou, a dica principal e até duas outras,
 * a força dos dedos (só referência), os comentários, o progresso e a sugestão de consolidar. Só
 * texto, sem cor de vitória. De novo (a mesma fase, direto no Tocando; só com o piano conectado) e
 * Continuar.
 */
@Composable
fun TelaRelatorio(
    tela: TelaDasFases.Relatorio,
    estado: EstadoDoPiano,
    aoDeNovo: () -> Unit,
    aoContinuar: () -> Unit,
) {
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
        Paragrafos(relatorio.forca)
        Paragrafos(relatorio.comentarios)
        Paragrafos(relatorio.progresso)
        relatorio.consolidar?.let { TextoDaTela(it) }
        // O De novo precisa do piano: sem ele, o estado diz por quê.
        if (estado !is EstadoDoPiano.Conectado) PianoComAjuda(estado)
        OutlinedButton(onClick = aoDeNovo, enabled = estado is EstadoDoPiano.Conectado) {
            Text(stringResource(R.string.botao_de_novo))
        }
        Button(onClick = aoContinuar) {
            Text(stringResource(R.string.botao_continuar))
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
