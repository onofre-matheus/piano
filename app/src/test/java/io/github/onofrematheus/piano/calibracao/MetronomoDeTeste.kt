package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.audio.Metronomo
import io.github.onofrematheus.piano.audio.SessaoDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.EstadoDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.GradeDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Um metrônomo sem som, para os testes: cada [tocar] cria uma [Sessao] que o teste conduz (a contagem
 * acaba, o fim com os instantes dos cliques, a falha). Com [falharAoTocar], [tocar] lança.
 */
class MetronomoDeTeste : Metronomo {

    /** As sessões criadas, na ordem. */
    val sessoes = mutableListOf<Sessao>()

    var falharAoTocar = false

    val ultima: Sessao get() = sessoes.last()

    override fun tocar(grade: GradeDoMetronomo): SessaoDoMetronomo {
        check(!falharAoTocar) { "falha simulada ao abrir o som" }
        return Sessao(grade).also { sessoes += it }
    }

    class Sessao(val grade: GradeDoMetronomo) : SessaoDoMetronomo {
        private val _estado = MutableStateFlow<EstadoDoMetronomo>(EstadoDoMetronomo.Contagem)
        override val estado: StateFlow<EstadoDoMetronomo> = _estado.asStateFlow()

        var parada = false
            private set

        override fun parar() {
            parada = true
        }

        /**
         * O instante em que cada clique da grade soaria, com o primeiro em [primeiroNs] (os da contagem
         * incluídos), no intervalo da grade.
         */
        fun cliques(primeiroNs: Long): List<Long> = List(grade.totalDeTempos) { primeiroNs + grade.nsDoTempo(it) }

        /** O último clique da contagem soou: a hora de tocar junto. */
        fun avaliados() = mudar(EstadoDoMetronomo.Avaliados)

        /**
         * O último clique soou; [instantesNs]: quando cada clique soou (os da contagem incluídos); a
         * [saida] do som no fim e no primeiro clique ([saidaNoInicio]).
         */
        fun terminar(
            instantesNs: List<Long?>,
            saida: SaidaDeAudio = SaidaDeAudio.ALTO_FALANTE,
            saidaNoInicio: SaidaDeAudio? = saida,
        ) = mudar(EstadoDoMetronomo.Terminou(instantesNs, saida, saltosDoRelogio = 0, saidaNoInicio = saidaNoInicio))

        fun falhar() = mudar(EstadoDoMetronomo.Falhou)

        /** Como no metrônomo de verdade: depois de [parar], o estado não muda mais. */
        private fun mudar(novo: EstadoDoMetronomo) {
            if (!parada) _estado.value = novo
        }
    }
}
