package io.github.onofrematheus.piano.midi

import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MidiEvent
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** De onde vêm as notas: o piano pelo USB ([UsbMidiSource]) ou, na versão de teste, o teclado virtual. */
interface NoteSource {

    /**
     * Eventos em tempo real, com instantes em nanossegundos no domínio de `System.nanoTime()`.
     * Sem replay: quem começa a coletar recebe só os eventos seguintes. É o que a tela Testar o
     * piano mostra.
     */
    val eventos: SharedFlow<MidiEvent>

    /**
     * Os mesmos dados em bruto: cada bloco de bytes como chegou, com o instante, o número de
     * sequência e o estado do leitor antes dele. É o que uma execução grava e avalia, com o
     * `GravadorMidi` do `:core`, que lê os eventos dos próprios blocos e conta os perdidos pelos
     * buracos na sequência (docs/decisoes/0005-execucoes-salvas.md). Sem replay.
     */
    val blocos: SharedFlow<BlocoRecebido>
}

/** Uma [NoteSource] ligada a um aparelho de verdade, que pode conectar e desconectar. */
interface FonteComConexao : NoteSource {

    /** Estado da conexão, para mostrar ao aluno. */
    val estado: StateFlow<EstadoDoPiano>
}
