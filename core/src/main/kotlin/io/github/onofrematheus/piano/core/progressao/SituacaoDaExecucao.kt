package io.github.onofrematheus.piano.core.progressao

/**
 * Por que uma execução não conta para a progressão: o que o app ouviu pode não ser o que o aluno
 * tocou, então ela não pode aprovar nem reprovar.
 *
 * - [EVENTOS_PERDIDOS]: blocos MIDI não chegaram à gravação (`blocosPerdidos > 0`).
 * - [PIANO_DESCONECTADO]: o piano desconectou no meio da execução.
 */
enum class MotivoDeNaoContar(internal val codigo: String) {
    EVENTOS_PERDIDOS("eventos_perdidos"),
    PIANO_DESCONECTADO("piano_desconectado"),
}

/**
 * O veredito de uma execução, decidido no `:core` ao montá-la e **permanente**: não é recalculado
 * se o `progression.json` mudar depois (docs/decisoes/0005-execucoes-salvas.md).
 *
 * - [Aprovada] e [Reprovada]: pela regra da fase em vigor quando a execução foi salva.
 * - [NaoConta]: não entra em nenhuma contagem, nem de aprovadas nem de reprovadas seguidas (ver
 *   [situacao]); os eventos brutos continuam guardados.
 */
sealed interface SituacaoDaExecucao {
    /** Como a situação é guardada (a coluna `situacao` do banco): não mude um código existente. */
    val codigo: String

    data object Aprovada : SituacaoDaExecucao {
        override val codigo = "aprovada"
    }

    data object Reprovada : SituacaoDaExecucao {
        override val codigo = "reprovada"
    }

    data class NaoConta(val motivo: MotivoDeNaoContar) : SituacaoDaExecucao {
        override val codigo: String get() = "nao_conta_${motivo.codigo}"
    }

    companion object {
        private val TODAS: List<SituacaoDaExecucao> =
            listOf(Aprovada, Reprovada) + MotivoDeNaoContar.entries.map { NaoConta(it) }

        /** A situação guardada com o [codigo] ([SituacaoDaExecucao.codigo]). */
        fun doCodigo(codigo: String): SituacaoDaExecucao =
            requireNotNull(TODAS.firstOrNull { it.codigo == codigo }) {
                "Situação de execução desconhecida: \"$codigo\"; esta versão do app conhece ${TODAS.map { it.codigo }}"
            }
    }
}

/**
 * O que a progressão guarda de cada execução de uma fase, na ordem em que foram salvas.
 *
 * - [situacao]: o veredito ([SituacaoDaExecucao]).
 * - [concluiuAFase]: esta execução concluiu a fase pela regra em vigor quando foi salva (ver
 *   [concluiCom]). A fase fica concluída para sempre, mesmo que `execucoes_seguidas` mude depois.
 */
data class RegistroDeExecucao(val situacao: SituacaoDaExecucao, val concluiuAFase: Boolean = false) {
    init {
        require(!concluiuAFase || situacao == SituacaoDaExecucao.Aprovada) {
            "Só uma execução aprovada conclui a fase: $situacao"
        }
    }
}
