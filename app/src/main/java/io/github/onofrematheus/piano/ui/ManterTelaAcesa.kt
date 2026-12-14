package io.github.onofrematheus.piano.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/**
 * Mantém a tela acesa enquanto este composable estiver na tela; ao sair, devolve o normal. Usado em
 * Testar o piano, no Tocando (e no Salvando e na interrompida) e no Relatório: as mãos estão no
 * piano, não no celular.
 */
@Composable
internal fun ManterTelaAcesa() {
    val vista = LocalView.current
    DisposableEffect(vista) {
        vista.keepScreenOn = true
        onDispose { vista.keepScreenOn = false }
    }
}
