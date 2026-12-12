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

/** "Fase 1 · Mão direita" (o topo da tela Tocando). */
fun TextosDeFeedback.faseEMaos(fase: Fase): String =
    formatar(Texto.FASE_E_MAOS, "fase" to fase.numero, "maos" to linhaDasMaos(fase.maos))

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

/** Uma fase que o aluno pode abrir pelo Início: o número e o texto do botão ("Fase 1 · Reconhecimento"). */
data class OpcaoDeFase(val numero: Int, val texto: String)

/**
 * O bloco "Hoje" da tela Início.
 *
 * - [mundo]: "Mundo 1 · Hanon nº 1".
 * - [faseAtual], [maos] e [progresso]: a fase em que o aluno está ("Fase 1 · Reconhecimento", "Mão
 *   direita", "Aprovadas seguidas: 0 de 3"), com o botão Começar; `null` quando todas as fases que
 *   existem foram concluídas.
 * - [todasConcluidas] e [revisar]: quando todas foram concluídas, o texto e um botão por fase.
 */
data class TextoDoInicio(
    val mundo: String,
    val faseAtual: OpcaoDeFase?,
    val maos: String?,
    val progresso: String?,
    val todasConcluidas: String?,
    val revisar: List<OpcaoDeFase>,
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
            revisar = fases.map { OpcaoDeFase(it.numero, faseENome(it)) },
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
 * Reconhecimento"), [maos], [revisao] (só na fase já concluída), [oQueTocar] no livro,
 * [semMetronomo], a instrução [contraTensao] (do professor) e [comece] ("Comece quando quiser, pelo dó.").
 */
data class TextoDaPreparacao(
    val titulo: String,
    val maos: String,
    val revisao: String?,
    val oQueTocar: String,
    val semMetronomo: String,
    val contraTensao: String,
    val comece: String,
)

/**
 * A Preparação da [fase] (modo espera), com as [notas] dela (a primeira dá o "pelo dó"), o
 * [exercicio] (quantas notas tem o padrão) e a [situacao] da fase.
 */
fun TextosDeFeedback.preparacao(fase: Fase, exercicio: Exercicio, notas: List<NotaEsperada>, situacao: SituacaoDaFase): TextoDaPreparacao {
    require(fase.modo == Modo.ESPERA) { "A fase ${fase.numero} não é do modo espera" }
    return TextoDaPreparacao(
        titulo = faseENome(fase),
        maos = linhaDasMaos(fase.maos),
        revisao = if (situacao.concluida) formatar(Texto.REVISAO) else null,
        oQueTocar = formatar(Texto.O_QUE_TOCAR, "notas" to exercicio.subida.graus.size, "repeticoes" to repeticoesDoTrecho(fase)),
        semMetronomo = formatar(Texto.SEM_METRONOMO),
        contraTensao = formatar(Texto.CONTRA_TENSAO),
        comece = comece(notas),
    )
}

/** "Comece quando quiser, pelo dó.": a primeira nota do trecho. */
fun TextosDeFeedback.comece(notas: List<NotaEsperada>): String =
    formatar(Texto.COMECE, "nota" to nomeDaNota(notas.first().alturaMidi))
