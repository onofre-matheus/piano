package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.feedback.TextoDaCalibracao
import io.github.onofrematheus.piano.core.feedback.TextoDoAtrasoMedido

/**
 * O estado da tela Calibrar o atraso. Os textos vêm prontos do `:core` (`feedback_pt.json`); a tela
 * só os desenha, com o título e os botões do `strings.xml`. O `ux/telas.md` descreve cada estado.
 */
sealed interface TelaDaCalibracao {

    /** Lendo os textos e as calibrações. */
    data object Carregando : TelaDaCalibracao

    /**
     * As instruções ([texto]), o atraso calibrado para a saída do som de agora ([atual]: "Atraso
     * calibrado: 42 ms (…).", "Antes das fases com metrônomo, calibre…" ou "Atraso ainda não calibrado
     * com …"; `null` se as calibrações não puderam ser lidas), o [aviso] de que a calibração anterior
     * parou porque o aluno saiu do app e o aviso de [volumeBaixo], acima do Começar.
     */
    data class Pronta(
        val texto: TextoDaCalibracao,
        val atual: String?,
        val aviso: String? = null,
        val volumeBaixo: String? = null,
    ) : TelaDaCalibracao

    /** O metrônomo está tocando: a [fase] ("Contagem: ouça e conte junto." ou "Agora toque junto…") e a linha [durante]. */
    data class Ouvindo(val fase: String, val durante: String) : TelaDaCalibracao

    /** Mediu; guardando o atraso. */
    data object Salvando : TelaDaCalibracao

    /** Mediu e guardou. */
    data class Medida(val texto: TextoDoAtrasoMedido) : TelaDaCalibracao

    /**
     * Não mediu (ou mediu e não guardou): o [titulo] ("Não foi possível medir o atraso.", ou nada quando
     * o [motivo] já diz que mediu), o [motivo] com o que fazer, o que [continuaValendo] (se a saída do
     * som de agora tinha um atraso calibrado antes) e o aviso de [volumeBaixo], acima do Calibrar de novo.
     */
    data class NaoMedida(
        val titulo: String?,
        val motivo: String,
        val continuaValendo: String?,
        val volumeBaixo: String? = null,
    ) : TelaDaCalibracao

    /** Os textos do app não puderam ser lidos. */
    data object NaoAbriu : TelaDaCalibracao
}
