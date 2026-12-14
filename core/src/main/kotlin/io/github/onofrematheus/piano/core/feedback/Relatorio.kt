package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.Metrica
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.progressao.acertosParaAprovar
import kotlin.math.roundToInt

/**
 * O relatório de uma execução do modo espera (PLANO §8 e §10), só texto, na ordem da tela:
 *
 * - [fase]: "Fase 1 · Reconhecimento";
 * - [titulo]: "Aprovada" ou "Não aprovada" (ou "Não aprovada por uma nota", quando é verdade);
 * - [resumo]: "31 de 32 notas certas de primeira.", na não aprovada "Para aprovar: 31 de 32." e "Onde errou:
 *   na 3ª repetição." (ou "em todas as repetições");
 * - [dicaPrincipal] e [outrasDicas] (até 2), por prioridade: notas (só na não aprovada; nas mãos
 *   juntas, a das duas mãos), sincronia (fase 3), pedal. Depois de reprovadas seguidas
 *   (`consolidar_apos_reprovadas_seguidas`), a sugestão de consolidar toma o lugar da dica de notas;
 * - [volume]: só na aprovada, nas fases que informam a igualdade de força, o volume de cada dedo em %
 *   da média dos dedos da mão (arredondado por `arredondar_volume_pct`), só como referência, com a
 *   frase do professor (no modo espera, o volume não gera achado nem dica);
 * - [comentarios]: as repetições, como comentário e não como erro;
 * - [progresso]: "Aprovadas seguidas: 1 de 3", "Fase 1 concluída. Próxima: …" (na última fase, só
 *   "Fases 1 a 3 concluídas. …") ou "Revisão…";
 * - [proximaFase]: esta execução concluiu a fase e existe uma próxima: o número dela (o botão "Ir para
 *   a fase 2"); `null` nos outros casos.
 *
 * A execução que [não conta][SituacaoDaExecucao.NaoConta] não tem relatório: a tela Tocando mostra o
 * motivo ([textoDeEventosPerdidos] ou o da desconexão) e oferece começar de novo.
 */
data class Relatorio(
    val fase: String,
    val titulo: String,
    val resumo: List<String>,
    val dicaPrincipal: String?,
    val outrasDicas: List<String>,
    val volume: List<String>,
    val comentarios: List<String>,
    val progresso: List<String>,
    val proximaFase: Int?,
)

/** O relatório só mostra até tantas dicas além da principal (PLANO §8). */
private const val OUTRAS_DICAS_NO_MAXIMO = 2

/**
 * O relatório da [execucao] salva da [fase], com a [situacaoDepois] da fase (já contando esta
 * execução) e se o aluno [usouOPedal] durante ela. A [progressao] diz a próxima fase, quando sugerir
 * consolidar e como arredondar o volume.
 */
fun TextosDeFeedback.relatorioDoModoEspera(
    fase: Fase,
    progressao: Progressao,
    execucao: ExecucaoSalva,
    situacaoDepois: SituacaoDaFase,
    usouOPedal: Boolean,
): Relatorio {
    require(fase.modo == Modo.ESPERA) { "A fase ${fase.numero} não é do modo espera" }
    require(execucao.fase == fase.numero) { "A execução é da fase ${execucao.fase}, não da ${fase.numero}" }
    val repeticoes = repeticoesDoTrecho(fase)
    val resumo = execucao.resumo
    val situacao = execucao.situacao
    require(situacao !is SituacaoDaExecucao.NaoConta) {
        "A execução que não conta não tem relatório: a tela Tocando mostra o motivo e oferece começar de novo"
    }
    val aprovada = situacao == SituacaoDaExecucao.Aprovada
    val minimo = fase.acertosParaAprovar(resumo.notas)

    val titulo = when {
        aprovada -> formatar(Texto.APROVADA)
        resumo.acertadasNaPrimeira + 1 >= minimo -> formatar(Texto.REPROVADA_POR_UMA)
        else -> formatar(Texto.REPROVADA)
    }

    val linhas = mutableListOf(formatar(Texto.ACERTOS, "acertos" to resumo.acertadasNaPrimeira, "total" to resumo.notas))
    if (!aprovada) linhas += formatar(Texto.PARA_APROVAR, "minimo" to minimo, "total" to resumo.notas)
    val comErro = resumo.acertoPrimeiraPorGrupo.filterValues { it < 1.0 }.keys.sorted()
    when {
        comErro.isEmpty() -> Unit
        repeticoes > 1 && comErro.size == repeticoes -> linhas += formatar(Texto.ONDE_ERROU_EM_TODAS)
        else -> {
            val onde = comErro.map { formatar(Texto.NA_REPETICAO, "repeticao" to it) }
            linhas += formatar(Texto.ONDE_ERROU, "repeticoes" to emLista(onde))
        }
    }

    val consolidar = !aprovada && !situacaoDepois.concluida && progressao.sugereConsolidar(situacaoDepois)
    val dicas = buildList {
        when {
            consolidar -> add(textoDeConsolidar(fase, execucao))
            !aprovada -> add(formatar(if (fase.maos == Maos.JUNTAS) Texto.DICA_NOTAS_MAOS_JUNTAS else Texto.DICA_NOTAS))
        }
        if (resumo.sincronia?.alerta == true) add(formatar(Texto.DICA_SINCRONIA))
        if (usouOPedal) add(formatar(Texto.DICA_PEDAL))
    }

    val volume = if (!aprovada || Metrica.IGUALDADE_DE_FORCA !in fase.informa) emptyList() else buildList {
        for ((mao, porDedo) in resumo.forcaMediaPorDedo.toSortedMap()) {
            if (porDedo.isEmpty()) continue
            val media = porDedo.values.average()
            val dedos = porDedo.toSortedMap().map { (dedo, valor) ->
                formatar(Texto.FORCA_DO_DEDO, "dedo" to dedo, "pct" to arredondar(100 * valor / media, progressao.arredondarVolumePct))
            }
            add(formatar(Texto.FORCA_DA_MAO, "mao" to nomeDaMao(mao), "dedos" to emLista(dedos)))
        }
        if (isNotEmpty()) add(formatar(Texto.FORCA_SEM_COMPENSAR))
    }

    val comentarios = if (resumo.repeticoesIgnoradas > 0) listOf(formatar(Texto.REPETICOES)) else emptyList()

    val proxima = if (execucao.concluiuAFase) progressao.proxima(fase) else null
    val progresso = when {
        proxima != null ->
            listOf(formatar(Texto.FASE_CONCLUIDA, "fase" to fase.numero, "proxima" to proxima.numero, "nome" to proxima.nome))
        // Na última fase, "Fases 1 a 3 concluídas." já diz que esta também foi.
        execucao.concluiuAFase -> listOf(formatar(Texto.TODAS_CONCLUIDAS, "ultima" to fase.numero))
        else -> listOf(linhaDoProgresso(situacaoDepois))
    }

    return Relatorio(
        fase = faseENome(fase),
        titulo = titulo,
        resumo = linhas,
        dicaPrincipal = dicas.firstOrNull(),
        outrasDicas = dicas.drop(1).take(OUTRAS_DICAS_NO_MAXIMO),
        volume = volume,
        comentarios = comentarios,
        progresso = progresso,
        proximaFase = proxima?.numero,
    )
}

/**
 * A sugestão de consolidar. Nas mãos juntas, com a mão que mais errou (o menor acerto de primeira);
 * empate, a esquerda.
 */
private fun TextosDeFeedback.textoDeConsolidar(fase: Fase, execucao: ExecucaoSalva): String {
    if (fase.maos != Maos.JUNTAS) return formatar(Texto.CONSOLIDAR_UMA_MAO)
    val mao = execucao.resumo.acertoPrimeiraPorMao.entries
        .minWith(compareBy({ it.value }, { if (it.key == Mao.ESQUERDA) 0 else 1 }))
        .key
    return formatar(Texto.CONSOLIDAR_MAOS_JUNTAS, "mao" to nomeDaMao(mao))
}

/** [pct] arredondado ao múltiplo de [passo] mais próximo (5: 79 vira 80, 102,5 vira 105). */
private fun arredondar(pct: Double, passo: Int): Int = (pct / passo).roundToInt() * passo

/** O texto do professor para os blocos perdidos; na fase já concluída, sem a contagem. */
internal fun TextosDeFeedback.textoDeEventosPerdidos(situacao: SituacaoDaFase): String =
    if (situacao.concluida) {
        formatar(Texto.EVENTOS_PERDIDOS_NA_REVISAO)
    } else {
        formatar(Texto.EVENTOS_PERDIDOS, "aprovadas" to situacao.aprovadasSeguidas, "exigidas" to situacao.exigidas)
    }

/** "a", "a e b", "a, b e c", com os separadores do `feedback_pt.json`. */
internal fun TextosDeFeedback.emLista(itens: List<String>): String {
    require(itens.isNotEmpty()) { "Lista vazia" }
    if (itens.size == 1) return itens.single()
    return itens.dropLast(1).joinToString(formatar(Texto.SEPARADOR)) + formatar(Texto.SEPARADOR_FINAL) + itens.last()
}
