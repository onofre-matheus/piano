package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravacaoMidi
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.concluiCom
import io.github.onofrematheus.piano.core.progressao.situacaoDaExecucao

/**
 * De onde veio uma execução e com que versões ela foi gravada e avaliada: o que é preciso para
 * saber se ela deve ser recalculada a partir dos eventos brutos (docs/decisoes/0005-execucoes-salvas.md).
 *
 * - [versaoDoApp]: `build-<n>`, o `versionName` do APK.
 * - [aparelhoMidi]: o nome do piano como o app o mostra; `null` se o aparelho não tem nome.
 * - [versaoDoFormato]: a de [FormatoMidiBruto] usada nos eventos brutos.
 * - [versaoDasRegras]: a de [AlinhadorModoEspera.VERSAO_DAS_REGRAS] que avaliou a execução.
 * - [blocosPerdidos]: blocos MIDI que não chegaram à gravação (ver [GravacaoMidi.blocosPerdidos]).
 */
data class MetadadosDaExecucao(
    val versaoDoApp: String,
    val aparelhoMidi: String?,
    val versaoDoFormato: Int,
    val versaoDasRegras: Int,
    val blocosPerdidos: Long,
) {
    init {
        require(versaoDoApp.isNotBlank()) { "Versão do app vazia" }
        require(versaoDoFormato >= 1) { "Versão do formato deve ser pelo menos 1: $versaoDoFormato" }
        require(versaoDasRegras >= 1) { "Versão das regras deve ser pelo menos 1: $versaoDasRegras" }
        require(blocosPerdidos >= 0) { "Total de blocos perdidos negativo: $blocosPerdidos" }
    }
}

/**
 * Uma execução avaliada, pronta para salvar (PLANO §4): uma tentativa completa de uma fase.
 *
 * - [exercicio]: o id do exercício (o mundo), como `hanon-01`.
 * - [inicioEpochMs]: o relógio de parede no início, **só para a data no histórico**. Medir a execução
 *   continua com os instantes do `System.nanoTime()`, dentro dos eventos brutos.
 * - [situacao]: aprovada, reprovada ou não conta; o que o aluno viu no relatório, pela regra da fase
 *   naquele momento. É permanente: não é recalculada se o `progression.json` mudar depois.
 * - [concluiuAFase]: esta execução concluiu a fase (também permanente; ver [concluiCom]).
 * - [resumo]: o que o relatório e o histórico mostram.
 * - [eventosBrutos]: a [GravacaoMidi] no [FormatoMidiBruto] (comprimida).
 */
data class Execucao(
    val exercicio: String,
    val fase: Int,
    val inicioEpochMs: Long,
    val situacao: SituacaoDaExecucao,
    val concluiuAFase: Boolean,
    val resumo: ResumoDoModoEspera,
    val eventosBrutos: ByteArray,
    val metadados: MetadadosDaExecucao,
) {
    /** O que a progressão usa desta execução (confere que só uma aprovada conclui a fase). */
    val registro: RegistroDeExecucao = RegistroDeExecucao(situacao, concluiuAFase)

    init {
        require(exercicio.isNotBlank()) { "Execução sem exercício" }
        require(fase >= 1) { "Fase deve ser pelo menos 1: $fase" }
        require(eventosBrutos.isNotEmpty()) { "Execução sem eventos brutos" }
    }

    /** Fração das notas tocadas na primeira tentativa (do [resumo]). */
    val acertoPrimeira: Double get() = resumo.acertoPrimeira

    /** Esta execução depois de salva com o [id] (sem os eventos brutos). */
    fun salva(id: Long): ExecucaoSalva =
        ExecucaoSalva(id, exercicio, fase, inicioEpochMs, situacao, concluiuAFase, resumo, metadados)

    override fun equals(other: Any?): Boolean =
        other is Execucao &&
            exercicio == other.exercicio &&
            fase == other.fase &&
            inicioEpochMs == other.inicioEpochMs &&
            situacao == other.situacao &&
            concluiuAFase == other.concluiuAFase &&
            resumo == other.resumo &&
            eventosBrutos.contentEquals(other.eventosBrutos) &&
            metadados == other.metadados

    override fun hashCode(): Int =
        listOf(exercicio, fase, inicioEpochMs, situacao, concluiuAFase, resumo, eventosBrutos.contentHashCode(), metadados)
            .hashCode()
}

/** Uma [Execucao] já salva, com o [id] do repositório e sem os eventos brutos (que vêm à parte). */
data class ExecucaoSalva(
    val id: Long,
    val exercicio: String,
    val fase: Int,
    val inicioEpochMs: Long,
    val situacao: SituacaoDaExecucao,
    val concluiuAFase: Boolean,
    val resumo: ResumoDoModoEspera,
    val metadados: MetadadosDaExecucao,
) {
    /** O que a progressão usa desta execução (confere que só uma aprovada conclui a fase). */
    val registro: RegistroDeExecucao = RegistroDeExecucao(situacao, concluiuAFase)

    /** Fração das notas tocadas na primeira tentativa (do [resumo]). */
    val acertoPrimeira: Double get() = resumo.acertoPrimeira
}

/**
 * Monta a [Execucao] de uma tentativa da [fase] no modo espera e decide o veredito dela:
 *
 * - **não conta** se o piano desconectou no meio ([pianoDesconectou], que o app informa) ou se
 *   faltam blocos na [gravacao] (`blocosPerdidos > 0`); nesse caso, a desconexão é o motivo
 *   guardado;
 * - senão, aprovada ou reprovada pela regra da fase;
 * - [concluiuAFase] se, depois do [historicoDaFase] (as execuções desta fase já salvas, da mais
 *   antiga para a mais recente), ela conclui a fase pela regra de agora ([concluiCom]).
 *
 * Também resume o [resultado], codifica a [gravacao] no [FormatoMidiBruto] e preenche as versões.
 * Comprime os eventos: chame fora da main thread.
 *
 * **No app, não chame esta função:** use [salvarDoModoEspera], que lê o histórico do repositório. Com
 * um histórico errado (uma lista vazia, por exemplo), a marca de fase concluída sai errada sem aviso;
 * por isso ela exige `@OptIn(MontagemManualDaExecucao::class)` ([MontagemManualDaExecucao]).
 *
 * O `:app` só informa o que é dele: a [versaoDoApp] (`BuildConfig.VERSION_NAME`), o nome do
 * [aparelhoMidi], o relógio de parede no início ([inicioEpochMs]) e se o piano desconectou.
 */
@MontagemManualDaExecucao
fun execucaoDoModoEspera(
    exercicio: String,
    fase: Fase,
    inicioEpochMs: Long,
    resultado: ResultadoModoEspera,
    gravacao: GravacaoMidi,
    versaoDoApp: String,
    aparelhoMidi: String?,
    pianoDesconectou: Boolean,
    historicoDaFase: List<RegistroDeExecucao>,
): Execucao {
    val motivoParaNaoContar = when {
        pianoDesconectou -> MotivoDeNaoContar.PIANO_DESCONECTADO
        gravacao.blocosPerdidos > 0 -> MotivoDeNaoContar.EVENTOS_PERDIDOS
        else -> null
    }
    return montar(
        exercicio, fase, inicioEpochMs, resultado, gravacao, versaoDoApp, aparelhoMidi, historicoDaFase,
        situacao = fase.situacaoDaExecucao(resultado.acertoPrimeira, motivoParaNaoContar),
    )
}

/**
 * Monta a [Execucao] de uma tentativa da [fase] **interrompida** no meio pelo [motivo] (o piano
 * desconectou, ou blocos se perderam): ela não conta, nem a favor nem contra, e os eventos brutos
 * ficam guardados (regra 5). O [resultadoAteAgora] é o das notas tocadas até a interrupção
 * ([AlinhadorModoEspera.resultadoAteAgora]), e é ele que vai no resumo. Se a gravação também perdeu
 * blocos e o piano desconectou, o motivo guardado é a desconexão (ADR 0005).
 *
 * **No app, não chame esta função:** use [salvarInterrompidaDoModoEspera] ([MontagemManualDaExecucao]).
 */
@MontagemManualDaExecucao
fun execucaoInterrompidaDoModoEspera(
    exercicio: String,
    fase: Fase,
    inicioEpochMs: Long,
    resultadoAteAgora: ResultadoModoEspera,
    gravacao: GravacaoMidi,
    versaoDoApp: String,
    aparelhoMidi: String?,
    motivo: MotivoDeNaoContar,
    historicoDaFase: List<RegistroDeExecucao>,
): Execucao = montar(
    exercicio, fase, inicioEpochMs, resultadoAteAgora, gravacao, versaoDoApp, aparelhoMidi, historicoDaFase,
    situacao = SituacaoDaExecucao.NaoConta(motivo),
)

private fun montar(
    exercicio: String,
    fase: Fase,
    inicioEpochMs: Long,
    resultado: ResultadoModoEspera,
    gravacao: GravacaoMidi,
    versaoDoApp: String,
    aparelhoMidi: String?,
    historicoDaFase: List<RegistroDeExecucao>,
    situacao: SituacaoDaExecucao,
): Execucao {
    require(fase.modo == Modo.ESPERA) { "A fase ${fase.numero} não é do modo espera" }
    return Execucao(
        exercicio = exercicio,
        fase = fase.numero,
        inicioEpochMs = inicioEpochMs,
        situacao = situacao,
        concluiuAFase = fase.concluiCom(historicoDaFase, situacao),
        resumo = resumir(resultado, fase),
        eventosBrutos = FormatoMidiBruto.codificar(gravacao),
        metadados = MetadadosDaExecucao(
            versaoDoApp = versaoDoApp,
            aparelhoMidi = aparelhoMidi,
            versaoDoFormato = FormatoMidiBruto.VERSAO,
            versaoDasRegras = AlinhadorModoEspera.VERSAO_DAS_REGRAS,
            blocosPerdidos = gravacao.blocosPerdidos,
        ),
    )
}
