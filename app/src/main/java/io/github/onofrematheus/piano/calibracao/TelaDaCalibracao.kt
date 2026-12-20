package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.feedback.TextoDaCalibracao
import io.github.onofrematheus.piano.core.feedback.TextoDoAtrasoMedido

/**
 * O estado da tela Calibrar o atraso. Os textos vêm prontos do `:core` (`feedback_pt.json`); a tela
 * só os desenha, com o título e os botões do `strings.xml`. O `ux/telas.md` descreve cada estado.
 */
sealed interface TelaDaCalibracao {

    /** Lendo os textos e a última calibração. */
    data object Carregando : TelaDaCalibracao

    /**
     * As instruções ([texto]), o atraso calibrado agora ([atual]: "Atraso calibrado: 42 ms (…)." ou
     * "Atraso ainda não calibrado.") e, se a calibração anterior parou porque o app saiu da tela, o
     * [aviso].
     */
    data class Pronta(val texto: TextoDaCalibracao, val atual: String, val aviso: String? = null) : TelaDaCalibracao

    /** O metrônomo está tocando: a [fase] ("Contagem: só ouça." ou "Agora toque junto…") e a linha [durante]. */
    data class Ouvindo(val fase: String, val durante: String) : TelaDaCalibracao

    /** Mediu; guardando o atraso. */
    data object Salvando : TelaDaCalibracao

    /** Mediu e guardou. */
    data class Medida(val texto: TextoDoAtrasoMedido) : TelaDaCalibracao

    /**
     * Não mediu (ou mediu e não guardou): o [titulo] ("Não foi possível medir o atraso.", ou nada quando
     * o [motivo] já diz que mediu), o [motivo] com o que fazer e, se havia um atraso calibrado antes, o
     * que [continuaValendo].
     */
    data class NaoMedida(val titulo: String?, val motivo: String, val continuaValendo: String?) : TelaDaCalibracao

    /** Os textos ou a última calibração não puderam ser lidos. */
    data object NaoAbriu : TelaDaCalibracao
}
