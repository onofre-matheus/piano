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

/** Uma calibração do Começar ao resultado, com o metrônomo e o piano sintéticos. */
class TentativaDeCalibracaoTest {

    private val mundo = Mundo.primeiro()
    private val sintetica = CalibracaoSintetica()

    private fun tecla(instanteNs: Long) = MidiEvent.NotaLigada(60, 80, 0, instanteNs)

    private fun soltou(instanteNs: Long) = MidiEvent.NotaDesligada(60, 0, 0, instanteNs)

    private fun pedal(instanteNs: Long) = MidiEvent.Controle(CONTROLE_PEDAL_DE_SUSTENTACAO, 127, 0, instanteNs)

    private fun terminou(saida: SaidaDeAudio = SaidaDeAudio.ALTO_FALANTE) =
        EstadoDoMetronomo.Terminou(sintetica.cliques, saida, saltosDoRelogio = 0)

    @Test
    fun `da contagem ao atraso medido, pronto para salvar`() {
        val tentativa = mundo.novaCalibracao()
        assertEquals(EstadoDaCalibracao.Ouvindo("Contagem: só ouça."), tentativa.estado)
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
        tentativa.metronomo(terminou())
        assertEquals(
            EstadoDaCalibracao.Medida(
                TextoDoAtrasoMedido(
                    atraso = "Atraso do seu celular: 43 ms.",
                    saida = "Saída do som: alto-falante do celular.",
                    variacao = "Variação dos seus toques: 2 ms (o app aceita até 30 ms).",
                    guardado = "Guardado. O app vai descontar esse atraso nas fases com metrônomo.",
                ),
            ),
            tentativa.estado,
        )
        val calibracao = assertNotNull(tentativa.paraSalvar).calibracao(inicioEpochMs = 1_766_000_000_000, versaoDoApp = "build-70")
        assertEquals(42_500_000, calibracao.atrasoNs)
        assertEquals(2_000_000, calibracao.dispersaoNs)
        assertEquals(8, calibracao.cliquesCasados)
        assertEquals(8, calibracao.cliques)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, calibracao.saida)
        assertEquals("build-70", calibracao.versaoDoApp)
        assertEquals(VERSAO_DAS_REGRAS_DA_CALIBRACAO, calibracao.versaoDasRegras)
        assertEquals(1_766_000_000_000, calibracao.inicioEpochMs)
        // A medição guardada é relativa ao primeiro clique, com as 8 teclas.
        assertEquals(0L, calibracao.medicao.cliquesNs.first())
        assertEquals(8, calibracao.medicao.toquesNs.size)
        assertEquals(sintetica.toques(42.0, RUIDO_DE_QUEM_TOCA_JUNTO).map { it - sintetica.cliques[0] }, calibracao.medicao.toquesNs)

        // Depois de medida, nada mais muda.
        tentativa.pianoDesconectou()
        tentativa.metronomo(EstadoDoMetronomo.Falhou)
        assertIs<EstadoDaCalibracao.Medida>(tentativa.estado)
    }

    @Test
    fun `poucas teclas nao mede, e nao ha o que salvar`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(42.0, faltando = setOf(0, 1, 2)).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou())
        assertEquals(
            EstadoDaCalibracao.NaoMedida(
                "Só 5 dos 8 cliques tiveram uma tecla junto, e o app precisa de pelo menos 6. Toque uma tecla a cada clique, do primeiro ao último.",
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
    fun `com Bluetooth, 250 ms`() {
        val tentativa = mundo.novaCalibracao()
        sintetica.toques(250.0).forEach { tentativa.receber(tecla(it)) }
        tentativa.metronomo(terminou(SaidaDeAudio.BLUETOOTH))
        val medida = assertIs<EstadoDaCalibracao.Medida>(tentativa.estado)
        assertEquals("Atraso do seu celular: 250 ms.", medida.texto.atraso)
        assertEquals("Saída do som: fone ou caixa Bluetooth.", medida.texto.saida)
    }
}
