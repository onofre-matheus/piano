package io.github.onofrematheus.piano.fases

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.midi.FonteComConexao

/**
 * Guarda o [FluxoDasFases] fora da composição: girar o celular recria a Activity, mas a execução em
 * curso, a tela à vista e o coletor dos blocos continuam aqui, um só.
 */
class FasesViewModel(
    piano: FonteComConexao,
    repositorio: RepositorioDeExecucoes,
    calibracoes: RepositorioDeCalibracoes,
    carregarMundo: suspend () -> Mundo,
    versaoDoApp: String,
) : ViewModel() {
    val fluxo = FluxoDasFases(viewModelScope, piano, repositorio, calibracoes, carregarMundo, versaoDoApp)
}
