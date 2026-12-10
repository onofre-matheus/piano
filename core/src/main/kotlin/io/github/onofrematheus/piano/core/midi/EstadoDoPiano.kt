package io.github.onofrematheus.piano.core.midi

/**
 * O que o app sabe da conexão com o piano, para mostrar ao aluno. Quem decide o estado é a
 * [MaquinaDeConexao].
 *
 * Os nomes são os que o aparelho informa ([nomeExibido]); `null` quando ele não informa nenhum. O
 * texto genérico para esse caso fica na interface (`strings.xml`), não aqui.
 */
sealed interface EstadoDoPiano {

    /** Nenhum piano conectado desde que o app abriu. */
    data object NenhumPiano : EstadoDoPiano

    /** O app está recebendo os eventos do aparelho [nome]. */
    data class Conectado(val nome: String?) : EstadoDoPiano

    /** O aparelho [nomeAnterior] foi desconectado. O aviso fica até um piano voltar. */
    data class Desconectado(val nomeAnterior: String?) : EstadoDoPiano

    /**
     * O Android avisou que o aparelho [nome] está conectado, mas não deixou o app abri-lo (mesmo
     * depois da nova tentativa automática).
     */
    data class FalhaAoAbrir(val nome: String?) : EstadoDoPiano

    /** O celular não tem suporte a MIDI: o app não tem como ouvir o piano. */
    data object SemSuporteMidi : EstadoDoPiano
}
