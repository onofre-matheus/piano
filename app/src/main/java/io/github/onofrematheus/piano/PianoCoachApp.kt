package io.github.onofrematheus.piano

import android.app.Application
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.dados.BancoDoPianoCoach
import io.github.onofrematheus.piano.dados.DadosDoNucleo
import io.github.onofrematheus.piano.dados.RepositorioRoom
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
     * As execuções salvas (Room). Montar o banco não faz IO; ele é aberto na primeira consulta, e
     * o repositório faz tudo em `Dispatchers.IO`.
     */
    val execucoes: RepositorioDeExecucoes by lazy { RepositorioRoom(BancoDoPianoCoach.criar(this).execucoes()) }

    /** Os dados do `:core` (o exercício, o `progression.json` e o `feedback_pt.json`), lidos uma vez em `Dispatchers.IO`. */
    val dadosDoNucleo: DadosDoNucleo by lazy { DadosDoNucleo() }

    override fun onCreate() {
        super.onCreate()
        piano = UsbMidiSource(this).also { it.iniciar() }
        extrasDeTeste = criarExtrasDeTeste()
    }
}
