package io.github.onofrematheus.piano.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.onofrematheus.piano.ExtrasDeTeste
import io.github.onofrematheus.piano.core.execucao.RepositorioDeExecucoes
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
    carregarMundo: suspend () -> Mundo,
) {
    val estado by piano.estado.collectAsStateWithLifecycle()
    // Na versão de teste, os eventos do teclado virtual entram na mesma lista que os do piano.
    val eventos = remember(piano, extrasDeTeste) { merge(piano.eventos, extrasDeTeste.eventos) }
    // Do escopo da Activity: sobrevivem ao giro do celular.
    val testar: TestarPianoViewModel = viewModel { TestarPianoViewModel() }
    val fases: FasesViewModel = viewModel { FasesViewModel(piano, execucoes, carregarMundo, versao) }
    val fluxo = fases.fluxo
    val tela by fluxo.tela.collectAsStateWithLifecycle()

    // O voltar do sistema: no Início, fecha o app, como sempre; no Tocando, é o Parar; nas outras, volta.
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
        )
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
