package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.calibracao.calibracaoQueVale
import io.github.onofrematheus.piano.core.calibracao.msArredondados
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlin.math.abs

/**
 * Milissegundos de um intervalo em ns, arredondados (meio para longe do zero), sempre sem sinal: "42"
 * para 42 ms e também para −42 ms. Nenhum número aparece com sinal na tela: o sentido vai em palavras
 * ("antes do clique", "depois do clique"; ver [antesDoClique]).
 */
fun milissegundos(ns: Long): String = abs(msArredondados(ns)).toString()

/**
 * O atraso [ns] é "antes do clique": o valor arredondado, como aparece na tela, é negativo. Zero é
 * "depois": −0,4 ms vira "0 ms depois do clique".
 */
fun antesDoClique(ns: Long): Boolean = msArredondados(ns) < 0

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
 * A linha do atraso no Início, para a [saida] do som de agora, entre as [ultimas] calibrações de cada
 * saída ([calibracaoQueVale]):
 * - a que vale ([linhaDoAtrasoCalibrado]): "Atraso calibrado: 42 ms depois do clique (alto-falante do
 *   celular)." ou "… 12 ms antes do clique (…)." (sem os parênteses, se a saída dela é desconhecida);
 * - a saída de agora é Bluetooth e não tem calibração: "Com fone ou caixa Bluetooth, o atraso ainda não
 *   foi calibrado. …" (tenha ou não outras saídas calibradas);
 * - nenhuma calibração que valha: "Atraso do som ainda não calibrado. … em cerca de 16 segundos." (a
 *   duração vem da [regra]);
 * - outras saídas calibradas, mas não esta: "Atraso ainda não calibrado para a saída do som de agora (…). …".
 */
fun TextosDeFeedback.linhaDoAtraso(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio, regra: RegraDeCalibracao): String {
    linhaDoAtrasoCalibrado(ultimas, saida)?.let { return it }
    if (saida == SaidaDeAudio.BLUETOOTH) return formatar(Texto.ATRASO_NAO_CALIBRADO_BLUETOOTH)
    val nome = nomeDaSaida(saida)
    val algumaVale = calibracaoQueVale(ultimas, SaidaDeAudio.DESCONHECIDA) != null
    if (!algumaVale || nome == null) return formatar(Texto.ATRASO_NAO_CALIBRADO, "segundos" to regra.duracaoS())
    return formatar(Texto.ATRASO_NAO_CALIBRADO_NESTA_SAIDA, "saida" to nome)
}

/**
 * A linha do atraso só quando a [saida] de agora tem uma calibração que vale ("Atraso calibrado: 42 ms
 * depois do clique (alto-falante do celular)."), ou `null`. É a da tela Calibrar o atraso: sem
 * calibração, a tela não repete o convite do Início.
 */
fun TextosDeFeedback.linhaDoAtrasoCalibrado(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio): String? {
    val calibracao = calibracaoQueVale(ultimas, saida)?.calibracao ?: return null
    val ms = milissegundos(calibracao.atrasoNs)
    val antes = antesDoClique(calibracao.atrasoNs)
    val nome = nomeDaSaida(calibracao.saida)
    return when {
        nome == null && antes -> formatar(Texto.ATRASO_CALIBRADO_ANTES_SEM_SAIDA, "ms" to ms)
        nome == null -> formatar(Texto.ATRASO_CALIBRADO_SEM_SAIDA, "ms" to ms)
        antes -> formatar(Texto.ATRASO_CALIBRADO_ANTES, "ms" to ms, "saida" to nome)
        else -> formatar(Texto.ATRASO_CALIBRADO, "ms" to ms, "saida" to nome)
    }
}

/**
 * Os textos fixos da tela Calibrar o atraso: tocar no [pulso] (a instrução principal, também durante
 * a calibração), [como] fazer (com a contagem, os cliques e a duração da [RegraDeCalibracao]), para
 * que serve ([paraQue]), o lembrete do [volume] de mídia e o do [bluetooth].
 */
data class TextoDaCalibracao(val pulso: String, val como: String, val paraQue: String, val volume: String, val bluetooth: String)

fun TextosDeFeedback.calibracao(regra: RegraDeCalibracao): TextoDaCalibracao {
    val grade = regra.grade()
    return TextoDaCalibracao(
        pulso = formatar(Texto.CALIBRACAO_PULSO),
        paraQue = formatar(Texto.CALIBRACAO_PARA_QUE),
        como = formatar(
            Texto.CALIBRACAO_COMO,
            "contagem" to grade.temposDeContagem,
            "cliques" to grade.temposAvaliados,
            "segundos" to regra.duracaoS(),
        ),
        volume = formatar(Texto.CALIBRACAO_VOLUME),
        bluetooth = formatar(Texto.CALIBRACAO_BLUETOOTH),
    )
}

/** O aviso de volume baixo antes de começar, ou `null` se o [volume] de mídia basta pela [regra]. */
fun TextosDeFeedback.volumeBaixo(volume: VolumeDeMidia, regra: RegraDeCalibracao): String? =
    if (regra.volumeBaixo(volume)) formatar(Texto.CALIBRACAO_VOLUME_BAIXO) else null

/**
 * A linha que muda durante a calibração: "Contagem: ainda sem tocar, conte “um e dois e”." e, a partir
 * do último clique da contagem (um tempo antes do primeiro para tocar, para dar tempo de ler), "Depois
 * da contagem, uma tecla a cada clique, até o último.".
 */
fun TextosDeFeedback.faseDaCalibracao(fase: FaseDoMetronomo): String = formatar(
    when (fase) {
        FaseDoMetronomo.CONTAGEM -> Texto.CALIBRACAO_CONTAGEM
        FaseDoMetronomo.AVALIADOS, FaseDoMetronomo.FIM -> Texto.CALIBRACAO_CLIQUES
    },
)

/**
 * O resultado aceito: o [atraso] ("Atraso calibrado: 42 ms depois do clique." ou "… 12 ms antes do
 * clique."), a [saida] do som (ou `null`, desconhecida), a [explicacao] do número (depois ou antes de
 * cada clique) e [guardado]. A variação dos toques não aparece: fica só na medição guardada.
 */
data class TextoDoAtrasoMedido(val atraso: String, val saida: String?, val explicacao: String, val guardado: String)

fun TextosDeFeedback.atrasoMedido(aceita: ResultadoDaCalibracao.Aceita, saida: SaidaDeAudio): TextoDoAtrasoMedido {
    val ms = milissegundos(aceita.atrasoNs)
    val antes = antesDoClique(aceita.atrasoNs)
    return TextoDoAtrasoMedido(
        atraso = formatar(if (antes) Texto.CALIBRACAO_ATRASO_ANTES else Texto.CALIBRACAO_ATRASO, "ms" to ms),
        saida = nomeDaSaida(saida)?.let { formatar(Texto.CALIBRACAO_SAIDA, "saida" to it) },
        explicacao = formatar(if (antes) Texto.CALIBRACAO_ATRASO_ANTES_EXPLICACAO else Texto.CALIBRACAO_ATRASO_EXPLICACAO, "ms" to ms),
        guardado = formatar(Texto.CALIBRACAO_GUARDADO),
    )
}

/**
 * A recusa do Bluetooth: com a [saida] do som da medição em Bluetooth, o atraso fora da faixa, para
 * qualquer lado. Tem um texto próprio ([motivoDaRecusa]) e, na tela, não vem com o atraso que continua
 * valendo: o texto já pede o alto-falante ou um fone com fio e outra calibração.
 */
fun recusaDoBluetooth(motivo: MotivoDaRecusa, saida: SaidaDeAudio): Boolean =
    saida == SaidaDeAudio.BLUETOOTH && (motivo is MotivoDaRecusa.AtrasoGrandeDemais || motivo is MotivoDaRecusa.AdiantadoDemais)

/**
 * Por que não mediu, com o que fazer. Na [recusaDoBluetooth], um texto próprio, que não sugere que o
 * aluno esperou o clique e indica o alto-falante ou um fone com fio. Com a saída desconhecida, os
 * textos de sempre.
 */
fun TextosDeFeedback.motivoDaRecusa(motivo: MotivoDaRecusa, saida: SaidaDeAudio): String = when (motivo) {
    is MotivoDaRecusa.SemHorarioDoSom -> formatar(Texto.CALIBRACAO_SEM_HORARIO_DO_SOM)
    is MotivoDaRecusa.PoucasTeclas ->
        formatar(Texto.CALIBRACAO_POUCAS_TECLAS, "casados" to motivo.casados, "cliques" to motivo.cliques, "minimo" to motivo.minimo)
    is MotivoDaRecusa.Espalhado ->
        formatar(Texto.CALIBRACAO_ESPALHADO, "variacao" to milissegundos(motivo.dispersaoNs), "maxima" to milissegundos(motivo.maximaNs))
    is MotivoDaRecusa.AtrasoGrandeDemais -> if (recusaDoBluetooth(motivo, saida)) {
        formatar(Texto.CALIBRACAO_ATRASO_GRANDE_DEMAIS_BLUETOOTH)
    } else {
        formatar(Texto.CALIBRACAO_ATRASO_GRANDE_DEMAIS, "ms" to milissegundos(motivo.atrasoNs))
    }
    is MotivoDaRecusa.AdiantadoDemais -> if (recusaDoBluetooth(motivo, saida)) {
        formatar(Texto.CALIBRACAO_ATRASO_GRANDE_DEMAIS_BLUETOOTH)
    } else {
        formatar(Texto.CALIBRACAO_ADIANTADO_DEMAIS, "ms" to milissegundos(motivo.atrasoNs))
    }
    MotivoDaRecusa.SaidaMudou -> formatar(Texto.CALIBRACAO_SAIDA_MUDOU)
}

/**
 * Depois de uma calibração que não mediu: "Continua valendo o último atraso calibrado para a saída do
 * som de agora (alto-falante do celular).", pela calibração que [vale] para a saída de agora (sem os
 * parênteses, se a saída dela é desconhecida), ou `null` se não há nenhuma. Sem número.
 */
fun TextosDeFeedback.continuaValendo(vale: CalibracaoSalva?): String? {
    val calibracao = vale?.calibracao ?: return null
    val saida = nomeDaSaida(calibracao.saida) ?: return formatar(Texto.CALIBRACAO_CONTINUA_VALENDO_SEM_SAIDA)
    return formatar(Texto.CALIBRACAO_CONTINUA_VALENDO, "saida" to saida)
}
