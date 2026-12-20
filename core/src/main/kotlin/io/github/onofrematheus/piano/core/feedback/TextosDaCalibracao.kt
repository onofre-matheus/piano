package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.MotorDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Milissegundos de um intervalo em ns, arredondados (meio para longe do zero), com o sinal de menos
 * tipográfico (−) quando negativo: "42", "−12".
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
 * A linha do atraso, no Início e na tela Calibrar o atraso: "Atraso calibrado: 42 ms (alto-falante do
 * celular).", sem a saída se ela é desconhecida, ou "Atraso ainda não calibrado." sem nenhuma.
 */
fun TextosDeFeedback.linhaDoAtraso(ultima: CalibracaoSalva?): String {
    val calibracao = ultima?.calibracao ?: return formatar(Texto.ATRASO_NAO_CALIBRADO)
    val ms = milissegundos(calibracao.atrasoNs)
    val saida = nomeDaSaida(calibracao.saida) ?: return formatar(Texto.ATRASO_CALIBRADO_SEM_SAIDA, "ms" to ms)
    return formatar(Texto.ATRASO_CALIBRADO, "ms" to ms, "saida" to saida)
}

/**
 * Os textos fixos da tela Calibrar o atraso: [paraQue] serve, [como] fazer (com a contagem, os
 * cliques e a duração da [RegraDeCalibracao]), o lembrete do [bluetooth] e a linha [durante] a
 * calibração.
 */
data class TextoDaCalibracao(val paraQue: String, val como: String, val bluetooth: String, val durante: String)

fun TextosDeFeedback.calibracao(regra: RegraDeCalibracao): TextoDaCalibracao {
    val grade = regra.grade()
    val ultimoNs = grade.nsDoTempo(grade.totalDeTempos - 1)
    val segundos = ceil(MotorDoMetronomo.SILENCIO_ANTES_S + (ultimoNs + grade.intervaloNs / 2) / NS_POR_S).toInt()
    return TextoDaCalibracao(
        paraQue = formatar(Texto.CALIBRACAO_PARA_QUE),
        como = formatar(Texto.CALIBRACAO_COMO, "contagem" to grade.temposDeContagem, "cliques" to grade.temposAvaliados, "segundos" to segundos),
        bluetooth = formatar(Texto.CALIBRACAO_BLUETOOTH),
        durante = formatar(Texto.CALIBRACAO_DURANTE),
    )
}

/** A linha que muda durante a calibração: "Contagem: só ouça." e, a partir do primeiro clique para tocar, "Agora toque junto…". */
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
}

/** Depois de uma calibração que não mediu: "Continua valendo o atraso calibrado antes: 42 ms.", ou `null` se não havia nenhum. */
fun TextosDeFeedback.continuaValendo(ultima: CalibracaoSalva?): String? =
    ultima?.let { formatar(Texto.CALIBRACAO_CONTINUA_VALENDO, "ms" to milissegundos(it.calibracao.atrasoNs)) }

private const val NS_POR_MS = 1_000_000L
private const val NS_POR_S = 1_000_000_000.0
