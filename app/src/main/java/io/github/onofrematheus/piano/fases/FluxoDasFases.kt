package io.github.onofrematheus.piano.fases

import io.github.onofrematheus.piano.audio.SomDoCelular
import io.github.onofrematheus.piano.calibracao.CalibracoesObservaveis
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.feedback.Relatorio
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.sessao.EstadoDaTentativa
import io.github.onofrematheus.piano.core.sessao.ExecucaoParaSalvar
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.core.sessao.TentativaNoModoEspera
import io.github.onofrematheus.piano.midi.FonteComConexao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** O relógio do app: o monotônico para medir a execução e o de parede só para a data dela. */
interface Relogio {
    /** `System.nanoTime()`: o mesmo domínio dos instantes dos blocos MIDI. */
    fun agoraNs(): Long

    /** `System.currentTimeMillis()`: só a data da execução, nunca para medir tempo. */
    fun agoraEpochMs(): Long

    companion object DoSistema : Relogio {
        override fun agoraNs(): Long = System.nanoTime()
        override fun agoraEpochMs(): Long = System.currentTimeMillis()
    }
}

/**
 * Liga as telas das fases (Início, Preparação, Tocando, Relatório) ao `:core` e ao piano: guarda a
 * tela à vista ([tela]), cria a [TentativaNoModoEspera] no Começar, passa a ela os blocos do piano e
 * a desconexão, salva no fim (em [io], fora da main thread) e monta o relatório. As regras são todas
 * do `:core`; aqui só a ligação.
 *
 * Vive no [FasesViewModel]: girar o celular ou ir para o segundo plano não perde a execução, e os
 * blocos têm um só coletor (nenhum evento em dobro). Tudo roda no dispatcher do [escopo] (no app, a
 * main thread), inclusive a tentativa: alinhar uma nota é rápido. Só salvar e ler o banco vão para
 * [io]. Os métodos públicos são chamados pela interface, nessa mesma thread.
 *
 * Salvar não é cancelado: depois de começar, termina mesmo que o aluno saia da tela ou o ViewModel
 * acabe. Se salvou mas o relatório não pôde ser montado (ler o progresso falhou), a tela diz isso, e
 * não que a execução não conta.
 */
class FluxoDasFases(
    private val escopo: CoroutineScope,
    private val piano: FonteComConexao,
    private val repositorio: RepositorioDeExecucoes,
    /** As calibrações do atraso: o Início mostra a que vale para a saída do [som] de agora, e acompanha as novas. */
    private val calibracoes: CalibracoesObservaveis,
    private val som: SomDoCelular,
    private val carregarMundo: suspend () -> Mundo,
    private val versaoDoApp: String,
    private val relogio: Relogio = Relogio.DoSistema,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** De quanto em quanto tempo conferir o teto de tempo da execução sem teclas chegando. */
    private val intervaloDoRelogioMs: Long = 1_000,
) {
    private val _tela = MutableStateFlow<TelaDasFases>(TelaDasFases.Inicio(hoje = null))
    val tela: StateFlow<TelaDasFases> = _tela.asStateFlow()

    /** Uma por vez: a próxima execução só lê o histórico depois de a anterior ser salva. */
    private val salvando = Mutex()

    /** Muda a cada troca de tela: o que termina depois (carregar, salvar) só vale para a tela em que começou. */
    private var geracao = 0L

    private var mundo: Mundo? = null

    /** A fase da Preparação, do Tocando ou do Relatório, e a situação dela antes da próxima tentativa. */
    private var fase: Fase? = null
    private var situacao: SituacaoDaFase? = null

    private var acompanhamento: Job? = null

    init {
        abrirInicio()
    }

    /**
     * Vai para o Início e recarrega o bloco "Hoje" e a linha do atraso. Descarta a execução em curso,
     * se houver.
     */
    fun abrirInicio() {
        val antes = _tela.value as? TelaDasFases.Inicio
        val minha = trocarDeTela(TelaDasFases.Inicio(hoje = antes?.hoje, atraso = antes?.atraso))
        escopo.launch {
            val hoje = carregar {
                val mundo = mundo()
                mundo.inicio(withContext(io) { mundo.progresso(repositorio) })
            }
            atualizarInicio(minha) { it.copy(hoje = hoje, falhou = hoje == null) }
        }
        acompanharOAtraso(minha)
    }

    /**
     * Enquanto o Início está à vista, a linha do atraso acompanha as calibrações guardadas (também uma
     * que termina de ser guardada depois de o aluno voltar) e a saída do som de agora. Se as
     * calibrações não puderem ser lidas, o "Hoje" aparece assim mesmo, sem a linha.
     */
    private fun acompanharOAtraso(minha: Long) {
        som.atualizar()
        acompanhamento = escopo.launch {
            val mundo = carregar { mundo() } ?: return@launch atualizarInicio(minha) { it.copy(atraso = null) }
            val linhas: Flow<String?> =
                combine(calibracoes.observarUltimasPorSaida(), som.saida) { ultimas, saida -> mundo.linhaDoAtraso(ultimas, saida) }
            linhas
                .catch { emit(null) }
                .collect { linha -> atualizarInicio(minha) { it.copy(atraso = linha) } }
        }
    }

    /** Muda o Início, se ele ainda é a tela em que [minha] começou. */
    private fun atualizarInicio(minha: Long, mudar: (TelaDasFases.Inicio) -> TelaDasFases.Inicio) {
        if (minha != geracao) return
        val inicio = _tela.value as? TelaDasFases.Inicio ?: return
        _tela.value = mudar(inicio)
    }

    fun abrirTestarPiano() {
        trocarDeTela(TelaDasFases.TestarPiano)
    }

    /** O "Calibrar o atraso" do Início. A calibração em si é do `FluxoDaCalibracao`. */
    fun abrirCalibracao() {
        trocarDeTela(TelaDasFases.CalibrarOAtraso)
    }

    /** Abre a Preparação da fase [numero] (o Começar do Início, ou uma fase para revisar). */
    fun prepararFase(numero: Int) {
        val minha = geracao
        escopo.launch {
            val resultado = carregar {
                val mundo = mundo()
                val fase = mundo.progressao.fase(numero)
                Triple(mundo, fase, withContext(io) { mundo.progresso(repositorio) }.situacoes.getValue(numero))
            }
            if (minha != geracao) return@launch
            val (mundo, fase, situacao) = resultado ?: return@launch falhouAoCarregar()
            abrirPreparacao(mundo, fase, situacao, aviso = null)
        }
    }

    /** O Começar da Preparação: só com o piano conectado. */
    fun comecar() {
        if (_tela.value is TelaDasFases.Preparacao) tocar()
    }

    /** O Parar do Tocando: descarta a execução, sem salvar, e volta para a Preparação. */
    fun parar() {
        val mundo = mundo ?: return
        val fase = fase ?: return
        val situacao = situacao ?: return
        if (_tela.value !is TelaDasFases.Tocando) return
        abrirPreparacao(mundo, fase, situacao, aviso = null)
    }

    /** O De novo do Relatório: a mesma fase, direto no Tocando. */
    fun deNovo() {
        if (_tela.value is TelaDasFases.Relatorio) tocar()
    }

    /** O Começar de novo depois da interrupção: a mesma fase, direto no Tocando. */
    fun comecarDeNovo() {
        if (_tela.value is TelaDasFases.Interrompida) tocar()
    }

    /** O "Ir para a fase N" do Relatório, quando esta execução concluiu a fase: a Preparação da seguinte. */
    fun irParaAProximaFase() {
        val proxima = (_tela.value as? TelaDasFases.Relatorio)?.relatorio?.proximaFase ?: return
        prepararFase(proxima)
    }

    /** O voltar do sistema. */
    fun voltar() {
        when (_tela.value) {
            is TelaDasFases.Inicio -> Unit
            is TelaDasFases.Tocando -> parar()
            // Salvando: espera o relatório (o voltar não interrompe o salvamento).
            is TelaDasFases.Salvando -> Unit
            TelaDasFases.TestarPiano, TelaDasFases.CalibrarOAtraso, is TelaDasFases.Preparacao, is TelaDasFases.Interrompida,
            is TelaDasFases.NaoSalvou, is TelaDasFases.SemRelatorio, is TelaDasFases.Relatorio,
            -> abrirInicio()
        }
    }

    private suspend fun mundo(): Mundo = mundo ?: withContext(io) { carregarMundo() }.also { mundo = it }

    /** O [bloco] ou, se ele falhar (o banco ou os arquivos do `:core`), `null`. O cancelamento passa. */
    private suspend fun <T> carregar(bloco: suspend () -> T): T? {
        val resultado = runCatching { bloco() }
        resultado.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return resultado.getOrNull()
    }

    private fun falhouAoCarregar() {
        trocarDeTela(TelaDasFases.Inicio(hoje = null, falhou = true))
    }

    private fun abrirPreparacao(mundo: Mundo, fase: Fase, situacao: SituacaoDaFase, aviso: String?) {
        this.fase = fase
        this.situacao = situacao
        trocarDeTela(TelaDasFases.Preparacao(fase.numero, mundo.preparacao(fase, situacao), aviso))
    }

    /** Uma tentativa em curso, com o que é dela para salvar depois. */
    private class EmCurso(
        val geracao: Long,
        val tentativa: TentativaNoModoEspera,
        val inicioEpochMs: Long,
        val aparelho: String?,
    )

    /** Começa uma tentativa da [fase] atual, se o piano estiver conectado. */
    private fun tocar() {
        val mundo = mundo ?: return
        val fase = fase ?: return
        val situacao = situacao ?: return
        val conectado = piano.estado.value as? EstadoDoPiano.Conectado ?: return
        val minha = trocarDeTela(null)
        val emCurso = EmCurso(
            geracao = minha,
            tentativa = mundo.novaTentativa(fase, situacao, relogio.agoraNs()),
            inicioEpochMs = relogio.agoraEpochMs(),
            aparelho = conectado.nome,
        )
        val tentativa = emCurso.tentativa
        mostrar(tentativa)
        // O Job existe (e está em acompanhamento) antes de os coletores rodarem: se um deles trocar de
        // tela já na inscrição, trocarDeTela cancela este Job, e não um anterior.
        val job = Job(escopo.coroutineContext.job)
        acompanhamento = job
        val noJob = CoroutineScope(escopo.coroutineContext + job)
        // UNDISPATCHED: os coletores se inscrevem já, antes de o Tocando aparecer; os blocos não têm
        // replay, e uma nota tocada antes da inscrição se perderia.
        noJob.launch(start = CoroutineStart.UNDISPATCHED) { piano.blocos.collect { tentativa.receber(it); aoMudar(emCurso) } }
        noJob.launch(start = CoroutineStart.UNDISPATCHED) {
            piano.estado.collect { estado ->
                if (estado !is EstadoDoPiano.Conectado) {
                    tentativa.pianoDesconectou()
                    aoMudar(emCurso)
                }
            }
        }
        noJob.launch {
            while (true) {
                delay(intervaloDoRelogioMs)
                tentativa.verificarTempo(relogio.agoraNs())
                aoMudar(emCurso)
            }
        }
    }

    /** Depois de cada bloco, desconexão ou conferência do tempo: mostra o estado da tentativa ou a encerra. */
    private fun aoMudar(emCurso: EmCurso) {
        if (emCurso.geracao != geracao) return
        val tentativa = emCurso.tentativa
        when (val estado = tentativa.estado) {
            is EstadoDaTentativa.Tocando -> mostrar(tentativa)
            EstadoDaTentativa.Terminou -> salvarETerminar(emCurso)
            is EstadoDaTentativa.Interrompida -> interromper(emCurso, estado.texto)
            is EstadoDaTentativa.Encerrada ->
                abrirPreparacao(checkNotNull(mundo), tentativa.fase, checkNotNull(situacao), aviso = estado.texto)
        }
    }

    private fun mostrar(tentativa: TentativaNoModoEspera) {
        val estado = tentativa.estado as? EstadoDaTentativa.Tocando ?: return
        _tela.value = TelaDasFases.Tocando(tentativa.fase.numero, tentativa.cabecalho, estado.repeticao, estado.posicao, estado.aviso)
    }

    private fun salvarETerminar(emCurso: EmCurso) {
        val mundo = checkNotNull(mundo)
        val tentativa = emCurso.tentativa
        val paraSalvar = checkNotNull(tentativa.paraSalvar)
        val numero = tentativa.fase.numero
        val minha = trocarDeTela(TelaDasFases.Salvando(numero, tentativa.cabecalho))
        escopo.launch {
            val salva = carregar { salvar(emCurso, paraSalvar) }
            if (salva == null) {
                if (minha == geracao) _tela.value = TelaDasFases.NaoSalvou(numero, tentativa.cabecalho)
                return@launch
            }
            // Já está salva: daqui em diante, uma falha só impede o relatório.
            val montado = carregar {
                val depois = withContext(io) { mundo.progresso(repositorio) }.situacoes.getValue(numero)
                Montado(checkNotNull(mundo.relatorio(salva, depois, paraSalvar.usouOPedal)), depois)
            }
            if (minha != geracao) return@launch
            if (montado == null) {
                _tela.value = TelaDasFases.SemRelatorio(numero, tentativa.cabecalho)
                return@launch
            }
            situacao = montado.situacaoDepois
            _tela.value = TelaDasFases.Relatorio(numero, montado.relatorio)
        }
    }

    private class Montado(val relatorio: Relatorio, val situacaoDepois: SituacaoDaFase)

    private fun interromper(emCurso: EmCurso, texto: String) {
        val tentativa = emCurso.tentativa
        val tela = TelaDasFases.Interrompida(tentativa.fase.numero, tentativa.cabecalho, texto)
        val minha = trocarDeTela(tela)
        val paraSalvar = tentativa.paraSalvar ?: return
        escopo.launch {
            // Não conta: guarda os eventos brutos (regra 5); a situação da fase não muda.
            val salva = carregar { salvar(emCurso, paraSalvar) }
            if (salva == null && minha == geracao) _tela.value = tela.copy(naoGuardou = true)
        }
    }

    /**
     * Salva uma de cada vez, fora da main thread (comprimir os eventos e o banco). Não é cancelado,
     * nem enquanto espera a vez: uma execução tocada até o fim não se perde porque o aluno saiu da
     * tela, nem porque outra ainda estava sendo salva.
     */
    private suspend fun salvar(emCurso: EmCurso, paraSalvar: ExecucaoParaSalvar): ExecucaoSalva =
        withContext(NonCancellable + io) {
            salvando.withLock { paraSalvar.salvarEm(repositorio, emCurso.inicioEpochMs, versaoDoApp, emCurso.aparelho) }
        }

    /**
     * Troca de tela: para de acompanhar a tentativa em curso (descartada, se não terminou) e invalida
     * o que ainda ia terminar na tela anterior. Devolve a nova geração.
     */
    private fun trocarDeTela(nova: TelaDasFases?): Long {
        acompanhamento?.cancel()
        acompanhamento = null
        geracao++
        if (nova != null) _tela.value = nova
        return geracao
    }
}
