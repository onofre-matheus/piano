package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.Metrica
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.progressao.aprova
import kotlin.math.roundToInt

/**
 * O relatório de uma execução do modo espera (PLANO §8 e §10), só texto, na ordem da tela:
 *
 * - [fase]: "Fase 1 · Reconhecimento";
 * - [titulo]: "Aprovada" ou "Não aprovada" (ou "Não aprovada: faltou uma nota", quando é verdade);
 * - [resumo]: "31 de 32 notas de primeira." e "Onde errou: na 3ª repetição.";
 * - [dicaPrincipal] e [outrasDicas] (até 2), por prioridade: notas, sincronia (fase 3), pedal;
 * - [forca]: nas fases que informam a igualdade de força, a força de cada dedo em % da média dos
 *   dedos da mão, só como referência, com a frase do professor (fica fora da disputa das dicas: no
 *   modo espera, a força não gera achado);
 * - [comentarios]: as repetições, como comentário e não como erro;
 * - [progresso]: "Aprovadas seguidas: 1 de 3", "Fase 1 concluída. Próxima: …" ou "Revisão…";
 * - [consolidar]: a sugestão depois de reprovadas seguidas (`consolidar_apos_reprovadas_seguidas`).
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
    val forca: List<String>,
    val comentarios: List<String>,
    val progresso: List<String>,
    val consolidar: String?,
)

/** O relatório só mostra até tantas dicas além da principal (PLANO §8). */
private const val OUTRAS_DICAS_NO_MAXIMO = 2

/**
 * O relatório da [execucao] salva da [fase], com a [situacaoDepois] da fase (já contando esta
 * execução) e se o aluno [usouOPedal] durante ela. A [progressao] diz a próxima fase e quando
 * sugerir consolidar.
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
    repeticoesDoTrecho(fase)
    val resumo = execucao.resumo
    val situacao = execucao.situacao
    require(situacao !is SituacaoDaExecucao.NaoConta) {
        "A execução que não conta não tem relatório: a tela Tocando mostra o motivo e oferece começar de novo"
    }

    val titulo = when {
        situacao == SituacaoDaExecucao.Aprovada -> formatar(Texto.APROVADA)
        fase.aprova(minOf(1.0, (resumo.acertadasNaPrimeira + 1.0) / resumo.notas)) -> formatar(Texto.REPROVADA_POR_UMA)
        else -> formatar(Texto.REPROVADA)
    }

    val linhas = mutableListOf(formatar(Texto.ACERTOS, "acertos" to resumo.acertadasNaPrimeira, "total" to resumo.notas))
    val comErro = resumo.acertoPrimeiraPorGrupo.filterValues { it < 1.0 }.keys.sorted()
    if (comErro.isNotEmpty()) {
        val repeticoes = comErro.map { formatar(Texto.NA_REPETICAO, "repeticao" to it) }
        linhas += formatar(Texto.ONDE_ERROU, "repeticoes" to emLista(repeticoes))
    }

    val dicas = buildList {
        if (situacao == SituacaoDaExecucao.Reprovada) add(formatar(Texto.DICA_NOTAS))
        if (resumo.sincronia?.alerta == true) add(formatar(Texto.DICA_SINCRONIA))
        if (usouOPedal) add(formatar(Texto.DICA_PEDAL))
    }

    val forca = if (Metrica.IGUALDADE_DE_FORCA !in fase.informa) emptyList() else buildList {
        for ((mao, porDedo) in resumo.forcaMediaPorDedo.toSortedMap()) {
            if (porDedo.isEmpty()) continue
            val media = porDedo.values.average()
            val dedos = porDedo.toSortedMap().map { (dedo, valor) ->
                formatar(Texto.FORCA_DO_DEDO, "dedo" to dedo, "pct" to (100 * valor / media).roundToInt())
            }
            add(formatar(Texto.FORCA_DA_MAO, "mao" to nomeDaMao(mao), "dedos" to emLista(dedos)))
        }
        if (isNotEmpty()) add(formatar(Texto.FORCA_SEM_COMPENSAR))
    }

    val comentarios = if (resumo.repeticoesIgnoradas > 0) listOf(formatar(Texto.REPETICOES)) else emptyList()

    val progresso = when {
        execucao.concluiuAFase -> {
            val proxima = progressao.proxima(fase)
            if (proxima != null) {
                listOf(formatar(Texto.FASE_CONCLUIDA, "fase" to fase.numero, "proxima" to proxima.numero, "nome" to proxima.nome))
            } else {
                listOf(
                    formatar(Texto.ULTIMA_FASE_CONCLUIDA, "fase" to fase.numero),
                    formatar(Texto.TODAS_CONCLUIDAS, "ultima" to fase.numero),
                )
            }
        }
        else -> listOf(linhaDoProgresso(situacaoDepois))
    }

    val consolidar = if (situacao == SituacaoDaExecucao.Reprovada && !situacaoDepois.concluida && progressao.sugereConsolidar(situacaoDepois)) {
        if (fase.maos == Maos.JUNTAS) {
            // A mão que mais errou; empate, a direita.
            val mao = resumo.acertoPrimeiraPorMao.entries.sortedBy { it.key.ordinal }.minBy { it.value }.key
            formatar(Texto.CONSOLIDAR_MAOS_JUNTAS, "mao" to nomeDaMao(mao))
        } else {
            formatar(Texto.CONSOLIDAR_UMA_MAO)
        }
    } else {
        null
    }

    return Relatorio(
        fase = faseENome(fase),
        titulo = titulo,
        resumo = linhas,
        dicaPrincipal = dicas.firstOrNull(),
        outrasDicas = dicas.drop(1).take(OUTRAS_DICAS_NO_MAXIMO),
        forca = forca,
        comentarios = comentarios,
        progresso = progresso,
        consolidar = consolidar,
    )
}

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
