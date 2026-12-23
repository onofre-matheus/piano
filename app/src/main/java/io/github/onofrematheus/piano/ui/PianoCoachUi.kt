package io.github.onofrematheus.piano.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.onofrematheus.piano.ExtrasDeTeste
import io.github.onofrematheus.piano.audio.Metronomo
import io.github.onofrematheus.piano.audio.SomDoCelular
import io.github.onofrematheus.piano.calibracao.CalibracaoViewModel
import io.github.onofrematheus.piano.calibracao.CalibracoesObservaveis
import io.github.onofrematheus.piano.calibracao.FluxoDaCalibracao
import io.github.onofrematheus.piano.calibracao.TelaDaCalibracao
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.fases.FasesViewModel
import io.github.onofrematheus.piano.fases.TelaDasFases
import io.github.onofrematheus.piano.midi.FonteComConexao
import kotlinx.coroutines.flow.merge

/**
 * Raiz da interface: mostra a tela que o [FasesViewModel] diz, sem biblioteca de navegação. A tela à
 * vista fica no ViewModel: girar o celular não volta para o Início nem perde a execução.
 */
@Composable
fun PianoCoachUi(
    piano: FonteComConexao,
    extrasDeTeste: ExtrasDeTeste,
    versao: String,
    execucoes: RepositorioDeExecucoes,
    calibracoes: CalibracoesObservaveis,
    metronomo: Metronomo,
    som: SomDoCelular,
    carregarMundo: suspend () -> Mundo,
) {
    val estado by piano.estado.collectAsStateWithLifecycle()
    // Na versão de teste, os eventos do teclado virtual entram na mesma lista que os do piano.
    val eventos = remember(piano, extrasDeTeste) { merge(piano.eventos, extrasDeTeste.eventos) }
    // Do escopo da Activity: sobrevivem ao giro do celular.
    val testar: TestarPianoViewModel = viewModel { TestarPianoViewModel() }
    val fases: FasesViewModel = viewModel { FasesViewModel(piano, execucoes, calibracoes, som, carregarMundo, versao) }
    val calibrar: CalibracaoViewModel = viewModel {
        CalibracaoViewModel(piano, metronomo, calibracoes, som, carregarMundo, versao)
    }
    val fluxo = fases.fluxo
    val tela by fluxo.tela.collectAsStateWithLifecycle()

    // O voltar do sistema: no Início, fecha o app, como sempre; no Tocando (e durante a calibração do
    // atraso), é o Parar; nas outras, volta.
    BackHandler(enabled = tela !is TelaDasFases.Inicio) { fluxo.voltar() }

    when (val atual = tela) {
        is TelaDasFases.Inicio -> TelaInicio(
            estado = estado,
            inicio = atual,
            versao = versao,
            aoAbrirFase = fluxo::prepararFase,
            aoTestarPiano = {
                // Cada visita a Testar o piano começa com a lista vazia.
                testar.recomecar()
                fluxo.abrirTestarPiano()
            },
            aoCalibrar = {
                // Cada visita a Calibrar o atraso começa nas instruções, com o atraso que vale agora.
                calibrar.fluxo.abrir()
                fluxo.abrirCalibracao()
            },
        )
        TelaDasFases.CalibrarOAtraso -> CalibrarOAtraso(estado, calibrar.fluxo, aoVoltar = fluxo::abrirInicio)
        TelaDasFases.TestarPiano -> {
            val dono = LocalLifecycleOwner.current
            // Acompanha só com a tela à vista: para ao voltar para o Início (a tela sai da
            // composição) e enquanto o app está em segundo plano. A lista fica no ViewModel.
            LaunchedEffect(testar, dono, piano, eventos) {
                dono.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    testar.acompanhar(piano.estado, eventos)
                }
            }
            val monitor by testar.monitor.collectAsStateWithLifecycle()
            TelaTestarPiano(
                estado = estado,
                monitor = monitor,
                conteudoDeTeste = { extrasDeTeste.Conteudo() },
            )
        }
        is TelaDasFases.Preparacao -> TelaPreparacao(
            estado = estado,
            preparacao = atual,
            aoComecar = fluxo::comecar,
            aoVoltar = fluxo::abrirInicio,
        )
        is TelaDasFases.Tocando -> TelaTocando(atual, aoParar = fluxo::parar)
        is TelaDasFases.Salvando -> TelaSalvando(atual)
        is TelaDasFases.Interrompida -> TelaInterrompida(
            interrompida = atual,
            estado = estado,
            aoComecarDeNovo = fluxo::comecarDeNovo,
            aoVoltarAoInicio = fluxo::abrirInicio,
        )
        is TelaDasFases.NaoSalvou -> TelaNaoSalvou(atual, aoVoltarAoInicio = fluxo::abrirInicio)
        is TelaDasFases.SemRelatorio -> TelaSemRelatorio(atual, aoVoltarAoInicio = fluxo::abrirInicio)
        is TelaDasFases.Relatorio -> TelaRelatorio(
            tela = atual,
            estado = estado,
            aoDeNovo = fluxo::deNovo,
            aoIrParaAProximaFase = fluxo::irParaAProximaFase,
            aoVoltarAoInicio = fluxo::abrirInicio,
        )
    }
}

/**
 * A tela Calibrar o atraso ligada ao [FluxoDaCalibracao]. O metrônomo só toca com a tela à vista: ir
 * para o segundo plano (ou apagar a tela) para a calibração, e sair da tela também; girar o celular,
 * não (a calibração continua no ViewModel). Durante a calibração, o voltar do sistema é o Parar. Com
 * a tela à vista, o fluxo confere o volume e a saída do som de tempos em tempos.
 */
@Composable
private fun CalibrarOAtraso(
    estado: EstadoDoPiano,
    calibracao: FluxoDaCalibracao,
    aoVoltar: () -> Unit,
) {
    val tela by calibracao.tela.collectAsStateWithLifecycle()
    val atividade = LocalActivity.current
    LifecycleResumeEffect(calibracao) {
        calibracao.vigiarOSom()
        onPauseOrDispose { calibracao.pararDeVigiarOSom() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (atividade?.isChangingConfigurations != true) calibracao.foiParaOSegundoPlano()
    }
    DisposableEffect(calibracao) {
        onDispose {
            if (atividade?.isChangingConfigurations != true) calibracao.sair()
        }
    }
    // Composto depois do BackHandler da raiz: enquanto o metrônomo toca, este tem a vez.
    BackHandler(enabled = tela is TelaDaCalibracao.Ouvindo) { calibracao.parar() }
    TelaCalibrarOAtraso(
        estado = estado,
        calibracao = tela,
        aoComecar = calibracao::comecar,
        aoParar = calibracao::parar,
        aoVoltar = aoVoltar,
    )
}
