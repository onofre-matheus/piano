package io.github.onofrematheus.piano.fases

import io.github.onofrematheus.piano.calibracao.CalibracoesDeTeste
import io.github.onofrematheus.piano.calibracao.SomDeTeste
import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import io.github.onofrematheus.piano.core.feedback.CabecalhoDaFase
import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EstadoDoLeitorMidi
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.midi.FonteComConexao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * As telas das fases ligadas ao `:core` e ao piano, sem a interface: Início, Preparação, Tocando e
 * Relatório, com o teclado de teste e as execuções salvas em memória.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FluxoDasFasesTest {

    private val mundo = Mundo.primeiro()
    private val piano = PianoDeTeste()
    private val repositorio = RepositorioDeTeste()
    private val calibracoes = CalibracoesDeTeste()
    private val som = SomDeTeste()

    /** O relógio de verdade (os blocos do teclado usam `System.nanoTime()`), que o teste pode adiantar. */
    private class RelogioAdiantavel : Relogio {
        var adiantadoNs = 0L
        override fun agoraNs(): Long = System.nanoTime() + adiantadoNs
        override fun agoraEpochMs(): Long = 1_765_500_000_000
    }

    private val relogio = RelogioAdiantavel()

    private val fase1 = CabecalhoDaFase("Fase 1 · Reconhecimento", "Mão direita")

    private fun TestScope.fluxo(fonte: FonteComConexao = piano): FluxoDasFases = FluxoDasFases(
        escopo = backgroundScope,
        piano = fonte,
        repositorio = repositorio,
        calibracoes = calibracoes,
        som = som,
        carregarMundo = { mundo },
        versaoDoApp = "build-42",
        relogio = relogio,
        io = StandardTestDispatcher(testScheduler),
    ).also { runCurrent() }

    /** Toca as notas [de] até [ate] (exclusive) da fase [numero], deixando o app receber cada evento. */
    private fun TestScope.tocar(numero: Int, de: Int = 0, ate: Int = Int.MAX_VALUE) {
        val notas = mundo.notas(mundo.progressao.fase(numero))
        for (nota in notas.subList(de, minOf(ate, notas.size))) piano.tocar(nota.alturaMidi) { runCurrent() }
    }

    /** Toca a fase [numero] inteira, com uma tecla errada (o dó sustenido, fora do padrão) antes de cada nota de [erros]. */
    private fun TestScope.tocarComErros(numero: Int, erros: Set<Int>) {
        mundo.notas(mundo.progressao.fase(numero)).forEachIndexed { i, nota ->
            if (i in erros) piano.tocar(61) { runCurrent() }
            piano.tocar(nota.alturaMidi) { runCurrent() }
        }
    }

    private inline fun <reified T : TelaDasFases> FluxoDasFases.tela(): T {
        val tela = tela.value
        assertTrue("esperava ${T::class.simpleName}, veio $tela", tela is T)
        return tela as T
    }

    @Test
    fun `do Inicio ao Relatorio com 32 notas certas, aprovada e 1 de 3`() = runTest {
        val fluxo = fluxo()
        val hoje = checkNotNull(fluxo.tela<TelaDasFases.Inicio>().hoje)
        assertEquals("Fase 1 · Reconhecimento", hoje.faseAtual?.texto)
        assertEquals("Aprovadas seguidas: 0 de 3", hoje.progresso)

        fluxo.prepararFase(1)
        runCurrent()
        val preparacao = fluxo.tela<TelaDasFases.Preparacao>()
        assertEquals("Quando estiver pronto, toque em Começar.", preparacao.texto.quandoPronto)

        fluxo.comecar()
        assertEquals(
            TelaDasFases.Tocando(1, fase1, "Repetição 1 de 4", "Nota 1 de 8", "Comece quando quiser, pelo dó."),
            fluxo.tela.value,
        )
        tocar(1, ate = 9)
        assertEquals(TelaDasFases.Tocando(1, fase1, "Repetição 2 de 4", "Nota 2 de 8", null), fluxo.tela.value)
        tocar(1, de = 9)
        runCurrent()

        val relatorio = fluxo.tela<TelaDasFases.Relatorio>().relatorio
        assertEquals("Aprovada", relatorio.titulo)
        assertEquals(listOf("32 de 32 notas certas de primeira."), relatorio.resumo)
        assertEquals(listOf("Aprovadas seguidas: 1 de 3"), relatorio.progresso)
        assertNull("a fase não foi concluída: De novo e Voltar ao Início", relatorio.proximaFase)
        val salva = repositorio.execucoes.single()
        assertEquals(SituacaoDaExecucao.Aprovada, salva.situacao)
        assertEquals("build-42", salva.metadados.versaoDoApp)
        assertEquals("Piano de teste", salva.metadados.aparelhoMidi)
        // Cada tecla é um bloco ao abaixar e outro ao soltar; a gravação para na última nota certa,
        // antes de a última tecla subir.
        assertEquals(63, FormatoMidiBruto.decodificar(checkNotNull(runBlocking { repositorio.eventosBrutos(salva.id) })).blocos.size)

        // Voltar ao Início: o 1 de 3.
        fluxo.abrirInicio()
        runCurrent()
        assertEquals("Aprovadas seguidas: 1 de 3", fluxo.tela<TelaDasFases.Inicio>().hoje?.progresso)
    }

    @Test
    fun `De novo vai direto ao Tocando, e a terceira aprovada leva o Ir para a fase 2 a Preparacao dela`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        repeat(3) { vez ->
            if (vez > 0) {
                fluxo.deNovo()
                assertEquals("Repetição 1 de 4", fluxo.tela<TelaDasFases.Tocando>().repeticao)
            }
            tocar(1)
            runCurrent()
        }
        val relatorio = fluxo.tela<TelaDasFases.Relatorio>().relatorio
        assertEquals(listOf("Fase 1 concluída. Próxima: Fase 2 · Espelho."), relatorio.progresso)
        assertEquals(2, relatorio.proximaFase)
        fluxo.irParaAProximaFase()
        runCurrent()
        val fase2 = fluxo.tela<TelaDasFases.Preparacao>()
        assertEquals(2, fase2.fase)
        assertEquals("Fase 2 · Espelho", fase2.texto.titulo)
    }

    @Test
    fun `o piano desconecta no meio, a execucao nao conta, e Comecar de novo so com o piano de volta`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 12)
        piano.desconectar()
        runCurrent()
        assertEquals(
            TelaDasFases.Interrompida(
                1,
                fase1,
                "O piano desconectou na 2ª repetição. Esta execução não conta, nem a favor nem contra. " +
                    "Quando ele voltar, toque em Começar de novo.",
            ),
            fluxo.tela.value,
        )
        val salva = repositorio.execucoes.single()
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), salva.situacao)
        assertEquals(12, salva.resumo.notas)

        fluxo.comecarDeNovo()
        fluxo.tela<TelaDasFases.Interrompida>()
        piano.conectar()
        fluxo.comecarDeNovo()
        assertEquals("Repetição 1 de 4", fluxo.tela<TelaDasFases.Tocando>().repeticao)
        tocar(1)
        runCurrent()
        assertEquals(listOf("Aprovadas seguidas: 1 de 3"), fluxo.tela<TelaDasFases.Relatorio>().relatorio.progresso)
    }

    @Test
    fun `o piano desconecta antes da primeira nota certa, e a execucao nem comecou`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        piano.tocar(62) { runCurrent() } // antes de começar: não conta
        piano.desconectar()
        runCurrent()
        assertEquals(
            TelaDasFases.Interrompida(1, fase1, "O piano desconectou. Quando ele voltar, toque em Começar de novo."),
            fluxo.tela.value,
        )
        assertTrue(repositorio.execucoes.isEmpty())
    }

    @Test
    fun `blocos que nao chegam interrompem na hora`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 3)
        // 80 blocos de uma vez: o buffer do teclado (64) transborda antes de o app ler.
        repeat(40) { piano.tocar(60) {} }
        runCurrent()
        assertEquals(
            "Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra: " +
                "você continua com 0 de 3 aprovadas seguidas. Quando quiser, toque em Começar de novo.",
            fluxo.tela<TelaDasFases.Interrompida>().texto,
        )
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS), repositorio.execucoes.single().situacao)
    }

    /**
     * Uma fonte cujos blocos têm replay (fora do contrato do NoteSource, que não tem): o coletor da
     * tentativa recebe [jaPublicados] na própria inscrição, antes de o Começar terminar.
     */
    private class FonteComReplay(replay: Int, vararg jaPublicados: BlocoRecebido) : FonteComConexao {
        override val eventos = MutableSharedFlow<MidiEvent>()
        override val blocos = MutableSharedFlow<BlocoRecebido>(replay = replay).apply { jaPublicados.forEach { check(tryEmit(it)) } }
        override val estado = MutableStateFlow<EstadoDoPiano>(EstadoDoPiano.Conectado("Piano de teste"))
    }

    private fun bloco(sequencia: Long, instanteNs: Long) =
        BlocoRecebido(sequencia, BlocoMidi(byteArrayOf(0x90.toByte(), 62, 64), instanteNs), EstadoDoLeitorMidi.INICIAL)

    /** As corrotinas ainda ativas no escopo do fluxo. */
    private fun TestScope.ativas(): Int = backgroundScope.coroutineContext.job.children.count { it.isActive }

    @Test
    fun `um bloco que troca de tela ja na inscricao cancela o acompanhamento desta tentativa`() = runTest {
        // Com buraco na sequência (1 e 3): interrompe antes de começar. Replay de 2, porque um bloco
        // sozinho não tem buraco (o gravador conta os buracos entre um bloco e o seguinte).
        val agora = System.nanoTime()
        val comBuraco = fluxo(FonteComReplay(replay = 2, bloco(1, agora), bloco(3, agora)))
        comBuraco.prepararFase(1)
        runCurrent()
        val antes = ativas()
        comBuraco.comecar()
        runCurrent()
        assertEquals(
            TelaDasFases.Interrompida(
                1,
                fase1,
                "Parte do que você tocou não chegou ao app (não foi erro seu). Quando quiser, toque em Começar de novo.",
            ),
            comBuraco.tela.value,
        )
        assertEquals("os coletores e o relógio desta tentativa param", antes, ativas())
        assertTrue("antes de começar: nada a salvar", repositorio.execucoes.isEmpty())
    }

    @Test
    fun `um bloco depois do teto de tempo ja na inscricao, com replay de 1, encerra e cancela o acompanhamento`() = runTest {
        val depoisDoTeto = System.nanoTime() + mundo.progressao.duracaoMaximaDaExecucaoNs + 1_000_000_000
        val fluxo = fluxo(FonteComReplay(replay = 1, bloco(1, depoisDoTeto)))
        fluxo.prepararFase(1)
        runCurrent()
        val antes = ativas()
        fluxo.comecar()
        runCurrent()
        assertEquals(
            "A execução passou de 10 minutos e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.",
            fluxo.tela<TelaDasFases.Preparacao>().aviso,
        )
        assertEquals("os coletores e o relógio desta tentativa param", antes, ativas())
    }

    @Test
    fun `Parar descarta sem salvar e volta para a Preparacao`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 20)
        fluxo.parar()
        assertEquals(null, fluxo.tela<TelaDasFases.Preparacao>().aviso)
        tocar(1, de = 20)
        runCurrent()
        fluxo.tela<TelaDasFases.Preparacao>()
        assertTrue(repositorio.execucoes.isEmpty())

        // O voltar do sistema no Tocando também é Parar.
        fluxo.comecar()
        fluxo.voltar()
        fluxo.tela<TelaDasFases.Preparacao>()
    }

    @Test
    fun `passou de 10 minutos, encerra, descarta e volta para a Preparacao com o aviso`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1, ate = 5)
        relogio.adiantadoNs = 10 * 60_000_000_000L
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(
            "A execução passou de 10 minutos e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.",
            fluxo.tela<TelaDasFases.Preparacao>().aviso,
        )
        assertTrue(repositorio.execucoes.isEmpty())
    }

    @Test
    fun `sem piano, Comecar nao faz nada`() = runTest {
        piano.desconectar()
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        fluxo.tela<TelaDasFases.Preparacao>()
    }

    @Test
    fun `se salvar falhar, a tela diz que nao salvou`() = runTest {
        repositorio.falhar = true
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1)
        runCurrent()
        assertEquals(TelaDasFases.NaoSalvou(1, fase1), fluxo.tela.value)
        fluxo.voltar()
        runCurrent()
        fluxo.tela<TelaDasFases.Inicio>()
    }

    @Test
    fun `se salvou mas o relatorio falhou, a tela nao diz que a execucao nao conta`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        repositorio.falharDepoisDeSalvar = true
        fluxo.comecar()
        tocar(1)
        runCurrent()
        assertEquals(TelaDasFases.SemRelatorio(1, fase1), fluxo.tela.value)
        assertEquals(listOf<SituacaoDaExecucao>(SituacaoDaExecucao.Aprovada), repositorio.execucoes.map { it.situacao })
        fluxo.voltar()
        runCurrent()
        fluxo.tela<TelaDasFases.Inicio>()
    }

    @Test
    fun `com as tres fases concluidas, o Relatorio nao oferece proxima fase e o Inicio oferece revisar`() = runTest {
        val fluxo = fluxo()
        for (numero in 1..3) {
            fluxo.prepararFase(numero)
            runCurrent()
            fluxo.comecar()
            tocar(numero)
            runCurrent()
            repeat(2) {
                fluxo.deNovo()
                tocar(numero)
                runCurrent()
            }
        }
        assertEquals(
            listOf("Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta."),
            fluxo.tela<TelaDasFases.Relatorio>().relatorio.progresso,
        )
        assertNull(fluxo.tela<TelaDasFases.Relatorio>().relatorio.proximaFase)
        fluxo.irParaAProximaFase() // não há fase 4: nada muda
        fluxo.tela<TelaDasFases.Relatorio>()
        fluxo.abrirInicio()
        runCurrent()
        val hoje = checkNotNull(fluxo.tela<TelaDasFases.Inicio>().hoje)
        assertEquals(null, hoje.faseAtual)
        assertEquals(listOf(1, 2, 3), hoje.revisar)
    }

    @Test
    fun `revisar a fase 1 com tres reprovadas nao sugere consolidar e o Inicio continua na fase 2`() = runTest {
        val fluxo = fluxo()
        fluxo.prepararFase(1)
        runCurrent()
        fluxo.comecar()
        tocar(1)
        runCurrent()
        repeat(2) {
            fluxo.deNovo()
            tocar(1)
            runCurrent()
        }
        assertEquals(2, fluxo.tela<TelaDasFases.Relatorio>().relatorio.proximaFase)

        // De volta à fase 1 (revisão), três reprovadas seguidas: 29 de 32 cada.
        repeat(3) {
            fluxo.deNovo()
            tocarComErros(1, setOf(1, 9, 18))
            runCurrent()
            val relatorio = fluxo.tela<TelaDasFases.Relatorio>().relatorio
            assertEquals("Não aprovada", relatorio.titulo)
            assertEquals(listOf("Revisão: esta fase já está concluída."), relatorio.progresso)
            assertNull(relatorio.proximaFase)
            assertTrue(checkNotNull(relatorio.dicaPrincipal).startsWith("Antes de tocar de novo, leia o trecho no livro"))
            assertTrue((listOfNotNull(relatorio.dicaPrincipal) + relatorio.outrasDicas).none { it.startsWith("Vamos consolidar") })
        }
        assertEquals(6, repositorio.execucoes.size)

        fluxo.voltar()
        runCurrent()
        val hoje = checkNotNull(fluxo.tela<TelaDasFases.Inicio>().hoje)
        assertEquals(2, hoje.faseAtual?.numero) // o botão principal: "Abrir a fase 2"
        assertEquals("Aprovadas seguidas: 0 de 3", hoje.progresso)
        assertNotEquals(null, hoje.maos)
    }

    /** Uma calibração aceita, pela [saida]. */
    private fun calibracao(atrasoNs: Long, saida: SaidaDeAudio) = Calibracao(
        inicioEpochMs = 1_765_500_000_000,
        atrasoNs = atrasoNs,
        dispersaoNs = 3_000_000,
        cliquesCasados = 12,
        cliques = 12,
        saida = saida,
        versaoDoApp = "build-42",
        versaoDasRegras = 2,
        medicao = MedicaoDaCalibracao(60, 2, 4, List(16) { it * 1_000_000_000L }, List(12) { (it + 4) * 1_000_000_000L }),
    )

    @Test
    fun `o Inicio mostra o atraso calibrado da saida de agora, e Calibrar o atraso vai e volta`() = runTest {
        val fluxo = fluxo()
        assertEquals(
            "Atraso do som ainda não calibrado. Ele só vai ser usado a partir da fase 4, a primeira com metrônomo; dá para " +
                "calibrar quando quiser, em cerca de 16 segundos.",
            fluxo.tela<TelaDasFases.Inicio>().atraso,
        )

        fluxo.abrirCalibracao()
        assertEquals(TelaDasFases.CalibrarOAtraso, fluxo.tela.value)
        calibracoes.salvar(calibracao(41_600_000, SaidaDeAudio.FONE_COM_FIO))
        // O voltar do sistema leva ao Início, que relê o atraso: calibrado com fio, mas o som sai pelo alto-falante.
        fluxo.voltar()
        runCurrent()
        assertEquals(
            "Atraso ainda não calibrado para a saída do som de agora (alto-falante do celular). Ele só vai ser usado a " +
                "partir da fase 4, a primeira com metrônomo.",
            fluxo.tela<TelaDasFases.Inicio>().atraso,
        )
        // Pluga o fone: a linha troca sozinha.
        som.trocarPara(SaidaDeAudio.FONE_COM_FIO)
        runCurrent()
        assertEquals("Atraso calibrado: 42 ms depois do clique (fone ou caixa com fio).", fluxo.tela<TelaDasFases.Inicio>().atraso)
        // Conecta um Bluetooth, sem calibração: a linha sugere o alto-falante ou um fone com fio.
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        runCurrent()
        assertEquals(
            "Com fone ou caixa Bluetooth, o atraso ainda não foi calibrado. Para as fases com metrônomo, a partir da fase 4, " +
                "prefira o alto-falante do celular ou um fone com fio.",
            fluxo.tela<TelaDasFases.Inicio>().atraso,
        )
        assertTrue("relê a saída ao abrir o Início", som.atualizacoes > 0)
    }

    @Test
    fun `uma calibracao guardada com o Inicio ja a vista aparece nele`() = runTest {
        val fluxo = fluxo()
        // O aluno voltou ao Início enquanto o atraso ainda era guardado: o Início acompanha.
        calibracoes.salvar(calibracao(-12_000_000, SaidaDeAudio.ALTO_FALANTE))
        runCurrent()
        assertEquals("Atraso calibrado: 12 ms antes do clique (alto-falante do celular).", fluxo.tela<TelaDasFases.Inicio>().atraso)
        // Fora do Início, a linha não é mais acompanhada; de volta, vale a mais nova da saída.
        fluxo.abrirTestarPiano()
        calibracoes.salvar(calibracao(20_000_000, SaidaDeAudio.ALTO_FALANTE))
        runCurrent()
        assertEquals(TelaDasFases.TestarPiano, fluxo.tela.value)
        fluxo.abrirInicio()
        runCurrent()
        assertEquals("Atraso calibrado: 20 ms depois do clique (alto-falante do celular).", fluxo.tela<TelaDasFases.Inicio>().atraso)
    }

    @Test
    fun `se a calibracao nao puder ser lida, o Inicio aparece sem a linha do atraso`() = runTest {
        calibracoes.falharAoLer = true
        val fluxo = fluxo()
        val inicio = fluxo.tela<TelaDasFases.Inicio>()
        assertNull(inicio.atraso)
        assertEquals(false, inicio.falhou)
        assertNotEquals(null, inicio.hoje)
    }
}
