package io.github.onofrematheus.piano

import android.app.Application
import io.github.onofrematheus.piano.audio.Metronomo
import io.github.onofrematheus.piano.audio.MetronomoAudioTrack
import io.github.onofrematheus.piano.audio.SomDoCelular
import io.github.onofrematheus.piano.audio.SomDoCelularAndroid
import io.github.onofrematheus.piano.calibracao.CalibracoesObservaveis
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.dados.BancoDoPianoCoach
import io.github.onofrematheus.piano.dados.DadosDoNucleo
import io.github.onofrematheus.piano.dados.RepositorioRoom
import io.github.onofrematheus.piano.dados.RepositorioRoomDeCalibracoes
import io.github.onofrematheus.piano.midi.FonteComConexao
import io.github.onofrematheus.piano.midi.UsbMidiSource

/**
 * Monta as dependências do app, uma vez por processo (injeção manual, sem framework).
 * Registrada no AndroidManifest.xml (`android:name`).
 */
class PianoCoachApp : Application() {

    /** O piano pelo cabo USB. Única instância no processo: só ela abre o aparelho. */
    lateinit var piano: FonteComConexao
        private set

    /** O que só a versão de teste acrescenta (teclado virtual); na release, nada. */
    lateinit var extrasDeTeste: ExtrasDeTeste
        private set

    /**
     * O banco (Room), um só para as execuções e as calibrações. Montá-lo não faz IO; ele é aberto na
     * primeira consulta, e os repositórios fazem tudo em `Dispatchers.IO`.
     */
    private val banco: BancoDoPianoCoach by lazy { BancoDoPianoCoach.criar(this) }

    /** As execuções salvas. */
    val execucoes: RepositorioDeExecucoes by lazy { RepositorioRoom(banco.execucoes()) }

    /** As calibrações do atraso, no mesmo banco. */
    val calibracoes: CalibracoesObservaveis by lazy { RepositorioRoomDeCalibracoes(banco.calibracoes()) }

    /** A saída do som de agora e o volume de mídia. Acompanha as trocas de saída desde a primeira vez que é usado. */
    val som: SomDoCelular by lazy { SomDoCelularAndroid(this) }

    /** O metrônomo (AudioTrack de baixa latência). Só toca quando a tela pede; não segura o áudio parado. */
    val metronomo: Metronomo by lazy { MetronomoAudioTrack(this, som) }

    /** Os dados do `:core` (o exercício, o `progression.json` e o `feedback_pt.json`), lidos uma vez em `Dispatchers.IO`. */
    val dadosDoNucleo: DadosDoNucleo by lazy { DadosDoNucleo() }

    override fun onCreate() {
        super.onCreate()
        piano = UsbMidiSource(this).also { it.iniciar() }
        extrasDeTeste = criarExtrasDeTeste()
    }
}
