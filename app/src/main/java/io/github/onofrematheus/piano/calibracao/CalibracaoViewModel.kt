package io.github.onofrematheus.piano.calibracao

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.onofrematheus.piano.audio.Metronomo
import io.github.onofrematheus.piano.audio.SomDoCelular
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.midi.FonteComConexao

/**
 * Guarda o [FluxoDaCalibracao] fora da composição: girar o celular recria a Activity, mas a
 * calibração em curso e o metrônomo continuam aqui. Quando o ViewModel acaba, o som para.
 */
class CalibracaoViewModel(
    piano: FonteComConexao,
    metronomo: Metronomo,
    calibracoes: RepositorioDeCalibracoes,
    som: SomDoCelular,
    carregarMundo: suspend () -> Mundo,
    versaoDoApp: String,
) : ViewModel() {
    val fluxo = FluxoDaCalibracao(viewModelScope, piano, metronomo, calibracoes, som, carregarMundo, versaoDoApp)

    override fun onCleared() {
        fluxo.sair()
    }
}
