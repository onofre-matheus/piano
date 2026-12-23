package io.github.onofrematheus.piano.core.sessao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.calibracao.calibracaoQueVale
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.execucao.progressoDoMundo
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.feedback.Relatorio
import io.github.onofrematheus.piano.core.feedback.TextoDaCalibracao
import io.github.onofrematheus.piano.core.feedback.TextoDaPreparacao
import io.github.onofrematheus.piano.core.feedback.TextoDoInicio
import io.github.onofrematheus.piano.core.feedback.TextosDeFeedback
import io.github.onofrematheus.piano.core.feedback.calibracao
import io.github.onofrematheus.piano.core.feedback.continuaValendo
import io.github.onofrematheus.piano.core.feedback.inicio
import io.github.onofrematheus.piano.core.feedback.linhaDoAtraso
import io.github.onofrematheus.piano.core.feedback.linhaDoAtrasoCalibrado
import io.github.onofrematheus.piano.core.feedback.lerTextosDeFeedback
import io.github.onofrematheus.piano.core.feedback.preparacao
import io.github.onofrematheus.piano.core.feedback.relatorioDoModoEspera
import io.github.onofrematheus.piano.core.feedback.volumeBaixo
import io.github.onofrematheus.piano.core.feedback.repeticoesDoTrecho
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.model.Exercicio
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.ProgressoDoMundo
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.progressao.lerProgressao

/**
 * Um mundo (PLANO §5): um exercício, as fases do `progression.json` e os textos do
 * `feedback_pt.json`. É o que as telas Início, Preparação, Tocando e Relatório usam do `:core`; o
 * `:app` só desenha os textos e liga os botões.
 *
 * Confere, ao criar, que cada fase do modo espera tem os textos de que precisa (o trecho "primeiro
 * grupo × N"): um `progression.json` com outro trecho falha ao abrir o app, não no meio de uma tela.
 */
class Mundo(
    val numero: Int,
    val exercicio: Exercicio,
    val progressao: Progressao,
    val textos: TextosDeFeedback,
) {
    init {
        require(numero >= 1) { "O número do mundo começa em 1: $numero" }
        progressao.fases.filter { it.modo == Modo.ESPERA }.forEach { repeticoesDoTrecho(it) }
    }

    private val notasDaFase = progressao.fases.associate { it.numero to gerarNotas(exercicio, it.trecho, it.maos) }

    /** As notas esperadas da [fase]. */
    fun notas(fase: Fase): List<NotaEsperada> {
        require(progressao.fase(fase.numero) == fase) { "A fase ${fase.numero} não é deste mundo" }
        return notasDaFase.getValue(fase.numero)
    }

    /** Onde o aluno está neste mundo, pelas execuções salvas no [repositorio]. */
    suspend fun progresso(repositorio: RepositorioDeExecucoes): ProgressoDoMundo =
        repositorio.progressoDoMundo(exercicio.id, progressao)

    /** O bloco "Hoje" do Início. */
    fun inicio(progresso: ProgressoDoMundo): TextoDoInicio = textos.inicio(numero, exercicio, progresso, progressao.fases)

    /** A tela Preparação da [fase], com a [situacao] dela. */
    fun preparacao(fase: Fase, situacao: SituacaoDaFase): TextoDaPreparacao =
        textos.preparacao(fase, exercicio, notas(fase), situacao)

    /**
     * Uma tentativa nova da [fase], a partir do Começar ([inicioNs], de `System.nanoTime()`). A
     * [situacaoAntes] da fase vai no texto dos blocos perdidos ("você continua com 1 de 3").
     */
    fun novaTentativa(fase: Fase, situacaoAntes: SituacaoDaFase, inicioNs: Long): TentativaNoModoEspera =
        TentativaNoModoEspera(exercicio.id, fase, notas(fase), textos, progressao, situacaoAntes, inicioNs)

    /**
     * O relatório da execução [salva] (que conta), com a [situacaoDepois] da fase (já contando a
     * execução, de [progresso]); `null` para a que não conta, que não tem relatório.
     */
    fun relatorio(salva: ExecucaoSalva, situacaoDepois: SituacaoDaFase, usouOPedal: Boolean): Relatorio? {
        if (salva.situacao is SituacaoDaExecucao.NaoConta) return null
        val fase = progressao.fase(salva.fase)
        return textos.relatorioDoModoEspera(fase, progressao, salva, situacaoDepois, usouOPedal)
    }

    /** A linha do atraso no Início: a calibração que vale para a [saida] de agora, entre as [ultimas], ou o convite para calibrar. */
    fun linhaDoAtraso(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio): String =
        textos.linhaDoAtraso(ultimas, saida, progressao.calibracao)

    /** A linha do atraso na tela Calibrar o atraso: só se a [saida] de agora tem uma calibração que vale, entre as [ultimas]. */
    fun linhaDoAtrasoCalibrado(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio): String? =
        textos.linhaDoAtrasoCalibrado(ultimas, saida)

    /** Os textos fixos da tela Calibrar o atraso. */
    fun textoDaCalibracao(): TextoDaCalibracao = textos.calibracao(progressao.calibracao)

    /** O aviso de volume de mídia baixo antes de começar, ou `null`. */
    fun volumeBaixo(volume: VolumeDeMidia): String? = textos.volumeBaixo(volume, progressao.calibracao)

    /** Depois de uma calibração que não mediu: o atraso que continua valendo para a [saida] de agora, se houver. */
    fun continuaValendo(ultimas: Collection<CalibracaoSalva>, saida: SaidaDeAudio): String? =
        textos.continuaValendo(calibracaoQueVale(ultimas, saida))

    /** Uma calibração do atraso nova, com a regra do `progression.json`. */
    fun novaCalibracao(): TentativaDeCalibracao = TentativaDeCalibracao(progressao.calibracao, textos)

    companion object {
        /** O mundo 1, Hanon nº 1, dos arquivos que vêm no `:core`. Faz IO: no app, fora da main thread. */
        fun primeiro(): Mundo = Mundo(
            numero = 1,
            exercicio = lerExercicio(Recursos.lerTexto(Recursos.HANON_01)),
            progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO)),
            textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK)),
        )
    }
}
