package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.audio.Metronomo
import io.github.onofrematheus.piano.audio.SessaoDoMetronomo
import io.github.onofrematheus.piano.audio.SomDoCelular
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes
import io.github.onofrematheus.piano.core.feedback.Texto
import io.github.onofrematheus.piano.core.metronomo.EstadoDoMetronomo
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.sessao.EstadoDaCalibracao
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.core.sessao.TentativaDeCalibracao
import io.github.onofrematheus.piano.fases.Relogio
import io.github.onofrematheus.piano.midi.FonteComConexao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Liga a tela Calibrar o atraso ao `:core`, ao piano e ao metrônomo
 * (docs/decisoes/0008-metronomo-e-calibracao.md): no Começar, cria a [TentativaDeCalibracao], toca a
 * grade dela no [metronomo] e passa a ela as teclas, o que o metrônomo informa e a desconexão do
 * piano; no fim, guarda a calibração aceita (em [io], fora da main thread). As regras são todas do
 * `:core`; aqui só a ligação.
 *
 * Vive no [CalibracaoViewModel]: girar o celular não para a calibração. Ir para o segundo plano
 * para ([foiParaOSegundoPlano]), e sair da tela também ([sair]): o som não continua sem a tela. Tudo
 * roda no dispatcher do [escopo] (no app, a main thread); os métodos públicos são chamados pela
 * interface, nessa mesma thread.
 *
 * O [som] do celular diz a saída de agora (vale a calibração dela) e o volume de mídia (o aviso de
 * volume baixo); com a tela à vista, [vigiarOSom] confere os dois a cada [intervaloDoSomMs]. Durante
 * os cliques, a saída de agora vai para a [TentativaDeCalibracao]: se ela muda, o som para na hora.
 */
class FluxoDaCalibracao(
    private val escopo: CoroutineScope,
    private val piano: FonteComConexao,
    private val metronomo: Metronomo,
    private val calibracoes: RepositorioDeCalibracoes,
    private val som: SomDoCelular,
    private val carregarMundo: suspend () -> Mundo,
    private val versaoDoApp: String,
    private val relogio: Relogio = Relogio.DoSistema,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val intervaloDoSomMs: Long = 500,
) {
    private val _tela = MutableStateFlow<TelaDaCalibracao>(TelaDaCalibracao.Carregando)
    val tela: StateFlow<TelaDaCalibracao> = _tela.asStateFlow()

    /** Muda a cada troca de estado: o que termina depois (carregar, salvar) só vale para o estado em que começou. */
    private var geracao = 0L

    private var mundo: Mundo? = null

    /**
     * A última calibração de cada saída do som, lida em [abrir] e relida a cada uma guardada; `null`
     * se não pôde ser lida (a tela abre assim mesmo, sem a linha do atraso).
     */
    private var ultimas: List<CalibracaoSalva>? = null

    private var acompanhamento: Job? = null
    private var sessao: SessaoDoMetronomo? = null
    private var vigia: Job? = null

    /** Cada visita à tela começa aqui: as instruções e o atraso calibrado agora, para a saída do som de agora. */
    fun abrir() {
        val minha = trocarDeTela(TelaDaCalibracao.Carregando)
        escopo.launch {
            val mundo = carregar { mundo() }
            // À parte: se só as calibrações não puderem ser lidas, a tela abre sem a linha do atraso.
            val lidas = if (mundo == null) null else carregar { withContext(io) { calibracoes.ultimasPorSaida() } }
            if (minha != geracao) return@launch
            if (mundo == null) {
                _tela.value = TelaDaCalibracao.NaoAbriu
                return@launch
            }
            ultimas = lidas
            som.atualizar()
            _tela.value = pronta(mundo, aviso = null)
        }
    }

    /**
     * Com a tela à vista (e o app na frente): confere o volume e a saída do som a cada
     * [intervaloDoSomMs], para o aviso de volume baixo e a linha do atraso acompanharem o celular.
     */
    fun vigiarOSom() {
        if (vigia?.isActive == true) return
        vigia = escopo.launch {
            while (true) {
                conferirOSom()
                delay(intervaloDoSomMs)
            }
        }
    }

    fun pararDeVigiarOSom() {
        vigia?.cancel()
        vigia = null
    }

    /**
     * Relê o volume e a saída do som e atualiza o que depende deles nas instruções e no "não mediu".
     * Durante os cliques, só relê a saída: quem acompanha a troca é a calibração em curso.
     */
    fun conferirOSom() {
        val mundo = mundo ?: return
        when (val atual = _tela.value) {
            is TelaDaCalibracao.Pronta -> {
                som.atualizar()
                _tela.value = atual.copy(atual = linhaDoAtraso(mundo), volumeBaixo = volumeBaixo(mundo))
            }
            is TelaDaCalibracao.NaoMedida -> {
                som.atualizar()
                _tela.value = atual.copy(
                    continuaValendo = continuaValendo(mundo, atual.mostraContinuaValendo),
                    volumeBaixo = volumeBaixo(mundo),
                )
            }
            is TelaDaCalibracao.Ouvindo -> som.atualizar()
            TelaDaCalibracao.Carregando, TelaDaCalibracao.Salvando, is TelaDaCalibracao.Medida, TelaDaCalibracao.NaoAbriu -> Unit
        }
    }

    /** O Começar das instruções e o Calibrar de novo do resultado: só com o piano conectado. */
    fun comecar() {
        when (_tela.value) {
            is TelaDaCalibracao.Pronta, is TelaDaCalibracao.Medida, is TelaDaCalibracao.NaoMedida -> tocar()
            TelaDaCalibracao.Carregando, is TelaDaCalibracao.Ouvindo, TelaDaCalibracao.Salvando, TelaDaCalibracao.NaoAbriu -> Unit
        }
    }

    /** O Parar (e o voltar do sistema durante a calibração): descarta a calibração em curso e volta às instruções. */
    fun parar() {
        val mundo = mundo ?: return
        if (_tela.value !is TelaDaCalibracao.Ouvindo) return
        trocarDeTela(pronta(mundo, aviso = null))
    }

    /** O app foi para o segundo plano: a calibração em curso para, e as instruções dizem por quê. */
    fun foiParaOSegundoPlano() {
        val mundo = mundo ?: return
        if (_tela.value !is TelaDaCalibracao.Ouvindo) return
        trocarDeTela(pronta(mundo, aviso = mundo.textos.formatar(Texto.CALIBRACAO_PAROU)))
    }

    /**
     * Saiu da tela (o Voltar) ou o ViewModel acabou: para o som e esquece o estado; a próxima visita
     * começa em [abrir]. Uma calibração que já estava sendo guardada termina de ser guardada.
     */
    fun sair() {
        pararDeVigiarOSom()
        trocarDeTela(TelaDaCalibracao.Carregando)
    }

    private suspend fun mundo(): Mundo = mundo ?: withContext(io) { carregarMundo() }.also { mundo = it }

    /** O [bloco] ou, se ele falhar (o banco ou os arquivos do `:core`), `null`. O cancelamento passa. */
    private suspend fun <T> carregar(bloco: suspend () -> T): T? {
        val resultado = runCatching { bloco() }
        resultado.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return resultado.getOrNull()
    }

    private fun pronta(mundo: Mundo, aviso: String?): TelaDaCalibracao.Pronta =
        TelaDaCalibracao.Pronta(mundo.textoDaCalibracao(), linhaDoAtraso(mundo), aviso, volumeBaixo(mundo))

    /**
     * A linha do atraso calibrado para a saída do som de agora, ou `null` se ela não tem calibração (a
     * tela não repete o convite do Início) ou se as calibrações não puderam ser lidas.
     */
    private fun linhaDoAtraso(mundo: Mundo): String? = ultimas?.let { mundo.linhaDoAtrasoCalibrado(it, som.saida.value) }

    /** O atraso que continua valendo para a saída de agora, se houver e se a tela o [mostra] (não com o texto do Bluetooth). */
    private fun continuaValendo(mundo: Mundo, mostra: Boolean = true): String? =
        if (mostra) mundo.continuaValendo(ultimas.orEmpty(), som.saida.value) else null

    private fun volumeBaixo(mundo: Mundo): String? = som.volumeDeMidia()?.let(mundo::volumeBaixo)

    /** Uma calibração em curso, com o que é dela para guardar depois. */
    private class EmCurso(
        val geracao: Long,
        val tentativa: TentativaDeCalibracao,
        val inicioEpochMs: Long,
        val pulso: String,
    )

    /** Começa uma calibração, se o piano estiver conectado. */
    private fun tocar() {
        val mundo = mundo ?: return
        if (piano.estado.value !is EstadoDoPiano.Conectado) return
        val minha = trocarDeTela(null)
        val emCurso = EmCurso(
            geracao = minha,
            tentativa = mundo.novaCalibracao(),
            inicioEpochMs = relogio.agoraEpochMs(),
            pulso = mundo.textoDaCalibracao().pulso,
        )
        val tentativa = emCurso.tentativa
        aoMudar(emCurso)
        // O Job existe (e está em acompanhamento) antes de os coletores rodarem: se um deles trocar de
        // estado já na inscrição, trocarDeTela cancela este Job, e não um anterior.
        val job = Job(escopo.coroutineContext.job)
        acompanhamento = job
        val noJob = CoroutineScope(escopo.coroutineContext + job)
        // UNDISPATCHED: os coletores do piano se inscrevem já, antes de o som começar; os eventos não
        // têm replay, e uma tecla tocada antes da inscrição se perderia.
        noJob.launch(start = CoroutineStart.UNDISPATCHED) { piano.eventos.collect { tentativa.receber(it) } }
        noJob.launch(start = CoroutineStart.UNDISPATCHED) {
            piano.estado.collect { estado ->
                if (estado !is EstadoDoPiano.Conectado) {
                    tentativa.pianoDesconectou()
                    aoMudar(emCurso)
                }
            }
        }
        // A saída do som de agora, sempre pelo SomDoCelular (a mesma fonte do começo ao fim): a primeira
        // é a do Começar; se mudar no meio, a tentativa para e o som para na hora, como na desconexão.
        som.atualizar()
        noJob.launch(start = CoroutineStart.UNDISPATCHED) {
            som.saida.collect { saida ->
                tentativa.saidaDoSom(saida)
                aoMudar(emCurso)
            }
        }
        if (minha != geracao) return
        val sessao = runCatching { metronomo.tocar(tentativa.grade) }.getOrNull()
        if (sessao == null) {
            tentativa.metronomo(EstadoDoMetronomo.Falhou)
            aoMudar(emCurso)
            return
        }
        this.sessao = sessao
        noJob.launch(start = CoroutineStart.UNDISPATCHED) {
            sessao.estado.collect {
                tentativa.metronomo(it)
                aoMudar(emCurso)
            }
        }
    }

    /** Depois de cada mudança da tentativa: mostra a fase, guarda a medida ou mostra por que não mediu. */
    private fun aoMudar(emCurso: EmCurso) {
        if (emCurso.geracao != geracao) return
        val mundo = checkNotNull(mundo)
        when (val estado = emCurso.tentativa.estado) {
            is EstadoDaCalibracao.Ouvindo -> _tela.value = TelaDaCalibracao.Ouvindo(estado.fase, emCurso.pulso)
            is EstadoDaCalibracao.Medida -> guardar(emCurso, estado)
            is EstadoDaCalibracao.NaoMedida -> trocarDeTela(
                TelaDaCalibracao.NaoMedida(
                    titulo = mundo.textos.formatar(Texto.CALIBRACAO_NAO_MEDIU),
                    motivo = estado.motivo,
                    continuaValendo = continuaValendo(mundo, estado.mostraContinuaValendo),
                    volumeBaixo = volumeBaixo(mundo),
                    mostraContinuaValendo = estado.mostraContinuaValendo,
                ),
            )
        }
    }

    /**
     * Guarda a calibração medida, fora da main thread. Não é cancelado: depois de começar, termina
     * mesmo que o aluno saia da tela.
     */
    private fun guardar(emCurso: EmCurso, medida: EstadoDaCalibracao.Medida) {
        val mundo = checkNotNull(mundo)
        val paraSalvar = checkNotNull(emCurso.tentativa.paraSalvar)
        val minha = trocarDeTela(TelaDaCalibracao.Salvando)
        escopo.launch {
            val salva = carregar {
                withContext(NonCancellable + io) {
                    val calibracao = paraSalvar.calibracao(emCurso.inicioEpochMs, versaoDoApp)
                    calibracao.salva(calibracoes.salvar(calibracao))
                }
            }
            // Relê: a guardada passa a valer para a saída dela (as outras saídas ficam como estavam).
            if (salva != null) ultimas = carregar { withContext(io) { calibracoes.ultimasPorSaida() } }
            if (minha != geracao) return@launch
            _tela.value = if (salva != null) {
                TelaDaCalibracao.Medida(medida.texto)
            } else {
                TelaDaCalibracao.NaoMedida(
                    titulo = null,
                    motivo = mundo.textos.formatar(Texto.CALIBRACAO_NAO_GUARDOU),
                    continuaValendo = continuaValendo(mundo),
                    volumeBaixo = volumeBaixo(mundo),
                )
            }
        }
    }

    /**
     * Troca de estado: para o metrônomo e o acompanhamento da calibração em curso (descartada, se não
     * terminou) e invalida o que ainda ia terminar no estado anterior. Devolve a nova geração.
     */
    private fun trocarDeTela(nova: TelaDaCalibracao?): Long {
        acompanhamento?.cancel()
        acompanhamento = null
        sessao?.parar()
        sessao = null
        geracao++
        if (nova != null) _tela.value = nova
        return geracao
    }
}
