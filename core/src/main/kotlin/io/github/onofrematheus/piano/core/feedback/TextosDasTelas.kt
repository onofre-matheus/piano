package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.model.Exercicio
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.model.Trecho
import io.github.onofrematheus.piano.core.progressao.ProgressoDoMundo
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.progressao.acertosParaAprovar

/** O nome da [mao] dentro de uma frase: "direita", "esquerda" ("a mão direita não esperou a esquerda"). */
fun TextosDeFeedback.nomeDaMao(mao: Mao): String = formatar(
    when (mao) {
        Mao.DIREITA -> Texto.MAO_DIREITA
        Mao.ESQUERDA -> Texto.MAO_ESQUERDA
    },
)

/** As mãos de uma fase numa linha só: "Mão direita", "Mão esquerda", "Mãos juntas". */
fun TextosDeFeedback.linhaDasMaos(maos: Maos): String = formatar(
    when (maos) {
        Maos.DIREITA -> Texto.SO_A_DIREITA
        Maos.ESQUERDA -> Texto.SO_A_ESQUERDA
        Maos.JUNTAS -> Texto.MAOS_JUNTAS
    },
)

/** "Fase 1 · Reconhecimento". */
fun TextosDeFeedback.faseENome(fase: Fase): String = formatar(Texto.FASE_E_NOME, "fase" to fase.numero, "nome" to fase.nome)

/** O topo das telas da execução (Tocando e as que vêm depois dela): [titulo] "Fase 1 · Reconhecimento" e [maos] "Mão direita". */
data class CabecalhoDaFase(val titulo: String, val maos: String)

fun TextosDeFeedback.cabecalho(fase: Fase): CabecalhoDaFase = CabecalhoDaFase(faseENome(fase), linhaDasMaos(fase.maos))

/**
 * A linha do progresso de uma fase pela [situacao] dela: "Aprovadas seguidas: 1 de 3"; com as
 * aprovadas já no número pedido mas a fase ainda não concluída (a regra mudou, ADR 0005), avisa que a
 * próxima aprovada conclui; na fase já concluída, "Revisão", sem contagem.
 */
fun TextosDeFeedback.linhaDoProgresso(situacao: SituacaoDaFase): String = when {
    situacao.concluida -> formatar(Texto.REVISAO)
    situacao.aprovadasSeguidas >= situacao.exigidas ->
        formatar(Texto.FALTA_UMA, "aprovadas" to situacao.aprovadasSeguidas, "exigidas" to situacao.exigidas)
    else -> formatar(Texto.APROVADAS_SEGUIDAS, "aprovadas" to situacao.aprovadasSeguidas, "exigidas" to situacao.exigidas)
}

/** Quantas repetições tem o trecho da [fase]: no modo espera, só o trecho "primeiro grupo × N" tem textos. */
internal fun repeticoesDoTrecho(fase: Fase): Int {
    val trecho = fase.trecho
    require(trecho is Trecho.PrimeiroGrupo) {
        "A fase ${fase.numero} é do modo espera com o trecho $trecho; os textos do modo espera falam em " +
            "repetições e só existem para o trecho primeiro_grupo"
    }
    return trecho.repeticoes
}

/** A fase atual no Início: o [numero] (o botão "Abrir a fase 1") e o [texto] "Fase 1 · Reconhecimento". */
data class OpcaoDeFase(val numero: Int, val texto: String)

/**
 * O bloco "Hoje" da tela Início.
 *
 * - [mundo]: "Mundo 1 · Hanon nº 1".
 * - [faseAtual], [maos] e [progresso]: a fase em que o aluno está ("Fase 1 · Reconhecimento", "Mão
 *   direita", "Aprovadas seguidas: 0 de 3"), com o botão que abre a fase; `null` quando todas as
 *   fases que existem foram concluídas.
 * - [todasConcluidas] e [revisar]: quando todas foram concluídas, o texto e o número de cada fase
 *   (um botão "Revisar a fase N" por fase); o bloco passa a se chamar "Revisão".
 */
data class TextoDoInicio(
    val mundo: String,
    val faseAtual: OpcaoDeFase?,
    val maos: String?,
    val progresso: String?,
    val todasConcluidas: String?,
    val revisar: List<Int>,
)

/** O bloco "Hoje" do Início para o mundo [numeroDoMundo] ([exercicio]), dado o [progresso] nele. */
fun TextosDeFeedback.inicio(numeroDoMundo: Int, exercicio: Exercicio, progresso: ProgressoDoMundo, fases: List<Fase>): TextoDoInicio {
    val mundo = formatar(Texto.MUNDO, "mundo" to numeroDoMundo, "titulo" to exercicio.titulo)
    if (progresso.ultimaFaseConcluida) {
        return TextoDoInicio(
            mundo = mundo,
            faseAtual = null,
            maos = null,
            progresso = null,
            todasConcluidas = formatar(Texto.TODAS_CONCLUIDAS, "ultima" to fases.last().numero),
            revisar = fases.map { it.numero },
        )
    }
    val fase = progresso.faseAtual
    return TextoDoInicio(
        mundo = mundo,
        faseAtual = OpcaoDeFase(fase.numero, faseENome(fase)),
        maos = linhaDasMaos(fase.maos),
        progresso = linhaDoProgresso(progresso.situacoes.getValue(fase.numero)),
        todasConcluidas = null,
        revisar = emptyList(),
    )
}

/**
 * A tela Preparação de uma fase do modo espera, de cima para baixo: [titulo] ("Fase 1 ·
 * Reconhecimento"), [maos], [revisao] (só na fase já concluída), [oQueTocar] no livro, [paraAprovar]
 * (o critério da fase, menos na revisão), [semMetronomo], [seErrar], a instrução [contraTensao] (do
 * professor) e, logo antes do botão Começar, [quandoPronto].
 */
data class TextoDaPreparacao(
    val titulo: String,
    val maos: String,
    val revisao: String?,
    val oQueTocar: String,
    val paraAprovar: String?,
    val semMetronomo: String,
    val seErrar: String,
    val contraTensao: String,
    val quandoPronto: String,
)

/**
 * A Preparação da [fase] (modo espera), com as [notas] dela (quantas notas a execução tem), o
 * [exercicio] (quantas notas tem o padrão) e a [situacao] da fase.
 */
fun TextosDeFeedback.preparacao(fase: Fase, exercicio: Exercicio, notas: List<NotaEsperada>, situacao: SituacaoDaFase): TextoDaPreparacao {
    require(fase.modo == Modo.ESPERA) { "A fase ${fase.numero} não é do modo espera" }
    val paraAprovar = if (situacao.concluida) {
        null
    } else {
        formatar(
            if (fase.maos == Maos.JUNTAS) Texto.PARA_PASSAR_DE_FASE_MAOS_JUNTAS else Texto.PARA_PASSAR_DE_FASE,
            "minimo" to fase.acertosParaAprovar(notas.size),
            "total" to notas.size,
            "exigidas" to fase.aprovacao.execucoesSeguidas,
        )
    }
    return TextoDaPreparacao(
        titulo = faseENome(fase),
        maos = linhaDasMaos(fase.maos),
        revisao = if (situacao.concluida) formatar(Texto.REVISAO) else null,
        oQueTocar = formatar(Texto.O_QUE_TOCAR, "notas" to exercicio.subida.graus.size, "repeticoes" to repeticoesDoTrecho(fase)),
        paraAprovar = paraAprovar,
        semMetronomo = formatar(Texto.SEM_METRONOMO),
        seErrar = formatar(Texto.SE_ERRAR),
        contraTensao = formatar(Texto.CONTRA_TENSAO),
        quandoPronto = formatar(Texto.QUANDO_PRONTO),
    )
}

/** "Comece quando quiser, pelo dó.": o aviso da tela Tocando antes da primeira nota certa. */
fun TextosDeFeedback.comece(notas: List<NotaEsperada>): String =
    formatar(Texto.COMECE, "nota" to nomeDaNota(notas.first().alturaMidi))
