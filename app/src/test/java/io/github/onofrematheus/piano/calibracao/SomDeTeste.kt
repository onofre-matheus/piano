package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.audio.SomDoCelular
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** O som do celular nos testes: o teste diz a saída de agora ([trocarPara]) e o [volume] de mídia. */
class SomDeTeste(saida: SaidaDeAudio = SaidaDeAudio.ALTO_FALANTE) : SomDoCelular {

    private val _saida = MutableStateFlow(saida)
    override val saida: StateFlow<SaidaDeAudio> = _saida.asStateFlow()

    /** O volume de mídia; por padrão, a metade. */
    var volume: VolumeDeMidia? = VolumeDeMidia(8, 15)

    /** Quantas vezes o app pediu para reler a saída. */
    var atualizacoes = 0
        private set

    fun trocarPara(saida: SaidaDeAudio) {
        _saida.value = saida
    }

    override fun atualizar() {
        atualizacoes++
    }

    override fun volumeDeMidia(): VolumeDeMidia? = volume
}
