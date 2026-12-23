package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.sessao.Mundo
import io.github.onofrematheus.piano.fases.PianoDeTeste
import io.github.onofrematheus.piano.fases.Relogio
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
 * `FakeNoteSource`, o som do celular é o [SomDeTeste] e as calibrações ficam em memória. Os textos
 * conferidos são os do `ux/telas.md`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FluxoDaCalibracaoTest {

    private val mundo = Mundo.primeiro()
    private val piano = PianoDeTeste()
    private val metronomo = MetronomoDeTeste()
    private val calibracoes = CalibracoesDeTeste()
    private val som = SomDeTeste()

    private val relogio = object : Relogio {
        override fun agoraNs(): Long = System.nanoTime()
        override fun agoraEpochMs(): Long = 1_766_000_000_000
    }

    private fun TestScope.fluxo(carregarMundo: suspend () -> Mundo = { mundo }): FluxoDaCalibracao = FluxoDaCalibracao(
        escopo = backgroundScope,
        piano = piano,
        metronomo = metronomo,
        calibracoes = calibracoes,
        som = som,
        carregarMundo = carregarMundo,
        versaoDoApp = "build-42",
        relogio = relogio,
        io = StandardTestDispatcher(testScheduler),
    ).also {
        it.abrir()
        runCurrent()
    }

    /** Toca uma tecla [atrasoMs] depois de cada clique para tocar junto (os de índice [quais] entre os avaliados). */
    private fun TestScope.tocarJunto(cliques: List<Long>, atrasoMs: Long, quais: Iterable<Int> = 0 until 12) {
        for (i in quais) {
            val instante = cliques[4 + i] + atrasoMs * 1_000_000
            piano.teclado.abaixar(60, instante)
            runCurrent()
            piano.teclado.soltar(60, instante + 100_000_000)
            runCurrent()
        }
    }

    private val naoCalibrado = "Antes das fases com metrônomo, calibre o atraso do som. Leva cerca de 16 segundos."
    private val contagem = "Contagem: ouça e conte junto."
    private val durante = "Uma tecla a cada clique, no mesmo instante dele, até o último."
    private val volumeBaixo = "O volume de mídia do celular está baixo: aumente antes de começar, para ouvir os cliques."

    private fun TestScope.pronta(fluxo: FluxoDaCalibracao): TelaDaCalibracao.Pronta {
        runCurrent()
        return fluxo.tela.value as TelaDaCalibracao.Pronta
    }

    @Test
    fun `abre nas instrucoes, com o atraso ainda nao calibrado`() = runTest {
        val pronta = pronta(fluxo())
        assertEquals(naoCalibrado, pronta.atual)
        assertEquals(
            "O som do celular sai com um pequeno atraso, o piano leva um instante para avisar o app, e cada pessoa toca " +
                "junto com o metrônomo de um jeito um pouco diferente. O app mede tudo isso de uma vez para saber, nas fases " +
                "com metrônomo, se você tocou no tempo.",
            pronta.texto.paraQue,
        )
        assertEquals(
            "Ao tocar em Começar, o metrônomo dá 4 cliques de contagem: só ouça e conte junto, em silêncio. Depois vêm " +
                "mais 12: toque uma tecla do meio do teclado junto com cada um, no mesmo instante do clique. Não espere ouvir " +
                "o clique para então tocar: acompanhe o pulso, como quem bate palmas no tempo de uma música. Mão solta e " +
                "toque leve. Leva cerca de 16 segundos.",
            pronta.texto.como,
        )
        assertEquals(
            "Antes de começar, ajuste o volume de mídia do celular para ouvir bem o clique mesmo com o piano soando.",
            pronta.texto.volume,
        )
        assertEquals(
            "Com fone ou caixa Bluetooth, o atraso é maior, pode mudar a cada conexão e às vezes nem dá para medir; para " +
                "estudar com metrônomo, prefira o alto-falante do celular ou um fone com fio. Calibre de novo sempre que " +
                "trocar de fone, caixa ou alto-falante.",
            pronta.texto.bluetooth,
        )
        assertNull(pronta.aviso)
        assertNull(pronta.volumeBaixo)
        assertTrue(metronomo.sessoes.isEmpty())
        assertTrue("relê a saída ao abrir", som.atualizacoes > 0)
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
        assertEquals(TelaDaCalibracao.Ouvindo(contagem, durante), fluxo.tela.value)
        val sessao = metronomo.ultima
        assertEquals(60, sessao.grade.bpm)
        assertEquals(4, sessao.grade.temposDeContagem)
        assertEquals(12, sessao.grade.temposAvaliados)

        sessao.avaliados()
        runCurrent()
        assertEquals(TelaDaCalibracao.Ouvindo("Agora toque junto com cada clique.", durante), fluxo.tela.value)

        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        sessao.terminar(cliques, SaidaDeAudio.ALTO_FALANTE)
        runCurrent()

        val medida = fluxo.tela.value as TelaDaCalibracao.Medida
        assertEquals("Atraso medido: 42 ms.", medida.texto.atraso)
        assertEquals("Saída do som: alto-falante do celular.", medida.texto.saida)
        assertEquals("Variação dos seus toques: 0 ms (o app aceita até 30 ms).", medida.texto.variacao)
        assertEquals(
            "Guardado. O app vai descontar esse atraso nas fases com metrônomo. Se trocar de fone, caixa ou alto-falante, calibre de novo.",
            medida.texto.guardado,
        )

        val salva = calibracoes.todas.single().calibracao
        assertEquals(42_000_000L, salva.atrasoNs)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, salva.saida)
        assertEquals(12, salva.cliquesCasados)
        assertEquals("build-42", salva.versaoDoApp)
        assertEquals(1_766_000_000_000, salva.inicioEpochMs)
        // A medição bruta fica, relativa ao primeiro clique: os 16 cliques, as 12 teclas e a saída do som.
        assertEquals(16, salva.medicao.cliquesNs.size)
        assertEquals(0L, salva.medicao.cliquesNs.first())
        assertEquals(12, salva.medicao.toquesNs.size)
        assertEquals(4_042_000_000L, salva.medicao.toquesNs.first())
        assertEquals(SaidaDeAudio.ALTO_FALANTE, salva.medicao.saidaNoInicio)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, salva.medicao.saidaNoFim)

        // A próxima visita mostra o atraso que vale agora.
        fluxo.sair()
        assertTrue(sessao.parada)
        fluxo.abrir()
        assertEquals("Atraso calibrado: 42 ms (alto-falante do celular).", pronta(fluxo).atual)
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
            "Atraso medido: −12 ms. Você tocou, em média, 12 ms antes dos cliques, o que é comum ao tocar com metrônomo; " +
                "o app vai tratar esse ponto como o seu “junto com o clique”.",
            medida.texto.atraso,
        )
        assertNull(medida.texto.saida)
        assertEquals(-12_000_000L, calibracoes.todas.single().calibracao.atrasoNs)
    }

    @Test
    fun `quem espera ouvir o clique para tocar nao e medido`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 230)
        sessao.terminar(cliques, SaidaDeAudio.ALTO_FALANTE)
        runCurrent()
        assertEquals(
            "O atraso medido, 230 ms, é grande demais para ser só do som: parece que você esperou ouvir cada clique para " +
                "então tocar. Desta vez, conte junto com a contagem e toque no mesmo instante do clique, como quem bate palmas " +
                "no tempo de uma música. Se estiver com fone ou caixa Bluetooth, tente com o alto-falante do celular.",
            (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo,
        )
        assertTrue(calibracoes.todas.isEmpty())
    }

    @Test
    fun `poucas teclas nao medem, e o atraso de antes da mesma saida continua valendo`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 37_000_000, saida = SaidaDeAudio.BLUETOOTH))
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        val fluxo = fluxo()
        assertEquals("Atraso calibrado: 37 ms (fone ou caixa Bluetooth).", pronta(fluxo).atual)
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 40, quais = 0 until 3)
        sessao.terminar(cliques, SaidaDeAudio.BLUETOOTH)
        runCurrent()
        assertEquals(
            TelaDaCalibracao.NaoMedida(
                titulo = "Não foi possível medir o atraso.",
                motivo = "Só 3 dos 12 cliques tiveram uma tecla junto, e o app precisa de pelo menos 9. Toque uma tecla a cada " +
                    "clique, do primeiro depois da contagem até o último. Se o clique estiver baixo, aumente o volume de mídia do celular.",
                continuaValendo = "Continua valendo o atraso calibrado antes: 37 ms (fone ou caixa Bluetooth).",
                volumeBaixo = null,
            ),
            fluxo.tela.value,
        )
        // A recusada não é guardada.
        assertEquals(1, calibracoes.todas.size)
    }

    @Test
    fun `a calibracao de outra saida nao vale para a de agora`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 140_000_000, saida = SaidaDeAudio.BLUETOOTH))
        val fluxo = fluxo()
        assertEquals(
            "Atraso ainda não calibrado com alto-falante do celular. Calibre antes das fases com metrônomo.",
            pronta(fluxo).atual,
        )
        fluxo.comecar()
        runCurrent()
        metronomo.ultima.falhar()
        runCurrent()
        assertNull((fluxo.tela.value as TelaDaCalibracao.NaoMedida).continuaValendo)
    }

    @Test
    fun `trocar a saida do som com a tela aberta troca a linha do atraso`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 40_000_000, saida = SaidaDeAudio.ALTO_FALANTE))
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 140_000_000, saida = SaidaDeAudio.BLUETOOTH))
        val fluxo = fluxo()
        assertEquals("Atraso calibrado: 40 ms (alto-falante do celular).", pronta(fluxo).atual)
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        fluxo.conferirOSom()
        assertEquals("Atraso calibrado: 140 ms (fone ou caixa Bluetooth).", pronta(fluxo).atual)
        som.trocarPara(SaidaDeAudio.FONE_COM_FIO)
        fluxo.conferirOSom()
        assertEquals(
            "Atraso ainda não calibrado com fone ou caixa com fio. Calibre antes das fases com metrônomo.",
            pronta(fluxo).atual,
        )
    }

    @Test
    fun `guardar uma calibracao nova troca so a da saida dela`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 140_000_000, saida = SaidaDeAudio.BLUETOOTH))
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val primeira = metronomo.ultima
        val cliques = primeira.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 30)
        primeira.terminar(cliques, SaidaDeAudio.ALTO_FALANTE)
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Medida)
        // Calibrar de novo e Parar: as instruções já mostram a guardada agora.
        fluxo.comecar()
        runCurrent()
        fluxo.parar()
        assertEquals("Atraso calibrado: 30 ms (alto-falante do celular).", pronta(fluxo).atual)
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        fluxo.conferirOSom()
        assertEquals("Atraso calibrado: 140 ms (fone ou caixa Bluetooth).", pronta(fluxo).atual)
    }

    @Test
    fun `a saida do som mudou no meio, nao mede e diz o que fazer`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        sessao.terminar(cliques, saida = SaidaDeAudio.BLUETOOTH, saidaNoInicio = SaidaDeAudio.ALTO_FALANTE)
        runCurrent()
        assertEquals(
            "A saída do som mudou durante a calibração. Toque em Calibrar de novo.",
            (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo,
        )
        assertTrue(calibracoes.todas.isEmpty())
    }

    @Test
    fun `com o volume de midia baixo, o aviso aparece antes do Comecar e some ao aumentar`() = runTest {
        som.volume = VolumeDeMidia(4, 15)
        val fluxo = fluxo()
        assertEquals(volumeBaixo, pronta(fluxo).volumeBaixo)
        // O aviso não impede de começar.
        fluxo.comecar()
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
        metronomo.ultima.falhar()
        runCurrent()
        assertEquals(volumeBaixo, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).volumeBaixo)
        som.volume = VolumeDeMidia(10, 15)
        fluxo.conferirOSom()
        assertNull((fluxo.tela.value as TelaDaCalibracao.NaoMedida).volumeBaixo)
        // Sem o volume do Android, nenhum aviso.
        som.volume = null
        fluxo.parar()
        fluxo.abrir()
        assertNull(pronta(fluxo).volumeBaixo)
    }

    @Test
    fun `com a tela a vista, o volume e conferido a cada meio segundo`() = runTest {
        val fluxo = fluxo()
        fluxo.vigiarOSom()
        runCurrent()
        assertNull(pronta(fluxo).volumeBaixo)
        som.volume = VolumeDeMidia(2, 15)
        advanceTimeBy(501)
        assertEquals(volumeBaixo, pronta(fluxo).volumeBaixo)
        som.volume = VolumeDeMidia(12, 15)
        advanceTimeBy(501)
        assertNull(pronta(fluxo).volumeBaixo)
        // Fora da tela (ou com o app atrás), para de conferir.
        fluxo.pararDeVigiarOSom()
        som.volume = VolumeDeMidia(2, 15)
        advanceTimeBy(2_000)
        assertNull(pronta(fluxo).volumeBaixo)
        // Durante a calibração, não muda nada.
        fluxo.vigiarOSom()
        fluxo.comecar()
        runCurrent()
        advanceTimeBy(1_000)
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
        fluxo.sair()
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
            "O celular não informou quando os cliques tocaram, então não dá para medir. Se estiver com fone ou caixa " +
                "Bluetooth, tente com o alto-falante do celular ou um fone com fio; se já estiver assim, toque em Calibrar de novo.",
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
            "A calibração parou porque você saiu do app. Quando quiser, toque em Começar.",
            (fluxo.tela.value as TelaDaCalibracao.Pronta).aviso,
        )
        assertTrue(sessao.parada)
    }

    @Test
    fun `se nao der para guardar, diz que mediu mas nao guardou`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 37_000_000, saida = SaidaDeAudio.ALTO_FALANTE))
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
                continuaValendo = "Continua valendo o atraso calibrado antes: 37 ms (alto-falante do celular).",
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
        assertEquals(contagem, (fluxo.tela.value as TelaDaCalibracao.Ouvindo).fase)
    }

    @Test
    fun `sem conseguir ler as calibracoes, a tela abre sem a linha do atraso, e calibra`() = runTest {
        calibracoes.falharAoLer = true
        val fluxo = fluxo()
        val pronta = pronta(fluxo)
        assertNull(pronta.atual)
        fluxo.comecar()
        runCurrent()
        assertEquals(1, metronomo.sessoes.size)
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
    }

    @Test
    fun `sem conseguir ler os textos do app, a tela diz que nao abriu`() = runTest {
        val fluxo = fluxo(carregarMundo = { error("falha simulada ao ler") })
        assertEquals(TelaDaCalibracao.NaoAbriu, fluxo.tela.value)
        fluxo.comecar()
        runCurrent()
        assertTrue(metronomo.sessoes.isEmpty())
    }

    /** Uma calibração guardada antes, pela [saida]. */
    private fun calibracaoAnterior(atrasoNs: Long, saida: SaidaDeAudio) = Calibracao(
        inicioEpochMs = 1_765_000_000_000,
        atrasoNs = atrasoNs,
        dispersaoNs = 4_000_000,
        cliquesCasados = 12,
        cliques = 12,
        saida = saida,
        versaoDoApp = "build-41",
        versaoDasRegras = 2,
        medicao = MedicaoDaCalibracao(
            bpm = 60,
            temposPorCompasso = 2,
            temposDeContagem = 4,
            cliquesNs = List(16) { it * 1_000_000_000L },
            toquesNs = List(12) { (it + 4) * 1_000_000_000L + atrasoNs },
            saidaNoInicio = saida,
            saidaNoFim = saida,
        ),
    )
}
