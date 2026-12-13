package io.github.onofrematheus.piano.core.midi

/**
 * O que um [LeitorMidi] guarda entre dois trechos de bytes, em termos do protocolo MIDI 1.0.
 *
 * Serve para começar a ler um fluxo no meio: um leitor criado com o estado de outro, tirado entre
 * dois trechos, lê os trechos seguintes exatamente como o outro leria. É o que permite gravar uma
 * execução que começa com o piano já ligado há tempo, em *running status* (um único `0x90` e
 * depois só pares de dados), e reproduzi-la depois (docs/decisoes/0005-execucoes-salvas.md).
 *
 * - [statusEmVigor]: o *running status* (`0x80`–`0xEF`), ou `null` se não há.
 * - [inicioDaMensagemNs]: se uma mensagem de canal já começou e ainda não terminou, o instante do
 *   trecho em que ela começou (é o instante do evento que ela vai gerar); senão, `null`.
 * - [primeiroDado]: o primeiro byte de dados dessa mensagem, se já chegou.
 * - [dadosADescartar]: bytes de dados de uma mensagem comum do sistema (`0xF1`–`0xF3`) que ainda
 *   faltam descartar (0 a 2).
 * - [dentroDeSysEx]: um SysEx (`0xF0`) começou e ainda não terminou.
 *
 * Os campos são conferidos: só existem as combinações a que a leitura pode chegar.
 */
data class EstadoDoLeitorMidi(
    val statusEmVigor: Int? = null,
    val inicioDaMensagemNs: Long? = null,
    val primeiroDado: Int? = null,
    val dadosADescartar: Int = 0,
    val dentroDeSysEx: Boolean = false,
) {
    init {
        require(statusEmVigor == null || statusEmVigor in 0x80..0xEF) {
            "Status em vigor fora de 0x80..0xEF: $statusEmVigor"
        }
        require(primeiroDado == null || primeiroDado in 0..127) { "Primeiro dado fora de 0..127: $primeiroDado" }
        require(dadosADescartar in 0..2) { "Dados a descartar fora de 0..2: $dadosADescartar" }
        require(inicioDaMensagemNs == null || statusEmVigor != null) { "Mensagem começada sem status em vigor" }
        require(primeiroDado == null || inicioDaMensagemNs != null) { "Primeiro dado sem mensagem começada" }
        require(statusEmVigor == null || (dadosADescartar == 0 && !dentroDeSysEx)) {
            "Com status em vigor, não há SysEx nem mensagem do sistema em andamento"
        }
        require(!dentroDeSysEx || dadosADescartar == 0) { "SysEx e mensagem do sistema ao mesmo tempo" }
        require(primeiroDado == null || statusEmVigor!! and 0xF0 !in TIPOS_DE_UM_DADO) {
            "Mensagem de um byte de dados não guarda primeiro dado: status ${statusEmVigor?.toString(16)}"
        }
    }

    /** Este estado com o instante da mensagem começada (se houver) somado a [deslocamentoNs]. */
    fun deslocado(deslocamentoNs: Long): EstadoDoLeitorMidi =
        if (inicioDaMensagemNs == null) this else copy(inicioDaMensagemNs = inicioDaMensagemNs + deslocamentoNs)

    companion object {
        /** Um leitor novo: nada em andamento. */
        val INICIAL = EstadoDoLeitorMidi()

        /** Troca de timbre (`0xC0`) e pressão do canal (`0xD0`): um só byte de dados. */
        internal val TIPOS_DE_UM_DADO = setOf(0xC0, 0xD0)

        /**
         * Os estados mais comuns, só com o *running status* (ou nada), já prontos: o leitor chama
         * [LeitorMidi.estado] a cada trecho na thread do MIDI, e assim não aloca no caso comum.
         */
        private val SO_STATUS: Array<EstadoDoLeitorMidi> =
            Array(0xF0 - 0x80) { EstadoDoLeitorMidi(statusEmVigor = 0x80 + it) }

        /** Sem status em vigor, no [soStatus] e dentro do [LeitorMidi]. */
        internal const val NENHUM = -1

        /**
         * O estado só com o [status] em vigor (`0x80`–`0xEF`, ou [NENHUM]), sem nada em andamento.
         * Recebe um `Int` e não um `Int?`: o `Int?` encaixotaria os status acima de 127.
         */
        internal fun soStatus(status: Int): EstadoDoLeitorMidi =
            if (status == NENHUM) INICIAL else SO_STATUS[status - 0x80]
    }
}
