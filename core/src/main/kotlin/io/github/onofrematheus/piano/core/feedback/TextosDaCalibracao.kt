package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.calibracao.calibracaoQueVale
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlin.math.abs

/**
 * Milissegundos de um intervalo em ns, arredondados (meio para longe do zero), com o sinal de menos
 * tipográfico (−, U+2212) quando negativo: "42", "−12". Um atraso negativo aparece sempre com o sinal.
 */
fun milissegundos(ns: Long): String {
    val ms = (abs(ns) + NS_POR_MS / 2) / NS_POR_MS
    return if (ns < 0 && ms > 0) "−$ms" else "$ms"
}

/** O nome da [saida] dentro de uma frase ("alto-falante do celular"), ou `null` se ela é desconhecida. */
fun TextosDeFeedback.nomeDaSaida(saida: SaidaDeAudio): String? = when (saida) {
    SaidaDeAudio.ALTO_FALANTE -> formatar(Texto.SAIDA_ALTO_FALANTE)
    SaidaDeAudio.FONE_COM_FIO -> formatar(Texto.SAIDA_FONE_COM_FIO)
    SaidaDeAudio.BLUETOOTH -> formatar(Texto.SAIDA_BLUETOOTH)
    SaidaDeAudio.USB -> formatar(Texto.SAIDA_USB)
    SaidaDeAudio.OUTRA -> formatar(Texto.SAIDA_OUTRA)
    SaidaDeAudio.DESCONHECIDA -> null
}

/**
 * A linha do atraso, no Início e na tela Calibrar o atraso, para a [saida] do som de agora, entre as
 * [ultimas] calibrações de cada saída ([calibracaoQueVale]):
 * - a que vale: "Atraso calibrado: 42 ms (alto-falante do celular)." (sem os parênteses, se a saída
 *   dela é desconhecida; negativo, com o sinal: "−12 ms");
 * - nenhuma calibração ainda: "Antes das fases com metrônomo, calibre o atraso do som. Leva cerca de
 *   16 segundos." (a duração vem da [regra]);
 * - outras saídas calibradas, mas não esta: "Atraso ainda não calibrado com fone ou caixa Bluetooth. …".
 */
fun TextosDeFeedback.linhaDoAtraso(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio, regra: RegraDeCalibracao): String {
    val vale = calibracaoQueVale(ultimas, saida)
    if (vale != null) return atrasoCalibrado(vale)
    val nome = nomeDaSaida(saida)
    if (ultimas.isEmpty() || nome == null) return formatar(Texto.ATRASO_NAO_CALIBRADO, "segundos" to regra.duracaoS())
    return formatar(Texto.ATRASO_NAO_CALIBRADO_NESTA_SAIDA, "saida" to nome)
}

private fun TextosDeFeedback.atrasoCalibrado(salva: CalibracaoSalva): String {
    val calibracao = salva.calibracao
    val ms = milissegundos(calibracao.atrasoNs)
    val saida = nomeDaSaida(calibracao.saida) ?: return formatar(Texto.ATRASO_CALIBRADO_SEM_SAIDA, "ms" to ms)
    return formatar(Texto.ATRASO_CALIBRADO, "ms" to ms, "saida" to saida)
}

/**
 * Os textos fixos da tela Calibrar o atraso: [paraQue] serve, [como] fazer (com a contagem, os
 * cliques e a duração da [RegraDeCalibracao]), o lembrete do [volume] de mídia, o do [bluetooth] e a
 * linha [durante] a calibração.
 */
data class TextoDaCalibracao(val paraQue: String, val como: String, val volume: String, val bluetooth: String, val durante: String)

fun TextosDeFeedback.calibracao(regra: RegraDeCalibracao): TextoDaCalibracao {
    val grade = regra.grade()
    return TextoDaCalibracao(
        paraQue = formatar(Texto.CALIBRACAO_PARA_QUE),
        como = formatar(
            Texto.CALIBRACAO_COMO,
            "contagem" to grade.temposDeContagem,
            "cliques" to grade.temposAvaliados,
            "segundos" to regra.duracaoS(),
        ),
        volume = formatar(Texto.CALIBRACAO_VOLUME),
        bluetooth = formatar(Texto.CALIBRACAO_BLUETOOTH),
        durante = formatar(Texto.CALIBRACAO_DURANTE),
    )
}

/** O aviso de volume baixo antes de começar, ou `null` se o [volume] de mídia basta pela [regra]. */
fun TextosDeFeedback.volumeBaixo(volume: VolumeDeMidia, regra: RegraDeCalibracao): String? =
    if (regra.volumeBaixo(volume)) formatar(Texto.CALIBRACAO_VOLUME_BAIXO) else null

/**
 * A linha que muda durante a calibração: "Contagem: ouça e conte junto." e, a partir do último clique
 * da contagem (um tempo antes do primeiro para tocar, para dar tempo de ler), "Agora toque junto…".
 */
fun TextosDeFeedback.faseDaCalibracao(fase: FaseDoMetronomo): String = formatar(
    when (fase) {
        FaseDoMetronomo.CONTAGEM -> Texto.CALIBRACAO_CONTAGEM
        FaseDoMetronomo.AVALIADOS, FaseDoMetronomo.FIM -> Texto.CALIBRACAO_CLIQUES
    },
)

/**
 * O resultado aceito: o [atraso] ("Atraso do seu celular: 42 ms."; se negativo, o texto de quem tocou
 * antes dos cliques), a [saida] do som (ou `null`, desconhecida), a [variacao] dos toques e
 * [guardado].
 */
data class TextoDoAtrasoMedido(val atraso: String, val saida: String?, val variacao: String, val guardado: String)

fun TextosDeFeedback.atrasoMedido(aceita: ResultadoDaCalibracao.Aceita, saida: SaidaDeAudio, regra: RegraDeCalibracao): TextoDoAtrasoMedido {
    val ms = milissegundos(aceita.atrasoNs)
    val atraso = if (ms.startsWith("−")) {
        formatar(Texto.CALIBRACAO_ATRASO_ANTES, "ms" to milissegundos(-aceita.atrasoNs))
    } else {
        formatar(Texto.CALIBRACAO_ATRASO, "ms" to ms)
    }
    return TextoDoAtrasoMedido(
        atraso = atraso,
        saida = nomeDaSaida(saida)?.let { formatar(Texto.CALIBRACAO_SAIDA, "saida" to it) },
        variacao = formatar(Texto.CALIBRACAO_VARIACAO, "ms" to milissegundos(aceita.dispersaoNs), "maxima" to regra.dispersaoMaximaMs),
        guardado = formatar(Texto.CALIBRACAO_GUARDADO),
    )
}

/** Por que não mediu, com o que fazer. */
fun TextosDeFeedback.motivoDaRecusa(motivo: MotivoDaRecusa): String = when (motivo) {
    is MotivoDaRecusa.SemHorarioDoSom -> formatar(Texto.CALIBRACAO_SEM_HORARIO_DO_SOM)
    is MotivoDaRecusa.PoucasTeclas ->
        formatar(Texto.CALIBRACAO_POUCAS_TECLAS, "casados" to motivo.casados, "cliques" to motivo.cliques, "minimo" to motivo.minimo)
    is MotivoDaRecusa.Espalhado ->
        formatar(Texto.CALIBRACAO_ESPALHADO, "variacao" to milissegundos(motivo.dispersaoNs), "maxima" to milissegundos(motivo.maximaNs))
    is MotivoDaRecusa.AtrasoGrandeDemais -> formatar(Texto.CALIBRACAO_ATRASO_GRANDE_DEMAIS, "ms" to milissegundos(motivo.atrasoNs))
    is MotivoDaRecusa.AdiantadoDemais -> formatar(Texto.CALIBRACAO_ADIANTADO_DEMAIS, "ms" to milissegundos(-motivo.atrasoNs))
    MotivoDaRecusa.SaidaMudou -> formatar(Texto.CALIBRACAO_SAIDA_MUDOU)
}

/**
 * Depois de uma calibração que não mediu: "Continua valendo o atraso calibrado antes: 42 ms
 * (alto-falante do celular).", pela calibração que [vale] para a saída de agora, ou `null` se não há
 * nenhuma.
 */
fun TextosDeFeedback.continuaValendo(vale: CalibracaoSalva?): String? {
    val calibracao = vale?.calibracao ?: return null
    val ms = milissegundos(calibracao.atrasoNs)
    val saida = nomeDaSaida(calibracao.saida) ?: return formatar(Texto.CALIBRACAO_CONTINUA_VALENDO_SEM_SAIDA, "ms" to ms)
    return formatar(Texto.CALIBRACAO_CONTINUA_VALENDO, "ms" to ms, "saida" to saida)
}

private const val NS_POR_MS = 1_000_000L
