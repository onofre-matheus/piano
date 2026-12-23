package io.github.onofrematheus.piano.audio

import io.github.onofrematheus.piano.core.metronomo.EstadoDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.GradeDoMetronomo
import kotlinx.coroutines.flow.StateFlow

/**
 * Quem toca o clique do metrônomo: no app, o [MetronomoAudioTrack]; nos testes, um falso. A grade, o
 * som do clique e a conta de quando cada clique soou são do `:core` (`MotorDoMetronomo`); aqui só o
 * som sai (docs/decisoes/0008-metronomo-e-calibracao.md).
 */
interface Metronomo {

    /** Começa a tocar a [grade] já, numa thread própria. Cada chamada é uma sessão nova. */
    fun tocar(grade: GradeDoMetronomo): SessaoDoMetronomo
}

/** Uma vez que o metrônomo toca a grade, do primeiro clique ao fim (ou até [parar]). */
interface SessaoDoMetronomo {

    /**
     * Começa em `Contagem`, passa a `Avaliados` no último clique da contagem (a hora de ler "Agora
     * toque junto") e termina em `Terminou` (com o instante em que cada clique soou, no domínio de
     * `System.nanoTime()`, e a saída do som no começo e no fim) ou `Falhou`. Depois de [parar], não
     * muda mais.
     */
    val estado: StateFlow<EstadoDoMetronomo>

    /** Para o som e libera o áudio, se ainda não terminou. Pode ser chamado mais de uma vez, de qualquer thread. */
    fun parar()
}
