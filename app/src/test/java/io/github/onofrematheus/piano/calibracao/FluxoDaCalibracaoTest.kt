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

    private val contagem = "Contagem: ainda sem tocar, conte “um e dois e”."
    private val cliquesParaTocar = "Depois da contagem, uma tecla a cada clique, até o último."
    private val pulso = "Toque no pulso, junto com o clique: não espere ouvi-lo para então tocar."
    private val volumeBaixo = "O volume de mídia do celular está baixo: aumente antes de calibrar, para ouvir os cliques."
    private val bluetoothForaDaFaixa = "Com fone ou caixa Bluetooth, o clique chega tarde demais para o app saber se você " +
        "tocou no tempo. Para as fases com metrônomo, use o alto-falante do celular ou um fone com fio e toque em Calibrar de novo."
    private val saidaMudou = "A saída do som mudou durante a calibração. Deixe o som saindo por onde você vai estudar " +
        "(alto-falante do celular, fone ou caixa) e toque em Calibrar de novo."

    private fun TestScope.pronta(fluxo: FluxoDaCalibracao): TelaDaCalibracao.Pronta {
        runCurrent()
        return fluxo.tela.value as TelaDaCalibracao.Pronta
    }

    @Test
    fun `abre nas instrucoes, sem a linha do atraso enquanto nao ha calibracao`() = runTest {
        val pronta = pronta(fluxo())
        // Sem calibração na saída de agora, a tela não repete o convite do Início.
        assertNull(pronta.atual)
        assertEquals(pulso, pronta.texto.pulso)
        assertEquals(
            "O som do celular sai com um pequeno atraso, o piano leva um instante para avisar o app, e cada pessoa toca " +
                "junto com o metrônomo de um jeito um pouco diferente. O app mede tudo isso de uma vez para saber, nas fases " +
                "com metrônomo (a partir da fase 4), se você tocou no tempo.",
            pronta.texto.paraQue,
        )
        assertEquals(
            "Ao tocar em Começar, vêm 4 cliques de contagem: ainda sem tocar, conte “um e dois e” baixinho junto com eles. " +
                "Depois vêm mais 12: siga contando e toque uma tecla do meio do teclado junto com cada um, como quem bate " +
                "palmas numa música, com a mão solta e toque leve. Leva cerca de 16 segundos.",
            pronta.texto.como,
        )
        assertEquals(
            "Antes de começar, ajuste o volume de mídia do celular para ouvir bem o clique mesmo com o piano soando.",
            pronta.texto.volume,
        )
        assertEquals(
            "Com fone ou caixa Bluetooth, o atraso é maior, pode mudar a cada conexão e às vezes nem dá para medir; para " +
                "estudar com metrônomo, prefira o alto-falante do celular ou um fone com fio. Se usar Bluetooth, calibre de " +
                "novo sempre que conectar.",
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
        assertEquals(TelaDaCalibracao.Ouvindo(contagem, pulso), fluxo.tela.value)
        val sessao = metronomo.ultima
        assertEquals(60, sessao.grade.bpm)
        assertEquals(4, sessao.grade.temposDeContagem)
        assertEquals(12, sessao.grade.temposAvaliados)

        sessao.avaliados()
        runCurrent()
        assertEquals(TelaDaCalibracao.Ouvindo(cliquesParaTocar, pulso), fluxo.tela.value)

        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        sessao.terminar(cliques, SaidaDeAudio.ALTO_FALANTE)
        runCurrent()

        val medida = fluxo.tela.value as TelaDaCalibracao.Medida
        assertEquals("Atraso calibrado: 42 ms depois do clique.", medida.texto.atraso)
        assertEquals("Saída do som: alto-falante do celular.", medida.texto.saida)
        assertEquals(
            "Em média, suas teclas chegaram ao app 42 milésimos de segundo depois de cada clique, somando o atraso do som, " +
                "o do piano e o seu jeito de tocar junto. Não é uma nota: qualquer valor aceito serve, e não precisa repetir " +
                "para mudar o número.",
            medida.texto.explicacao,
        )
        assertEquals(
            "Guardado. Nas fases com metrônomo, a partir da fase 4, esse instante vai valer como o seu “junto com o clique”. " +
                "O app guarda um atraso para cada saída do som e usa sozinho o da saída ligada, então não precisa calibrar a " +
                "cada dia. Calibre de novo se trocar de piano ou, com fone ou caixa Bluetooth, sempre que conectar.",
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
        assertEquals("Atraso calibrado: 42 ms depois do clique (alto-falante do celular).", pronta(fluxo).atual)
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
        assertEquals("Atraso calibrado: 12 ms antes do clique.", medida.texto.atraso)
        assertTrue(medida.texto.explicacao.startsWith("Em média, suas teclas chegaram ao app 12 milésimos de segundo antes de cada clique"))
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
            "Suas teclas chegaram, em média, 230 milésimos de segundo depois de cada clique: tarde demais para ser só o " +
                "atraso do som. Parece que você esperou ouvir o clique para então tocar. Desta vez, conte “um e dois e” " +
                "baixinho desde a contagem e toque no mesmo instante do clique, como quem bate palmas numa música. Se estiver " +
                "com fone ou caixa Bluetooth, tente com o alto-falante do celular.",
            (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo,
        )
        assertTrue(calibracoes.todas.isEmpty())
    }

    @Test
    fun `com Bluetooth, o atraso fora da faixa tem o texto do Bluetooth`() = runTest {
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 230)
        sessao.terminar(cliques, SaidaDeAudio.BLUETOOTH)
        runCurrent()
        assertEquals(bluetoothForaDaFaixa, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo)
    }

    @Test
    fun `com o texto do Bluetooth, o atraso de antes nao aparece como valendo`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 120_000_000, saida = SaidaDeAudio.BLUETOOTH))
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 40_000_000, saida = SaidaDeAudio.ALTO_FALANTE))
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 230)
        sessao.terminar(cliques, SaidaDeAudio.BLUETOOTH)
        runCurrent()
        assertEquals(
            TelaDaCalibracao.NaoMedida(
                titulo = "Não foi possível medir o atraso.",
                motivo = bluetoothForaDaFaixa,
                continuaValendo = null,
                volumeBaixo = null,
                mostraContinuaValendo = false,
            ),
            fluxo.tela.value,
        )
        // O texto já pede outra saída e outra calibração: nem conferindo o som de novo, nem com a saída
        // trocada para uma que tem calibração, o item aparece.
        fluxo.conferirOSom()
        runCurrent()
        assertNull((fluxo.tela.value as TelaDaCalibracao.NaoMedida).continuaValendo)
        som.trocarPara(SaidaDeAudio.ALTO_FALANTE)
        fluxo.conferirOSom()
        runCurrent()
        val depois = fluxo.tela.value as TelaDaCalibracao.NaoMedida
        assertEquals(bluetoothForaDaFaixa, depois.motivo)
        assertNull(depois.continuaValendo)
    }

    @Test
    fun `poucas teclas nao medem, e o atraso de antes da mesma saida continua valendo`() = runTest {
        calibracoes.salvar(calibracaoAnterior(atrasoNs = 37_000_000, saida = SaidaDeAudio.BLUETOOTH))
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        val fluxo = fluxo()
        assertEquals("Atraso calibrado: 37 ms depois do clique (fone ou caixa Bluetooth).", pronta(fluxo).atual)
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
                continuaValendo = "Continua valendo o último atraso calibrado para a saída do som de agora (fone ou caixa Bluetooth).",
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
        assertNull(pronta(fluxo).atual)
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
        assertEquals("Atraso calibrado: 40 ms depois do clique (alto-falante do celular).", pronta(fluxo).atual)
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        fluxo.conferirOSom()
        assertEquals("Atraso calibrado: 140 ms depois do clique (fone ou caixa Bluetooth).", pronta(fluxo).atual)
        som.trocarPara(SaidaDeAudio.FONE_COM_FIO)
        fluxo.conferirOSom()
        assertNull(pronta(fluxo).atual)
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
        assertEquals("Atraso calibrado: 30 ms depois do clique (alto-falante do celular).", pronta(fluxo).atual)
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        fluxo.conferirOSom()
        assertEquals("Atraso calibrado: 140 ms depois do clique (fone ou caixa Bluetooth).", pronta(fluxo).atual)
    }

    @Test
    fun `a saida do som mudou no meio pelo metronomo, nao mede e diz o que fazer`() = runTest {
        // A segunda proteção: o AudioTrack diz uma saída no primeiro clique e outra no fim.
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42)
        sessao.terminar(cliques, saida = SaidaDeAudio.BLUETOOTH, saidaNoInicio = SaidaDeAudio.ALTO_FALANTE)
        runCurrent()
        assertEquals(saidaMudou, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo)
        assertTrue(calibracoes.todas.isEmpty())
    }

    @Test
    fun `um fone conectado durante os cliques para o som na hora, sem medir`() = runTest {
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        val sessao = metronomo.ultima
        sessao.avaliados()
        val cliques = sessao.cliques(primeiroNs = System.nanoTime())
        tocarJunto(cliques, atrasoMs = 42, quais = 0 until 2)
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
        som.trocarPara(SaidaDeAudio.BLUETOOTH)
        runCurrent()
        assertTrue("o som para na hora", sessao.parada)
        assertEquals(
            TelaDaCalibracao.NaoMedida(
                titulo = "Não foi possível medir o atraso.",
                motivo = saidaMudou,
                continuaValendo = null,
            ),
            fluxo.tela.value,
        )
        // O que o metrônomo ainda dissesse depois não muda nada, e nada é guardado.
        sessao.terminar(cliques, SaidaDeAudio.BLUETOOTH)
        runCurrent()
        assertEquals(saidaMudou, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).motivo)
        assertTrue(calibracoes.todas.isEmpty())
        // Calibrar de novo, já no Bluetooth: a nova calibração toma o Bluetooth como a saída do começo.
        fluxo.comecar()
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
        assertFalse(metronomo.ultima.parada)
    }

    @Test
    fun `durante os cliques, conferir o som rele a saida`() = runTest {
        som.trocarPara(SaidaDeAudio.FONE_COM_FIO)
        val fluxo = fluxo()
        fluxo.comecar()
        runCurrent()
        // Conferir o som durante os cliques relê a saída (quem decide se ela mudou é a calibração em curso);
        // a mesma de antes não para nada.
        som.trocarPara(SaidaDeAudio.FONE_COM_FIO)
        val antes = som.atualizacoes
        fluxo.conferirOSom()
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
        assertFalse(metronomo.ultima.parada)
        assertEquals("durante os cliques, a saída continua sendo relida", antes + 1, som.atualizacoes)
    }

    @Test
    fun `com o volume de midia baixo, o aviso aparece antes do Comecar e some ao aumentar`() = runTest {
        som.volume = VolumeDeMidia(7, 15)
        val fluxo = fluxo()
        assertEquals(volumeBaixo, pronta(fluxo).volumeBaixo)
        // O aviso não impede de começar.
        fluxo.comecar()
        runCurrent()
        assertTrue(fluxo.tela.value is TelaDaCalibracao.Ouvindo)
        metronomo.ultima.falhar()
        runCurrent()
        assertEquals(volumeBaixo, (fluxo.tela.value as TelaDaCalibracao.NaoMedida).volumeBaixo)
        som.volume = VolumeDeMidia(8, 15)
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
            "A calibração foi interrompida (por uma ligação, outro app ou a tela apagada), e nada foi guardado. Quando " +
                "quiser, toque em Começar.",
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
                continuaValendo = "Continua valendo o último atraso calibrado para a saída do som de agora (alto-falante do celular).",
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
