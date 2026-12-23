package io.github.onofrematheus.piano.fases

import io.github.onofrematheus.piano.core.feedback.CabecalhoDaFase
import io.github.onofrematheus.piano.core.feedback.Relatorio as RelatorioDoNucleo
import io.github.onofrematheus.piano.core.feedback.TextoDaPreparacao
import io.github.onofrematheus.piano.core.feedback.TextoDoInicio

/**
 * A tela à vista e o que ela mostra. Os textos que dependem da execução vêm prontos do `:core`
 * (`feedback_pt.json`); as telas só os desenham, com os rótulos e botões do `strings.xml`. O
 * `ux/telas.md` descreve cada estado.
 */
sealed interface TelaDasFases {

    /**
     * Início. [hoje] é `null` enquanto carrega; [falhou] se os exercícios não abriram. [atraso] é a
     * linha da calibração para a saída do som de agora ("Atraso calibrado: 42 ms depois do clique
     * (…).", "Atraso do som ainda não calibrado. …", "Atraso ainda não calibrado para a saída do som de
     * agora (…). …" ou o texto do Bluetooth), `null` enquanto carrega ou se não pôde ser lida;
     * acompanha as calibrações guardadas e as trocas de saída.
     */
    data class Inicio(val hoje: TextoDoInicio?, val falhou: Boolean = false, val atraso: String? = null) : TelaDasFases

    data object TestarPiano : TelaDasFases

    /** Calibrar o atraso: o estado dela é do `FluxoDaCalibracao`. */
    data object CalibrarOAtraso : TelaDasFases

    /** Preparação da fase [fase]. [aviso] é o motivo de a última tentativa ter sido encerrada, se foi. */
    data class Preparacao(val fase: Int, val texto: TextoDaPreparacao, val aviso: String? = null) : TelaDasFases

    /**
     * Tocando, em curso: o [cabecalho] ("Fase 1 · Reconhecimento", "Mão direita"), "Repetição 1 de 4",
     * "Nota 1 de 8" e o aviso discreto (ou nada).
     */
    data class Tocando(
        val fase: Int,
        val cabecalho: CabecalhoDaFase,
        val repeticao: String,
        val posicao: String,
        val aviso: String?,
    ) : TelaDasFases

    /** A execução terminou e está sendo salva; logo vem o relatório. */
    data class Salvando(val fase: Int, val cabecalho: CabecalhoDaFase) : TelaDasFases

    /**
     * A execução foi interrompida e não conta ([texto], do professor). [naoGuardou]: os eventos dela
     * não puderam ser guardados.
     */
    data class Interrompida(val fase: Int, val cabecalho: CabecalhoDaFase, val texto: String, val naoGuardou: Boolean = false) : TelaDasFases

    /** A execução terminou, mas não foi possível salvá-la. */
    data class NaoSalvou(val fase: Int, val cabecalho: CabecalhoDaFase) : TelaDasFases

    /** A execução foi salva, mas não foi possível montar o relatório (ler o progresso falhou). */
    data class SemRelatorio(val fase: Int, val cabecalho: CabecalhoDaFase) : TelaDasFases

    /** O relatório da execução que acabou de ser salva. */
    data class Relatorio(val fase: Int, val relatorio: RelatorioDoNucleo) : TelaDasFases
}
