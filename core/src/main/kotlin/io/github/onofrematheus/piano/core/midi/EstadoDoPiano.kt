package io.github.onofrematheus.piano.core.midi

/** O que o app sabe da conexão com o piano, para mostrar ao aluno. */
sealed interface EstadoDoPiano {

    /** Nenhum aparelho conectado desde que o app abriu. */
    data object NenhumPiano : EstadoDoPiano

    /** O app está recebendo os eventos do aparelho [nome]. */
    data class Conectado(val nome: String) : EstadoDoPiano

    /** O aparelho [nomeAnterior] foi desconectado. O aviso fica até um piano voltar. */
    data class Desconectado(val nomeAnterior: String) : EstadoDoPiano

    /** O celular não tem suporte a MIDI: o app não tem como ouvir o piano. */
    data object SemSuporteMidi : EstadoDoPiano
}

/** O que aconteceu com a conexão, informado pelo adaptador de MIDI do `:app`. */
sealed interface EventoDeConexao {

    /** Um aparelho foi aberto e o app passou a receber os eventos dele. */
    data class PianoAberto(val nome: String) : EventoDeConexao

    /** O aparelho de onde o app ouvia foi removido (cabo solto, piano desligado). */
    data object PianoRemovido : EventoDeConexao

    /** O celular não oferece MIDI. */
    data object MidiIndisponivel : EventoDeConexao
}

/**
 * Próximo estado da conexão depois de [evento].
 *
 * - Sem suporte a MIDI é definitivo: o celular não passa a ter MIDI com o app aberto.
 * - Um piano aberto sempre vira [EstadoDoPiano.Conectado], venha de onde vier.
 * - A remoção do piano conectado vira [EstadoDoPiano.Desconectado], que continua visível até um
 *   piano voltar; nos outros estados, uma remoção não muda nada.
 */
fun proximoEstado(atual: EstadoDoPiano, evento: EventoDeConexao): EstadoDoPiano {
    if (atual == EstadoDoPiano.SemSuporteMidi) return atual
    return when (evento) {
        is EventoDeConexao.PianoAberto -> EstadoDoPiano.Conectado(evento.nome)
        EventoDeConexao.PianoRemovido ->
            if (atual is EstadoDoPiano.Conectado) EstadoDoPiano.Desconectado(atual.nome) else atual
        EventoDeConexao.MidiIndisponivel -> EstadoDoPiano.SemSuporteMidi
    }
}
