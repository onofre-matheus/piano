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
        assertEquals(EstadoDaCalibracao.Ouvindo("Contagem: ouça e conte junto."), tentativa.estado)
        assertEquals(sintetica.grade.totalDeTempos, tentativa.grade.totalDeTempos)
        tentativa.metronomo(EstadoDoMetronomo.Contagem)
        tentativa.metronomo(EstadoDoMetronomo.Avaliados)
        assertEquals(EstadoDaCalibracao.Ouvindo("Agora toque junto com cada clique."), tentativa.estado)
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
                    atraso = "Atraso medido: 43 ms.",
                    saida = "Saída do som: alto-falante do celular.",
                    variacao = "Variação dos seus toques: 2 ms (o app aceita até 30 ms).",
                    guardado = "Guardado. O app vai descontar esse atraso nas fases com metrônomo. Se trocar de fone, caixa ou alto-falante, calibre de novo.",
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
        assertEquals("Atraso medido: 140 ms.", medida.texto.atraso)
        assertEquals("Saída do som: fone ou caixa Bluetooth.", medida.texto.saida)
    }

    @Test
    fun `250 ms nao e medido, e o texto nao culpa so o aluno`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(250.0).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(SaidaDeAudio.BLUETOOTH))
        val motivo = assertIs<EstadoDaCalibracao.NaoMedida>(tentativa.estado).motivo
        assertTrue(motivo.startsWith("O atraso medido, 250 ms, é grande demais para ser só do som"), motivo)
        assertTrue(motivo.endsWith("Se estiver com fone ou caixa Bluetooth, tente com o alto-falante do celular."), motivo)
        assertNull(tentativa.paraSalvar)
    }

    @Test
    fun `a saida do som mudou no meio`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(42.0).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(SaidaDeAudio.BLUETOOTH, saidaNoInicio = SaidaDeAudio.ALTO_FALANTE))
        assertEquals(EstadoDaCalibracao.NaoMedida("A saída do som mudou durante a calibração. Toque em Calibrar de novo."), tentativa.estado)
        assertNull(tentativa.paraSalvar)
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
