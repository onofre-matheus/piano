package io.github.onofrematheus.piano.core.sessao

import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.VERSAO_DAS_REGRAS_DA_CALIBRACAO
import io.github.onofrematheus.piano.core.calibracao.calibrar
import io.github.onofrematheus.piano.core.calibracao.instantesAvancam
import io.github.onofrematheus.piano.core.feedback.Texto
import io.github.onofrematheus.piano.core.feedback.TextoDoAtrasoMedido
import io.github.onofrematheus.piano.core.feedback.TextosDeFeedback
import io.github.onofrematheus.piano.core.feedback.atrasoMedido
import io.github.onofrematheus.piano.core.feedback.faseDaCalibracao
import io.github.onofrematheus.piano.core.feedback.motivoDaRecusa
import io.github.onofrematheus.piano.core.feedback.recusaDoBluetooth
import io.github.onofrematheus.piano.core.metronomo.EstadoDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.GradeDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.midi.MidiEvent

/** Em que pé está uma [TentativaDeCalibracao], com os textos da tela prontos. */
sealed interface EstadoDaCalibracao {

    /** O metrônomo está tocando. [fase]: "Contagem: ainda sem tocar, …" ou "Depois da contagem, uma tecla a cada clique, …". */
    data class Ouvindo(val fase: String) : EstadoDaCalibracao

    /** Mediu: falta só salvar ([TentativaDeCalibracao.paraSalvar]). */
    data class Medida(val texto: TextoDoAtrasoMedido) : EstadoDaCalibracao

    /**
     * Não mediu: o [motivo], com o que fazer (as teclas, o som, o piano desconectado, a saída do som que
     * mudou). Com [mostraContinuaValendo], a tela mostra também o atraso de antes que continua valendo;
     * não com o texto do Bluetooth ([recusaDoBluetooth]), que já pede outra saída e outra calibração.
     */
    data class NaoMedida(val motivo: String, val mostraContinuaValendo: Boolean = true) : EstadoDaCalibracao
}

/**
 * Uma calibração do atraso, do Começar ao resultado (docs/decisoes/0008-metronomo-e-calibracao.md):
 * o metrônomo toca a [grade]; o `:app` passa as teclas ([receber]), o que o metrônomo informa
 * ([metronomo]), a desconexão do piano ([pianoDesconectou]) e a saída do som de agora ([saidaDoSom]).
 * No fim, [calibrar] decide; a aceita fica em [paraSalvar]. Depois de medida ou não medida, nada mais
 * muda.
 *
 * Só a thread da interface a usa.
 */
class TentativaDeCalibracao(val regra: RegraDeCalibracao, private val textos: TextosDeFeedback) {

    val grade: GradeDoMetronomo = regra.grade()

    private val toques = mutableListOf<Long>()

    /** A primeira saída do som conhecida que [saidaDoSom] recebeu: a do Começar. */
    private var saidaNoComeco: SaidaDeAudio? = null

    var estado: EstadoDaCalibracao = EstadoDaCalibracao.Ouvindo(textos.faseDaCalibracao(FaseDoMetronomo.CONTAGEM))
        private set

    /** A calibração aceita, para salvar (só falta a data e a versão do app); `null` até medir. */
    var paraSalvar: CalibracaoParaSalvar? = null
        private set

    /** Um evento do piano: só as notas ligadas contam como toque, e só enquanto o metrônomo toca. */
    fun receber(evento: MidiEvent) {
        if (estado is EstadoDaCalibracao.Ouvindo && evento is MidiEvent.NotaLigada) toques += evento.instanteNs
    }

    fun metronomo(novo: EstadoDoMetronomo) {
        if (estado !is EstadoDaCalibracao.Ouvindo) return
        when (novo) {
            EstadoDoMetronomo.Contagem -> estado = EstadoDaCalibracao.Ouvindo(textos.faseDaCalibracao(FaseDoMetronomo.CONTAGEM))
            EstadoDoMetronomo.Avaliados -> estado = EstadoDaCalibracao.Ouvindo(textos.faseDaCalibracao(FaseDoMetronomo.AVALIADOS))
            is EstadoDoMetronomo.Terminou -> terminar(novo)
            EstadoDoMetronomo.Falhou -> estado = EstadoDaCalibracao.NaoMedida(textos.formatar(Texto.CALIBRACAO_SOM_FALHOU))
        }
    }

    fun pianoDesconectou() {
        if (estado is EstadoDaCalibracao.Ouvindo) {
            estado = EstadoDaCalibracao.NaoMedida(textos.formatar(Texto.CALIBRACAO_PIANO_DESCONECTOU))
        }
    }

    /**
     * A saída do som de agora, sempre pela mesma fonte (no app, o `AudioManager`), do Começar até o fim:
     * a primeira conhecida fica como a do começo. Se depois vier outra conhecida
     * ([SaidaDeAudio.mudou]), a calibração para na hora, sem medir, como com o piano desconectado: não
     * adianta o aluno tocar o resto dos cliques. Uma leitura desconhecida não é troca.
     */
    fun saidaDoSom(saida: SaidaDeAudio) {
        if (estado !is EstadoDaCalibracao.Ouvindo) return
        val doComeco = saidaNoComeco
        if (doComeco == null || doComeco == SaidaDeAudio.DESCONHECIDA) {
            saidaNoComeco = saida
        } else if (SaidaDeAudio.mudou(doComeco, saida)) {
            estado = naoMedida(MotivoDaRecusa.SaidaMudou, saida)
        }
    }

    /**
     * Monta a medição e decide. A saída do som que mudou vem primeiro, como em [calibrar] (a ordem do ADR
     * 0008, §5). Instantes impossíveis (fora da grade ou que não avançam) nunca fecham o app: viram "sem
     * horário do som", como se o celular não tivesse informado nenhum.
     */
    private fun terminar(fim: EstadoDoMetronomo.Terminou) {
        val motivoAntes = when {
            SaidaDeAudio.mudou(fim.saidaNoInicio, fim.saida) -> MotivoDaRecusa.SaidaMudou
            fim.instantesNs.size != grade.totalDeTempos || !instantesAvancam(fim.instantesNs) ->
                MotivoDaRecusa.SemHorarioDoSom(0, regra.minimoDeCliquesCasados)
            else -> null
        }
        if (motivoAntes != null) {
            estado = naoMedida(motivoAntes, fim.saida)
            return
        }
        val medicao = MedicaoDaCalibracao(
            bpm = grade.bpm,
            temposPorCompasso = grade.temposPorCompasso,
            temposDeContagem = grade.temposDeContagem,
            cliquesNs = fim.instantesNs,
            toquesNs = toques.toList(),
            saltosDoRelogio = fim.saltosDoRelogio,
            saidaNoInicio = fim.saidaNoInicio,
            saidaNoFim = fim.saida,
        )
        estado = when (val resultado = calibrar(medicao, regra)) {
            is ResultadoDaCalibracao.Aceita -> {
                paraSalvar = CalibracaoParaSalvar(resultado, fim.saida, medicao)
                EstadoDaCalibracao.Medida(textos.atrasoMedido(resultado, fim.saida))
            }
            is ResultadoDaCalibracao.Recusada -> naoMedida(resultado.motivo, fim.saida)
        }
    }

    private fun naoMedida(motivo: MotivoDaRecusa, saida: SaidaDeAudio): EstadoDaCalibracao.NaoMedida =
        EstadoDaCalibracao.NaoMedida(textos.motivoDaRecusa(motivo, saida), mostraContinuaValendo = !recusaDoBluetooth(motivo, saida))
}

/** Uma calibração aceita, à espera da data e da versão do app para virar uma [Calibracao]. */
class CalibracaoParaSalvar(
    val resultado: ResultadoDaCalibracao.Aceita,
    val saida: SaidaDeAudio,
    val medicao: MedicaoDaCalibracao,
) {
    /** [inicioEpochMs]: o relógio de parede no Começar (só a data). */
    fun calibracao(inicioEpochMs: Long, versaoDoApp: String): Calibracao = Calibracao(
        inicioEpochMs = inicioEpochMs,
        atrasoNs = resultado.atrasoNs,
        dispersaoNs = resultado.dispersaoNs,
        cliquesCasados = resultado.casados,
        cliques = resultado.cliques,
        saida = saida,
        versaoDoApp = versaoDoApp,
        versaoDasRegras = VERSAO_DAS_REGRAS_DA_CALIBRACAO,
        medicao = medicao.relativa(),
    )
}
