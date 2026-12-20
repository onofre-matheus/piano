package io.github.onofrematheus.piano.core.sessao

import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.execucao.salvarDoModoEspera
import io.github.onofrematheus.piano.core.execucao.salvarInterrompidaDoModoEspera
import io.github.onofrematheus.piano.core.feedback.AvisoDoTocando
import io.github.onofrematheus.piano.core.feedback.CabecalhoDaFase
import io.github.onofrematheus.piano.core.feedback.Texto
import io.github.onofrematheus.piano.core.feedback.TextosDeFeedback
import io.github.onofrematheus.piano.core.feedback.cabecalho
import io.github.onofrematheus.piano.core.feedback.comece
import io.github.onofrematheus.piano.core.feedback.repeticoesDoTrecho
import io.github.onofrematheus.piano.core.feedback.textoDeEventosPerdidos
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravacaoMidi
import io.github.onofrematheus.piano.core.gravacao.GravadorMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.CONTROLE_PEDAL_DE_SUSTENTACAO
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.model.NotaEsperada
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase

/** Em que pé está uma [TentativaNoModoEspera]. */
sealed interface EstadoDaTentativa {

    /**
     * Em curso: a [repeticao] ("Repetição 2 de 4"), a [posicao] dentro dela ("Nota 3 de 8": o passo
     * que o app espera) e o [aviso] discreto (`null` = linha vazia), que fica até a próxima nota certa.
     */
    data class Tocando(val repeticao: String, val posicao: String, val aviso: String?) : EstadoDaTentativa

    /** O último passo foi tocado: salvar ([TentativaNoModoEspera.paraSalvar]) e mostrar o relatório. */
    data object Terminou : EstadoDaTentativa

    /**
     * Interrompida pelo [motivo] (o piano desconectou, ou parte do que foi tocado não chegou): não
     * conta, nem a favor nem contra. [texto] é o do professor; antes da primeira nota certa, a
     * execução nem começou, e o texto não fala em "não conta". Se a execução já tinha começado, os
     * eventos brutos são salvos ([TentativaNoModoEspera.paraSalvar]). O texto e o salvar usam o mesmo
     * critério de "começou" (o do [AlinhadorModoEspera.resultadoAteAgora]).
     */
    data class Interrompida(val motivo: MotivoDeNaoContar, val texto: String) : EstadoDaTentativa

    /**
     * Passou do teto de tempo (`duracao_maxima_da_execucao_min`) ou de tamanho da gravação: é
     * descartada, como no Parar, e [texto] explica.
     */
    data class Encerrada(val texto: String) : EstadoDaTentativa
}

/**
 * Uma tentativa de uma fase do modo espera, do Começar até o fim (US-03): recebe os blocos do piano,
 * grava os eventos brutos ([GravadorMidi]), alinha ([AlinhadorModoEspera]), mantém o aviso discreto
 * ([AvisoDoTocando]) e decide quando termina:
 *
 * - [EstadoDaTentativa.Terminou]: o último passo foi tocado;
 * - [EstadoDaTentativa.Interrompida]: um buraco na sequência dos blocos (parte do que foi tocado não
 *   chegou ao app) ou [pianoDesconectou];
 * - [EstadoDaTentativa.Encerrada]: passou de `duracao_maxima_da_execucao_min` desde o Começar
 *   ([verificarTempo], e também pelo instante de cada bloco) ou a gravação chegou a 95% do teto de
 *   [FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS] (ADR 0005: acima do teto, não se salva).
 *
 * Também nota se o aluno [usouOPedal] de sustentação depois de começar (ou o segurava numa nota certa).
 * O pedal abaixado antes do Começar e mantido parado não envia evento: esse não é percebido.
 *
 * Tem estado: uma instância por tentativa, chamada sempre pela mesma thread. Crie por
 * [Mundo.novaTentativa]. [inicioNs] é o instante do Começar (`System.nanoTime()`).
 */
class TentativaNoModoEspera internal constructor(
    private val exercicio: String,
    val fase: Fase,
    notas: List<NotaEsperada>,
    private val textos: TextosDeFeedback,
    private val progressao: Progressao,
    private val situacaoAntes: SituacaoDaFase,
    private val inicioNs: Long,
) {
    /** O topo da tela Tocando e das que vêm depois: "Fase 1 · Reconhecimento" e "Mão direita". */
    val cabecalho: CabecalhoDaFase = textos.cabecalho(fase)

    private val repeticoes = repeticoesDoTrecho(fase)
    private val alinhador = AlinhadorModoEspera(notas, progressao.ressincronia)
    private val gravador = GravadorMidi(inicioNs)
    private val aviso = AvisoDoTocando(textos, fase.maos, progressao.mostrarANotaAposErradas, textos.comece(notas))
    private var pedalAbaixado = false

    /** O pedal de sustentação ficou abaixado em algum momento depois da primeira nota certa. */
    var usouOPedal: Boolean = false
        private set

    var estado: EstadoDaTentativa = tocando()
        private set

    /**
     * O que salvar, quando a tentativa terminou ou foi interrompida depois de começar; `null` enquanto
     * ela está em curso, quando foi encerrada pelo teto e quando foi interrompida antes da primeira nota
     * certa (a execução só começa nela, ADR 0004). É imutável: pode ser salvo em outra thread.
     */
    var paraSalvar: ExecucaoParaSalvar? = null
        private set

    /** Recebe o próximo bloco do piano. Fora do estado [EstadoDaTentativa.Tocando], não faz nada. */
    fun receber(recebido: BlocoRecebido) {
        if (estado !is EstadoDaTentativa.Tocando) return
        val eventos = gravador.receber(recebido)
        if (gravador.blocosPerdidos > 0) {
            interromper(
                MotivoDeNaoContar.EVENTOS_PERDIDOS,
                seComecou = { textos.textoDeEventosPerdidos(situacaoAntes) },
                seNaoComecou = textos.formatar(Texto.EVENTOS_PERDIDOS_ANTES_DE_COMECAR),
            )
            return
        }
        for (evento in eventos) {
            if (alinhador.terminou) break
            receberEvento(evento)
        }
        when {
            alinhador.terminou -> terminar()
            gravador.bytesDescomprimidos > ENCERRAR_ACIMA_DE_BYTES -> encerrar(textos.formatar(Texto.LONGA_DEMAIS))
            recebido.bloco.instanteNs - inicioNs >= progressao.duracaoMaximaDaExecucaoNs -> encerrarPeloTempo()
            else -> estado = tocando()
        }
    }

    /**
     * O piano desconectou: a tentativa em curso é interrompida e não conta. Antes da primeira nota
     * certa, ela nem começou (ADR 0004): o texto só diz que o piano desconectou.
     */
    fun pianoDesconectou() {
        if (estado !is EstadoDaTentativa.Tocando) return
        interromper(
            MotivoDeNaoContar.PIANO_DESCONECTADO,
            seComecou = { textos.formatar(Texto.PIANO_DESCONECTOU, "repeticao" to repeticaoAtual()) },
            seNaoComecou = textos.formatar(Texto.DESCONECTOU_ANTES_DE_COMECAR),
        )
    }

    /**
     * Encerra a tentativa em curso se já passou `duracao_maxima_da_execucao_min` desde o Começar.
     * [agoraNs] é o `System.nanoTime()` de agora: chame de tempos em tempos (sem teclas, nenhum bloco
     * chega para fazer essa conta).
     */
    fun verificarTempo(agoraNs: Long) {
        if (estado is EstadoDaTentativa.Tocando && agoraNs - inicioNs >= progressao.duracaoMaximaDaExecucaoNs) encerrarPeloTempo()
    }

    private fun receberEvento(evento: MidiEvent) {
        if (evento is MidiEvent.Controle && evento.numero == CONTROLE_PEDAL_DE_SUSTENTACAO) {
            pedalAbaixado = evento.valor >= PEDAL_ABAIXADO_A_PARTIR_DE
            if (pedalAbaixado && alinhador.comecou) usouOPedal = true
            return
        }
        if (evento !is MidiEvent.NotaLigada) return
        val devidas = alinhador.devidas
        val resposta = alinhador.receber(evento)
        if (pedalAbaixado && resposta.temNotaCerta()) usouOPedal = true
        aviso.aoResponder(devidas, resposta)
    }

    private fun tocando(): EstadoDaTentativa.Tocando {
        val posicao = checkNotNull(alinhador.posicaoNoGrupo) { "Em curso, o alinhador ainda não terminou" }
        return EstadoDaTentativa.Tocando(
            repeticao = textos.formatar(Texto.REPETICAO, "repeticao" to repeticaoAtual(), "repeticoes" to repeticoes),
            posicao = textos.formatar(Texto.POSICAO, "nota" to posicao.passo, "notas" to posicao.passos),
            aviso = aviso.texto,
        )
    }

    /** No trecho "primeiro grupo × N", o grupo é a repetição; depois do fim, a última. */
    private fun repeticaoAtual(): Int = alinhador.grupoAtual ?: repeticoes

    private fun terminar() {
        val gravacao = gravador.concluir()
        paraSalvar = ExecucaoParaSalvar(exercicio, fase, alinhador.resultado(), gravacao, motivoDeNaoContar = null, usouOPedal)
        estado = EstadoDaTentativa.Terminou
    }

    /**
     * Interrompe pelo [motivo]. Começou = já há nota para guardar ([AlinhadorModoEspera.resultadoAteAgora]
     * não é `null`; a primeira tecla de um par já conta): então salva e mostra [seComecou]; senão, não
     * salva nada e mostra [seNaoComecou]. Um só critério para os dois, para o texto nunca dizer "não
     * conta" de uma execução que não foi salva, nem o contrário.
     */
    private fun interromper(motivo: MotivoDeNaoContar, seComecou: () -> String, seNaoComecou: String) {
        val gravacao = gravador.concluir()
        val ateAgora = alinhador.resultadoAteAgora()
        paraSalvar = ateAgora?.let { ExecucaoParaSalvar(exercicio, fase, it, gravacao, motivo, usouOPedal) }
        estado = EstadoDaTentativa.Interrompida(motivo, if (ateAgora != null) seComecou() else seNaoComecou)
    }

    private fun encerrarPeloTempo() =
        encerrar(textos.formatar(Texto.TEMPO_ESGOTADO, "minutos" to progressao.duracaoMaximaDaExecucaoMin))

    private fun encerrar(texto: String) {
        gravador.concluir()
        paraSalvar = null
        estado = EstadoDaTentativa.Encerrada(texto)
    }

    private fun RespostaDoAlinhador.temNotaCerta(): Boolean = when (this) {
        is RespostaDoAlinhador.NotaCerta -> true
        is RespostaDoAlinhador.Reavaliadas -> avaliadas.any { it.resposta is RespostaDoAlinhador.NotaCerta }
        else -> false
    }

    companion object {
        /**
         * A gravação é encerrada (e descartada) ao passar de 95% do teto do formato: um bloco do piano
         * tem bem menos que os 5% que sobram (cerca de 77 KiB), então a gravação nunca chega ao teto
         * (um teste confere a folga). Não é um limiar pedagógico: é o teto técnico do banco (ADR 0005).
         */
        const val ENCERRAR_ACIMA_DE_BYTES: Long = FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS.toLong() * 95 / 100

        /** No pedal de sustentação (CC64), de 64 a 127 é abaixado (padrão do MIDI). */
        private const val PEDAL_ABAIXADO_A_PARTIR_DE = 64
    }
}

/**
 * Uma tentativa pronta para salvar: completa ([motivoDeNaoContar] `null`) ou interrompida, com o
 * [resultado] do alinhador (o de até a interrupção) e a [gravacao] dos eventos brutos. Imutável.
 */
class ExecucaoParaSalvar internal constructor(
    private val exercicio: String,
    val fase: Fase,
    private val resultado: ResultadoModoEspera,
    private val gravacao: GravacaoMidi,
    val motivoDeNaoContar: MotivoDeNaoContar?,
    /** Para a dica do pedal no relatório (não fica guardado na execução). */
    val usouOPedal: Boolean,
) {
    /**
     * Salva no [repositorio] ([salvarDoModoEspera] ou [salvarInterrompidaDoModoEspera]) e devolve a
     * execução como ficou salva. Comprime os eventos: chame fora da main thread. [inicioEpochMs] é o
     * relógio de parede do Começar (só para mostrar a data; o tempo da execução vem de [GravacaoMidi]).
     */
    suspend fun salvarEm(repositorio: RepositorioDeExecucoes, inicioEpochMs: Long, versaoDoApp: String, aparelhoMidi: String?): ExecucaoSalva {
        val motivo = motivoDeNaoContar
        return if (motivo == null) {
            repositorio.salvarDoModoEspera(exercicio, fase, inicioEpochMs, resultado, gravacao, versaoDoApp, aparelhoMidi, pianoDesconectou = false)
        } else {
            repositorio.salvarInterrompidaDoModoEspera(exercicio, fase, inicioEpochMs, resultado, gravacao, versaoDoApp, aparelhoMidi, motivo)
        }
    }
}
