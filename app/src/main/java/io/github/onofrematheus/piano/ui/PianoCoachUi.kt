package io.github.onofrematheus.piano.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.onofrematheus.piano.midi.NoteSource

private enum class Tela { Inicio, TestarPiano }

/** Raiz da interface: escolhe a tela com um estado simples, sem biblioteca de navegação. */
@Composable
fun PianoCoachUi(piano: NoteSource, versao: String) {
    // rememberSaveable: girar o celular não volta para o Início.
    var tela by rememberSaveable { mutableStateOf(Tela.Inicio) }
    val estado by piano.estado.collectAsStateWithLifecycle()

    when (tela) {
        Tela.Inicio -> TelaInicio(
            estado = estado,
            versao = versao,
            aoTestarPiano = { tela = Tela.TestarPiano },
        )
        Tela.TestarPiano -> {
            // O voltar do sistema volta ao Início (no Início, ele fecha o app, como sempre).
            BackHandler { tela = Tela.Inicio }
            TelaTestarPiano(estado = estado, eventos = piano.eventos)
        }
    }
}
