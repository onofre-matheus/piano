package io.github.onofrematheus.piano.core.sessao

import io.github.onofrematheus.piano.core.calibracao.VERSAO_DAS_REGRAS_DA_CALIBRACAO
import io.github.onofrematheus.piano.core.feedback.TextoDoAtrasoMedido
import io.github.onofrematheus.piano.core.metronomo.EstadoDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.midi.CONTROLE_PEDAL_DE_SUSTENTACAO
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica.Companion.RUIDO_DE_QUEM_TOCA_JUNTO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Uma calibração do Começar ao resultado, com o metrônomo e o piano sintéticos. */
class TentativaDeCalibracaoTest {

    private val mundo = Mundo.primeiro()
    private val sintetica = CalibracaoSintetica()

    private fun tecla(instanteNs: Long) = MidiEvent.NotaLigada(60, 80, 0, instanteNs)

    private fun soltou(instanteNs: Long) = MidiEvent.NotaDesligada(60, 0, 0, instanteNs)

    private fun pedal(instanteNs: Long) = MidiEvent.Controle(CONTROLE_PEDAL_DE_SUSTENTACAO, 127, 0, instanteNs)

    private fun terminou(saida: SaidaDeAudio = SaidaDeAudio.ALTO_FALANTE, saidaNoInicio: SaidaDeAudio? = saida, saltos: Int = 0) =
        EstadoDoMetronomo.Terminou(sintetica.cliques, saida, saltosDoRelogio = saltos, saidaNoInicio = saidaNoInicio)

    private val semHorario =
        "O celular não informou quando os cliques tocaram, então não dá para medir. Se estiver com fone ou caixa " +
            "Bluetooth, tente com o alto-falante do celular ou um fone com fio; se já estiver assim, toque em Calibrar de novo."

    @Test
    fun `da contagem ao atraso medido, pronto para salvar`() {
        val tentativa = mundo.novaCalibracao()
        assertEquals(EstadoDaCalibracao.Ouvindo("Contagem: ainda sem tocar, conte “um e dois e”."), tentativa.estado)
        assertEquals(sintetica.grade.totalDeTempos, tentativa.grade.totalDeTempos)
        tentativa.metronomo(EstadoDoMetronomo.Contagem)
        tentativa.metronomo(EstadoDoMetronomo.Avaliados)
        assertEquals(EstadoDaCalibracao.Ouvindo("Depois da contagem, uma tecla a cada clique, até o último."), tentativa.estado)
        for (instante in sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO)) {
            // Soltar a tecla e o pedal não contam como toque.
            tentativa.receber(tecla(instante))
            tentativa.receber(soltou(instante + 200_000_000))
            tentativa.receber(pedal(instante + 300_000_000))
        }
        assertNull(tentativa.paraSalvar)
        tentativa.metronomo(terminou(saltos = 1))
        assertEquals(
            EstadoDaCalibracao.Medida(
                TextoDoAtrasoMedido(
                    atraso = "Atraso calibrado: 43 ms depois do clique.",
                    saida = "Saída do som: alto-falante do celular.",
                    explicacao = "Em média, suas teclas chegaram ao app 43 milésimos de segundo depois de cada clique, somando o " +
                        "atraso do som, o do piano e o seu jeito de tocar junto. Não é uma nota: qualquer valor aceito serve, e não " +
                        "precisa repetir para mudar o número.",
                    guardado = "Guardado. Nas fases com metrônomo, a partir da fase 4, esse instante vai valer como o seu “junto com " +
                        "o clique”. O app guarda um atraso para cada saída do som e usa sozinho o da saída ligada, então não precisa " +
                        "calibrar a cada dia. Calibre de novo se trocar de piano ou, com fone ou caixa Bluetooth, sempre que conectar.",
                ),
            ),
            tentativa.estado,
        )
        val calibracao = assertNotNull(tentativa.paraSalvar).calibracao(inicioEpochMs = 1_766_000_000_000, versaoDoApp = "build-70")
        assertEquals(42_500_000, calibracao.atrasoNs)
        assertEquals(1_500_000, calibracao.dispersaoNs)
        assertEquals(12, calibracao.cliquesCasados)
        assertEquals(12, calibracao.cliques)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, calibracao.saida)
        assertEquals("build-70", calibracao.versaoDoApp)
        assertEquals(VERSAO_DAS_REGRAS_DA_CALIBRACAO, calibracao.versaoDasRegras)
        assertEquals(1_766_000_000_000, calibracao.inicioEpochMs)
        // A medição guardada é relativa ao primeiro clique, com as 12 teclas e o diagnóstico do som.
        assertEquals(0L, calibracao.medicao.cliquesNs.first())
        assertEquals(12, calibracao.medicao.toquesNs.size)
        assertEquals(1, calibracao.medicao.saltosDoRelogio)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, calibracao.medicao.saidaNoInicio)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, calibracao.medicao.saidaNoFim)
        assertEquals(16, calibracao.medicao.cliquesComInstante)
        assertEquals(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO).map { it - sintetica.cliques[0] }, calibracao.medicao.toquesNs)

        // Depois de medida, nada mais muda.
        tentativa.pianoDesconectou()
        tentativa.metronomo(EstadoDoMetronomo.Falhou)
        assertIs<EstadoDaCalibracao.Medida>(tentativa.estado)
    }

    @Test
    fun `poucas teclas nao mede, e nao ha o que salvar`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(42.0, faltando = setOf(0, 1, 2, 3)).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou())
        assertEquals(
            EstadoDaCalibracao.NaoMedida(
                "Só 8 dos 12 cliques tiveram uma tecla junto, e o app precisa de pelo menos 9. Toque uma tecla a cada clique, " +
                    "do primeiro depois da contagem até o último. Se o clique estiver baixo, aumente o volume de mídia do celular.",
            ),
            tentativa.estado,
        )
        assertNull(tentativa.paraSalvar)
    }

    @Test
    fun `o piano desconectou no meio`() {
        val tentativa = mundo.novaCalibracao()
        tentativa.metronomo(EstadoDoMetronomo.Avaliados)
        tentativa.receber(tecla(sintetica.cliqueAvaliado(0) + 42_000_000))
        tentativa.pianoDesconectou()
        assertEquals(
            EstadoDaCalibracao.NaoMedida("O piano desconectou durante a calibração. Quando ele voltar, toque em Calibrar de novo."),
            tentativa.estado,
        )
        // O fim do metrônomo, depois, não muda nada.
        tentativa.metronomo(terminou())
        assertIs<EstadoDaCalibracao.NaoMedida>(tentativa.estado)
        assertNull(tentativa.paraSalvar)
    }

    @Test
    fun `o som falhou`() {
        val tentativa = mundo.novaCalibracao()
        tentativa.metronomo(EstadoDoMetronomo.Falhou)
        assertEquals(
            EstadoDaCalibracao.NaoMedida(
                "Não foi possível tocar o som do metrônomo. Feche os apps que estejam usando o som e toque em Calibrar de novo.",
            ),
            tentativa.estado,
        )
    }

    @Test
    fun `com Bluetooth, 140 ms ainda e medido`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(140.0).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(SaidaDeAudio.BLUETOOTH))
        val medida = assertIs<EstadoDaCalibracao.Medida>(tentativa.estado)
        assertEquals("Atraso calibrado: 140 ms depois do clique.", medida.texto.atraso)
        assertEquals("Saída do som: fone ou caixa Bluetooth.", medida.texto.saida)
    }

    private val bluetoothForaDaFaixa = "Com fone ou caixa Bluetooth, o clique chega tarde demais para o app saber se você " +
        "tocou no tempo. Para as fases com metrônomo, use o alto-falante do celular ou um fone com fio e toque em Calibrar de novo."

    private val saidaMudou = "A saída do som mudou durante a calibração. Deixe o som saindo por onde você vai estudar " +
        "(alto-falante do celular, fone ou caixa) e toque em Calibrar de novo."

    private fun naoMedidaCom(
        atrasoMs: Double,
        saida: SaidaDeAudio,
        faltando: Set<Int> = emptySet(),
    ): EstadoDaCalibracao.NaoMedida {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(atrasoMs, faltando = faltando).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(saida))
        assertNull(tentativa.paraSalvar)
        return assertIs<EstadoDaCalibracao.NaoMedida>(tentativa.estado)
    }

    private fun motivoCom(atrasoMs: Double, saida: SaidaDeAudio): String = naoMedidaCom(atrasoMs, saida).motivo

    @Test
    fun `com Bluetooth, 230 ms tem o texto do Bluetooth, que nao diz que o aluno esperou o clique`() {
        assertEquals(bluetoothForaDaFaixa, motivoCom(230.0, SaidaDeAudio.BLUETOOTH))
    }

    @Test
    fun `com o alto-falante, 230 ms e quem esperou ouvir o clique`() {
        val motivo = motivoCom(230.0, SaidaDeAudio.ALTO_FALANTE)
        assertTrue(motivo.startsWith("Suas teclas chegaram, em média, 230 milésimos de segundo depois de cada clique"), motivo)
        assertTrue("Parece que você esperou ouvir o clique para então tocar." in motivo, motivo)
    }

    @Test
    fun `com Bluetooth, adiantado demais tambem tem o texto do Bluetooth`() {
        assertEquals(bluetoothForaDaFaixa, motivoCom(-400.0, SaidaDeAudio.BLUETOOTH))
        assertTrue(motivoCom(-400.0, SaidaDeAudio.ALTO_FALANTE).startsWith("Suas teclas chegaram, em média, 400 milésimos de segundo antes"))
        // Sem saber a saída, o texto de sempre.
        assertTrue(motivoCom(230.0, SaidaDeAudio.DESCONHECIDA).startsWith("Suas teclas chegaram, em média, 230 milésimos"))
    }

    @Test
    fun `com o texto do Bluetooth, a tela nao mostra o atraso que continua valendo`() {
        // O texto já pede o alto-falante ou um fone com fio e outra calibração.
        assertFalse(naoMedidaCom(230.0, SaidaDeAudio.BLUETOOTH).mostraContinuaValendo)
        assertFalse(naoMedidaCom(-400.0, SaidaDeAudio.BLUETOOTH).mostraContinuaValendo)
        // Os textos de sempre mostram, também os outros motivos com Bluetooth.
        assertTrue(naoMedidaCom(230.0, SaidaDeAudio.ALTO_FALANTE).mostraContinuaValendo)
        assertTrue(naoMedidaCom(-400.0, SaidaDeAudio.DESCONHECIDA).mostraContinuaValendo)
        assertTrue(naoMedidaCom(42.0, SaidaDeAudio.BLUETOOTH, faltando = setOf(0, 1, 2, 3)).mostraContinuaValendo)
        val mudou = mundo.novaCalibracao()
        mudou.saidaDoSom(SaidaDeAudio.ALTO_FALANTE)
        mudou.saidaDoSom(SaidaDeAudio.BLUETOOTH)
        assertTrue(assertIs<EstadoDaCalibracao.NaoMedida>(mudou.estado).mostraContinuaValendo)
    }

    @Test
    fun `a saida do som mudou no meio`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(42.0).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(SaidaDeAudio.BLUETOOTH, saidaNoInicio = SaidaDeAudio.ALTO_FALANTE))
        assertEquals(EstadoDaCalibracao.NaoMedida(saidaMudou), tentativa.estado)
        assertNull(tentativa.paraSalvar)
    }

    @Test
    fun `a saida que mudou vem antes dos instantes impossiveis, como no calibrar`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(42.0).forEach { tentativa.receber(tecla(it)) }
        val voltando = sintetica.cliques.mapIndexed { k, instante -> if (k == 0) instante + 1_500_000_000 else instante }
        tentativa.metronomo(EstadoDoMetronomo.Terminou(voltando, SaidaDeAudio.BLUETOOTH, 1, saidaNoInicio = SaidaDeAudio.ALTO_FALANTE))
        assertEquals(EstadoDaCalibracao.NaoMedida(saidaMudou), tentativa.estado)
    }

    @Test
    fun `a saida do som de agora muda durante os cliques, e a calibracao para na hora`() {
        val tentativa = mundo.novaCalibracao()
        tentativa.saidaDoSom(SaidaDeAudio.ALTO_FALANTE)
        tentativa.metronomo(EstadoDoMetronomo.Avaliados)
        sintetica.toques(42.0).take(3).forEach { tentativa.receber(tecla(it)) }
        // A mesma saída de novo: nada muda.
        tentativa.saidaDoSom(SaidaDeAudio.ALTO_FALANTE)
        assertIs<EstadoDaCalibracao.Ouvindo>(tentativa.estado)
        tentativa.saidaDoSom(SaidaDeAudio.BLUETOOTH)
        assertEquals(EstadoDaCalibracao.NaoMedida(saidaMudou), tentativa.estado)
        // Depois disso, nada mais muda: nem o fim do metrônomo, nem outra troca.
        tentativa.metronomo(terminou())
        tentativa.saidaDoSom(SaidaDeAudio.ALTO_FALANTE)
        assertEquals(EstadoDaCalibracao.NaoMedida(saidaMudou), tentativa.estado)
        assertNull(tentativa.paraSalvar)
    }

    @Test
    fun `uma leitura desconhecida da saida nao e troca`() {
        val tentativa = mundo.novaCalibracao()
        // A primeira leitura falhou: a primeira conhecida fica como a do começo.
        tentativa.saidaDoSom(SaidaDeAudio.DESCONHECIDA)
        tentativa.saidaDoSom(SaidaDeAudio.FONE_COM_FIO)
        tentativa.saidaDoSom(SaidaDeAudio.DESCONHECIDA)
        tentativa.saidaDoSom(SaidaDeAudio.FONE_COM_FIO)
        assertIs<EstadoDaCalibracao.Ouvindo>(tentativa.estado)
        sintetica.toques(42.0).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(SaidaDeAudio.FONE_COM_FIO))
        assertIs<EstadoDaCalibracao.Medida>(tentativa.estado)
        // Mas uma troca conhecida depois da desconhecida, sim.
        val outra = mundo.novaCalibracao()
        outra.saidaDoSom(SaidaDeAudio.DESCONHECIDA)
        outra.saidaDoSom(SaidaDeAudio.FONE_COM_FIO)
        outra.saidaDoSom(SaidaDeAudio.ALTO_FALANTE)
        assertEquals(EstadoDaCalibracao.NaoMedida(saidaMudou), outra.estado)
    }

    @Test
    fun `instantes impossiveis do metronomo nao fecham o app, viram sem horario do som`() {
        // Os cliques não avançam (o relógio do áudio errou): sem horário do som, sem exceção.
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(42.0).forEach { tentativa.receber(tecla(it)) }
        val voltando = sintetica.cliques.mapIndexed { k, instante -> if (k == 0) instante + 1_500_000_000 else instante }
        tentativa.metronomo(EstadoDoMetronomo.Terminou(voltando, SaidaDeAudio.ALTO_FALANTE, saltosDoRelogio = 1))
        assertEquals(EstadoDaCalibracao.NaoMedida(semHorario), tentativa.estado)
        assertNull(tentativa.paraSalvar)
        // Uma lista do tamanho errado também.
        val outra = mundo.novaCalibracao()
        outra.metronomo(EstadoDoMetronomo.Terminou(sintetica.cliques.take(3), SaidaDeAudio.ALTO_FALANTE, saltosDoRelogio = 0))
        assertEquals(EstadoDaCalibracao.NaoMedida(semHorario), outra.estado)
    }
}
