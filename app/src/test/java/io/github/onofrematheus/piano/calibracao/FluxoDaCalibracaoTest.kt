package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.fases.PianoDeTeste
import io.github.onofrematheus.piano.fases.Relogio
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A tela Calibrar o atraso ligada ao `:core`, ao piano e ao metrônomo, sem a interface: o metrônomo
 * é o [MetronomoDeTeste] (sem som; o teste diz quando cada clique soou), as teclas vêm do
 * `FakeNoteSource` e as calibrações ficam em memória. Os textos conferidos são os do `ux/telas.md`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FluxoDaCalibracaoTest {

    private val mundo = Mundo.primeiro()
    private val piano = PianoDeTeste()
    private val metronomo = MetronomoDeTeste()
    private val calibracoes = CalibracoesDeTeste()

    private val relogio = object : Relogio {
        override fun agoraNs(): Long = System.nanoTime()
        override fun agoraEpochMs(): Long = 1_766_000_000_000
    }

    private fun TestScope.fluxo(): FluxoDaCalibracao = FluxoDaCalibracao(
        escopo = backgroundScope,
        piano = piano,
        metronomo = metronomo,
        calibracoes = calibracoes,
        carregarMundo = { mundo },
        versaoDoApp = "build-42",
        relogio = relogio,
        io = StandardTestDispatcher(testScheduler),
    ).also {
        it.abrir()
        runCurrent()
    }

    /** Toca uma tecla [atrasoMs] depois de cada clique para tocar junto (os de índice [quais] entre os avaliados). */
    private fun TestScope.tocarJunto(cliques: List<Long>, atrasoMs: Long, quais: Iterable<Int> = 0 until 8) {
        for (i in quais) {
            val instante = cliques[2 + i] + atrasoMs * 1_000_000
            piano.teclado.abaixar(60, instante)
            runCurrent()
            piano.teclado.soltar(60, instante + 100_000_000)
            runCurrent()
        }
    }

    private val instrucoes = Instrucoes(
        paraQue = "O som do celular sai com um pequeno atraso, e o piano leva um instante para avisar o app. " +
            "Medindo esse atraso, o app sabe se você tocou no tempo do metrônomo.",
        como = "Ao tocar em Começar, o metrônomo dá 2 cliques de contagem: só ouça. Depois vêm mais 8: " +
            "toque qualquer tecla do piano junto com cada um, no tempo, como se tocasse com o metrônomo. " +
            "Leva cerca de 10 segundos.",
    )

    private class Instrucoes(val paraQue: String, val como: String)

    @Test
    fun `abre nas instrucoes, com o atraso ainda nao calibrado`() = runTest {
        val fluxo = fluxo()
        runCurrent()
        val pronta = fluxo.tela.value as TelaDaCalibracao.Pronta
        assertEquals("Atraso ainda não calibrado.", pronta.atual)
        assertEquals(instrucoes.paraQue, pronta.texto.paraQue)
        assertEquals(instrucoes.como, pronta.texto.como)
        assertEquals(
            "Com fone ou caixa Bluetooth, o atraso é maior e muda de um aparelho para outro. " +
                "Sempre que trocar de fone, caixa ou alto-falante, calibre de novo.",
            pronta.texto.bluetooth,
        )
        assertNull(pronta.aviso)
        assertTrue(metronomo.sessoes.isEmpty())
    }

    @Test
    fun `sem o piano conectado, o Comecar nao faz nada`() = runTest {
        piano.desconectar()
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Pronta)
        assertTrue(metronomo.sessoes.isEmpty())
    }

    @Test
    fun `contagem, cliques, teclas junto, e o atraso medido fica guardado`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val durante = "Qualquer tecla serve, uma vez a cada clique, até o último."
        assertEquals(TelaDaCalibracao.Ouvindo("Contagem: só ouça.", durante), fluxo.tela.value)
        val sessao = metronomo.ultima
        assertEquals(60, sessao.grade.bpm)
        assertEquals(2, sessao.grade.temposDeContagem)
        assertEquals(8, sessao.grade.temposAvaliados)

        sessao.avaliados()
        runCurrent()
        assertEquals(TelaDaCalibracao.Ouvindo("Agora toque junto com cada clique.", durante), fluxo.tela.value)

        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        sessao.terminar(cliques, SaidaDeAudio.ALTO_FALANTE)
        runCurrent()

        val medida = fluxo.tela.value as TelaDaCalibracao.Medida
        assertEquals("Atraso do seu celular: 42 ms.", medida.texto.atraso)
        assertEquals("Saída do som: alto-falante do celular.", medida.texto.saida)
        assertEquals("Variação dos seus toques: 0 ms (o app aceita até 30 ms).", medida.texto.variacao)
        assertEquals("Guardado. O app vai descontar esse atraso nas fases com metrônomo.", medida.texto.guardado)

        val salva = calibracoes.todas.single().calibracao
        assertEquals(42_000_000L, salva.atrasoNs)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, salva.saida)
        assertEquals(8, salva.cliquesCasados)
        assertEquals("build-42", salva.versaoDoApp)
        assertEquals(1_766_000_000_000, salva.inicioEpochMs)
        // A medição bruta fica, relativa ao primeiro clique: os 10 cliques e as 8 teclas.
        assertEquals(0L, salva.medicao.cliquesNs.first())
        assertEquals(8, salva.medicao.toquesNs.size)
        assertEquals(2_042_000_000L, salva.medicao.toquesNs.first())

        // A próxima visita mostra o atraso que vale agora.
        fluxo.sair()
        assertTrue(sessao.parada)
        fluxo.abrir()
        runCurrent()
        assertEquals("Atraso calibrado: 42 ms (alto-falante do celular).", (fluxo.tela.value as TelaDaCalibracao.Pronta).atual)
    }

    @Test
    fun `teclas antes dos cliques dao o texto de quem tocou antes`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = -12)
        sessao.terminar(cliques, SaidaDeAudio.DESCONHECIDA)
        runCurrent()
        val medida = fluxo.tela.value as TelaDaCalibracao.Medida
        assertEquals(
            "Atraso do seu celular: quase nenhum. Você tocou, em média, 12 ms antes dos cliques; o app vai levar isso em conta.",
            medida.texto.atraso,
        )
        assertNull(medida.texto.saida)
        assertEquals(-12_000_000L, calibracoes.todas.single().calibracao.atrasoNs)
    }

    @Test
    fun `poucas teclas nao medem, e o atraso de antes continua valendo`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 37_000_000))
        val fluxo = fluxo()
        assertEquals("Atraso calibrado: 37 ms (fone ou caixa Bluetooth).", (fluxo.tela.value as TelaDaCalibracao.Pronta).atual)
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 40, quais = 0 until 3)
        sessao.terminar(cliques)
        runCurrent()
        assertEquals(
            TelaDaCalibracao.NaoMedida(
                titulo = "Não foi possível medir o atraso.",
                motivo = "Só 3 dos 8 cliques tiveram uma tecla junto, e o app precisa de pelo menos 6. " +
                    "Toque uma tecla a cada clique, do primeiro ao último.",
                continuaValendo = "Continua valendo o atraso calibrado antes: 37 ms.",
            ),
            fluxo.tela.value,
        )
        // A recusada não é guardada.
        assertEquals(1, calibracoes.todas.size)
    }

    @Test
    fun `sem os instantes dos cliques, nao mede e diz por que`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 40)
        sessao.terminar(List(cliques.size) { null })
        runCurrent()
        val nao = fluxo.tela.value as TelaDaCalibracao.NaoMedida
        assertEquals(
            "O celular não informou quando os cliques tocaram, então não dá para medir. " +
                "Se estiver com fone ou caixa Bluetooth, tente com o alto-falante do celular.",
            nao.motivo,
        )
        assertNull(nao.continuaValendo)
    }

    @Test
    fun `o piano desconectar no meio para o metronomo e diz o que fazer`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        piano.desconectar()
        runCurrent()
        assertEquals(
            TelaDaCalibracao.NaoMedida(
                titulo = "Não foi possível medir o atraso.",
                motivo = "O piano desconectou durante a calibração. Quando ele voltar, toque em Calibrar de novo.",
                continuaValendo = null,
            ),
            fluxo.tela.value,
        )
        assertTrue(sessao.parada)

        // Calibrar de novo só volta a tocar com o piano conectado.
        fluxo.comecar()
        runCurrent()
        assertEquals(1, metronomo.sessoes.size)
        piano.conectar()
        fluxo.comecar()
        runCurrent()
        assertEquals(2, metronomo.sessoes.size)
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
    }

    @Test
    fun `se o som falha, nao mede e diz o que fazer`() = runTest {
        val somFalhou = "Não foi possível tocar o som do metrônomo. Feche os apps que estejam usando o som e toque em Calibrar de novo."
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        metronomo.ultima.falhar()
        runCurrent()
        assertEquals(somFalhou, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo)

        // Também quando o som nem chega a abrir.
        metronomo.falharAoTocar = true
        fluxo.comecar()
        runCurrent()
        assertEquals(somFalhou, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo)
    }

    @Test
    fun `Parar volta as instrucoes e para o som, sem guardar nada`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        fluxo.parar()
        runCurrent()
        val pronta = fluxo.tela.value as TelaDaCalibracao.Pronta
        assertNull(pronta.aviso)
        assertTrue(sessao.parada)
        // O que o metrônomo ainda dissesse depois não muda nada.
        sessao.terminar(sessao.cliques(primeiroNs = System.nanoTime()))
        runCurrent()
        assertEquals(pronta, fluxo.tela.value)
        assertTrue(calibracoes.todas.isEmpty())
    }

    @Test
    fun `ir para o segundo plano para a calibracao, com o aviso`() = runTest {
        val fluxo = fluxo()
        // Sem calibração em curso, nada muda.
        fluxo.foiParaOSegundoPlano()
        assertNull((fluxo.tela.value as TelaDaCalibracao.Pronta).aviso)

        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        fluxo.foiParaOSegundoPlano()
        runCurrent()
        assertEquals(
            "A calibração parou porque o app saiu da tela. Quando quiser, toque em Começar.",
            (fluxo.tela.value as TelaDaCalibracao.Pronta).aviso,
        )
        assertTrue(sessao.parada)
    }

    @Test
    fun `se nao der para guardar, diz que mediu mas nao guardou`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 37_000_000))
        calibracoes.falhar = true
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        sessao.terminar(cliques)
        runCurrent()
        assertEquals(
            TelaDaCalibracao.NaoMedida(
                titulo = null,
                motivo = "O atraso foi medido, mas não foi possível guardá-lo. Toque em Calibrar de novo.",
                continuaValendo = "Continua valendo o atraso calibrado antes: 37 ms.",
            ),
            fluxo.tela.value,
        )
    }

    @Test
    fun `Calibrar de novo, depois de medir, comeca outra calibracao`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val primeira = metronomo.ultima
        val cliques = primeira.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        primeira.terminar(cliques)
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Medida)

        fluxo.comecar()
        runCurrent()
        assertEquals(2, metronomo.sessoes.size)
        assertFalse(metronomo.ultima.parada)
        assertEquals("Contagem: só ouça.", (fluxo.tela.value as TelaDaCalibracao.Ouvindo).fase)
    }

    @Test
    fun `sem conseguir ler a ultima calibracao, a tela diz que nao abriu`() = runTest {
        val quebrado = object : RepositorioDeCalibracoes {
            override suspend fun salvar(calibracao: Calibracao): Long = error("não usado")
            override suspend fun ultima(): CalibracaoSalva? = error("falha simulada ao ler")
        }
        val fluxo = FluxoDaCalibracao(
            escopo = backgroundScope,
            piano = piano,
            metronomo = metronomo,
            calibracoes = quebrado,
            carregarMundo = { mundo },
            versaoDoApp = "build-42",
            relogio = relogio,
            io = StandardTestDispatcher(testScheduler),
        )
        fluxo.abrir()
        runCurrent()
        assertEquals(TelaDaCalibracao.NaoAbriu, fluxo.tela.value)
        fluxo.comecar()
        runCurrent()
        assertTrue(metronomo.sessoes.isEmpty())
    }

    /** Uma calibração guardada antes, pelo Bluetooth. */
    private fun calibracaoAnterior(atrasoNs: Long) = Calibracao(
        inicioEpochMs = 1_765_000_000_000,
        atrasoNs = atrasoNs,
        dispersaoNs = 4_000_000,
        cliquesCasados = 8,
        cliques = 8,
        saida = SaidaDeAudio.BLUETOOTH,
        versaoDoApp = "build-41",
        versaoDasRegras = 1,
        medicao = MedicaoDaCalibracao(
            bpm = 60,
            temposPorCompasso = 2,
            temposDeContagem = 2,
            cliquesNs = List(10) { it * 1_000_000_000L },
            toquesNs = List(8) { (it + 2) * 1_000_000_000L + atrasoNs },
        ),
    )
}
