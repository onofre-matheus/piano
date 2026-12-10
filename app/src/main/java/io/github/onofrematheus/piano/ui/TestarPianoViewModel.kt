package io.github.onofrematheus.piano.ui

import androidx.lifecycle.ViewModel
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.MonitorDeEventos
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Guarda a lista da tela Testar o piano fora da composição: quando o celular gira, a Activity é
 * recriada, mas o ViewModel (e a lista) continua. As regras da lista estão no
 * [MonitorDeEventos], no `:core`; aqui só se liga a lista aos fluxos do piano.
 *
 * É o modelo para as telas que acompanham uma execução (como a futura tela Tocando): o estado
 * vive no ViewModel, a coleta só roda com a tela à vista.
 */
class TestarPianoViewModel : ViewModel() {

    private val _monitor = MutableStateFlow(MonitorDeEventos())
    val monitor: StateFlow<MonitorDeEventos> = _monitor.asStateFlow()

    /** Esvazia a lista. Chamado ao entrar na tela pelo Início, não ao girar o celular. */
    fun recomecar() {
        _monitor.value = MonitorDeEventos()
    }

    /**
     * Acompanha o [estado] da conexão (para os marcos) e os [eventos] até ser cancelada. Quem
     * chama decide quando: a tela só acompanha enquanto está à vista.
     */
    suspend fun acompanhar(estado: Flow<EstadoDoPiano>, eventos: Flow<MidiEvent>) {
        coroutineScope {
            launch { estado.collect { atual -> _monitor.update { it.comEstado(atual) } } }
            eventos.collect { evento -> _monitor.update { it.com(evento) } }
        }
    }
}
