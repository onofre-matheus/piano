package io.github.onofrematheus.piano.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.onofrematheus.piano.ExtrasDeTeste
import io.github.onofrematheus.piano.midi.FonteComConexao
import kotlinx.coroutines.flow.merge

private enum class Tela { Inicio, TestarPiano }

/** Raiz da interface: escolhe a tela com um estado simples, sem biblioteca de navegação. */
@Composable
fun PianoCoachUi(piano: FonteComConexao, extrasDeTeste: ExtrasDeTeste, versao: String) {
    // rememberSaveable: girar o celular não volta para o Início.
    var tela by rememberSaveable { mutableStateOf(Tela.Inicio) }
    val estado by piano.estado.collectAsStateWithLifecycle()
    // Na versão de teste, os eventos do teclado virtual entram na mesma lista que os do piano.
    val eventos = remember(piano, extrasDeTeste) { merge(piano.eventos, extrasDeTeste.eventos) }
    // Do escopo da Activity: sobrevive ao giro do celular, com a lista dentro.
    val testar: TestarPianoViewModel = viewModel { TestarPianoViewModel() }

    when (tela) {
        Tela.Inicio -> TelaInicio(
            estado = estado,
            versao = versao,
            aoTestarPiano = {
                // Cada visita a Testar o piano começa com a lista vazia.
                testar.recomecar()
                tela = Tela.TestarPiano
            },
        )
        Tela.TestarPiano -> {
            // O voltar do sistema volta ao Início (no Início, ele fecha o app, como sempre).
            BackHandler { tela = Tela.Inicio }
            val dono = LocalLifecycleOwner.current
            // Acompanha só com a tela à vista: para ao voltar para o Início (a tela sai da
            // composição) e enquanto o app está em segundo plano. A lista fica no ViewModel.
            LaunchedEffect(testar, dono, piano, eventos) {
                dono.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    testar.acompanhar(piano.estado, eventos)
                }
            }
            val monitor by testar.monitor.collectAsStateWithLifecycle()
            TelaTestarPiano(
                estado = estado,
                monitor = monitor,
                conteudoDeTeste = { extrasDeTeste.Conteudo() },
            )
        }
    }
}
