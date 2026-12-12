package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravacaoMidi
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.progressao.aprova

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
 * - [aprovada]: o que o aluno viu no relatório, pela regra da fase naquele momento. Não é recalculado
 *   se o `progression.json` mudar depois.
 * - [resumo]: o que o relatório e o histórico mostram.
 * - [eventosBrutos]: a [GravacaoMidi] no [FormatoMidiBruto] (comprimida).
 */
data class Execucao(
    val exercicio: String,
    val fase: Int,
    val inicioEpochMs: Long,
    val aprovada: Boolean,
    val resumo: ResumoDoModoEspera,
    val eventosBrutos: ByteArray,
    val metadados: MetadadosDaExecucao,
) {
    init {
        require(exercicio.isNotBlank()) { "Execução sem exercício" }
        require(fase >= 1) { "Fase deve ser pelo menos 1: $fase" }
        require(eventosBrutos.isNotEmpty()) { "Execução sem eventos brutos" }
    }

    /** Fração das notas tocadas na primeira tentativa (do [resumo]). */
    val acertoPrimeira: Double get() = resumo.acertoPrimeira

    override fun equals(other: Any?): Boolean =
        other is Execucao &&
            exercicio == other.exercicio &&
            fase == other.fase &&
            inicioEpochMs == other.inicioEpochMs &&
            aprovada == other.aprovada &&
            resumo == other.resumo &&
            eventosBrutos.contentEquals(other.eventosBrutos) &&
            metadados == other.metadados

    override fun hashCode(): Int =
        listOf(exercicio, fase, inicioEpochMs, aprovada, resumo, eventosBrutos.contentHashCode(), metadados).hashCode()
}

/** Uma [Execucao] já salva, com o [id] do repositório e sem os eventos brutos (que vêm à parte). */
data class ExecucaoSalva(
    val id: Long,
    val exercicio: String,
    val fase: Int,
    val inicioEpochMs: Long,
    val aprovada: Boolean,
    val resumo: ResumoDoModoEspera,
    val metadados: MetadadosDaExecucao,
) {
    /** Fração das notas tocadas na primeira tentativa (do [resumo]). */
    val acertoPrimeira: Double get() = resumo.acertoPrimeira
}

/**
 * Monta a [Execucao] de uma tentativa da [fase] no modo espera: aprova pela regra da fase, resume o
 * [resultado], codifica a [gravacao] no [FormatoMidiBruto] e preenche as versões. Comprime os
 * eventos: no app, chame fora da main thread.
 *
 * O `:app` só informa o que é dele: a [versaoDoApp] (`BuildConfig.VERSION_NAME`), o nome do
 * [aparelhoMidi] e o relógio de parede no início ([inicioEpochMs]).
 */
fun execucaoDoModoEspera(
    exercicio: String,
    fase: Fase,
    inicioEpochMs: Long,
    resultado: ResultadoModoEspera,
    gravacao: GravacaoMidi,
    versaoDoApp: String,
    aparelhoMidi: String?,
): Execucao {
    require(fase.modo == Modo.ESPERA) { "A fase ${fase.numero} não é do modo espera" }
    return Execucao(
        exercicio = exercicio,
        fase = fase.numero,
        inicioEpochMs = inicioEpochMs,
        aprovada = fase.aprova(resultado.acertoPrimeira),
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
