package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica
import io.github.onofrematheus.piano.core.teste.REGRA_DA_CALIBRACAO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Os textos da tela Calibrar o atraso e a linha do atraso no Início. */
class TextosDaCalibracaoTest {

    private val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))
    private val regra = REGRA_DA_CALIBRACAO

    private fun salva(atrasoNs: Long, saida: SaidaDeAudio): CalibracaoSalva {
        val sintetica = CalibracaoSintetica()
        return Calibracao(
            inicioEpochMs = 1_766_000_000_000,
            atrasoNs = atrasoNs,
            dispersaoNs = 2_000_000,
            cliquesCasados = 8,
            cliques = 8,
            saida = saida,
            versaoDoApp = "build-70",
            versaoDasRegras = 1,
            medicao = sintetica.medicao(sintetica.toques(42.0)).relativa(),
        ).salva(1)
    }

    @Test
    fun `milissegundos arredondados, com o sinal de menos tipografico`() {
        assertEquals("42", milissegundos(42_499_999))
        assertEquals("43", milissegundos(42_500_000))
        assertEquals("0", milissegundos(0))
        assertEquals("0", milissegundos(-400_000))
        assertEquals("−12", milissegundos(-12_400_000))
        assertEquals("−13", milissegundos(-12_500_000))
        assertEquals("250", milissegundos(250_000_000))
    }

    @Test
    fun `a linha do atraso no Inicio`() {
        assertEquals("Atraso ainda não calibrado.", textos.linhaDoAtraso(null))
        assertEquals("Atraso calibrado: 42 ms (alto-falante do celular).", textos.linhaDoAtraso(salva(42_000_000, SaidaDeAudio.ALTO_FALANTE)))
        assertEquals("Atraso calibrado: 250 ms (fone ou caixa Bluetooth).", textos.linhaDoAtraso(salva(250_000_000, SaidaDeAudio.BLUETOOTH)))
        assertEquals("Atraso calibrado: 18 ms (fone ou caixa com fio).", textos.linhaDoAtraso(salva(18_000_000, SaidaDeAudio.FONE_COM_FIO)))
        assertEquals(
            "Atraso calibrado: 31 ms (som pelo cabo USB, talvez o próprio piano).",
            textos.linhaDoAtraso(salva(31_000_000, SaidaDeAudio.USB)),
        )
        assertEquals("Atraso calibrado: 60 ms (outra saída de som).", textos.linhaDoAtraso(salva(60_000_000, SaidaDeAudio.OUTRA)))
        assertEquals("Atraso calibrado: 42 ms.", textos.linhaDoAtraso(salva(42_000_000, SaidaDeAudio.DESCONHECIDA)))
        assertEquals("Atraso calibrado: −12 ms (alto-falante do celular).", textos.linhaDoAtraso(salva(-12_000_000, SaidaDeAudio.ALTO_FALANTE)))
    }

    @Test
    fun `os textos fixos da tela, com a contagem, os cliques e a duracao da regra`() {
        assertEquals(
            TextoDaCalibracao(
                paraQue = "O som do celular sai com um pequeno atraso, e o piano leva um instante para avisar o app. " +
                    "Medindo esse atraso, o app sabe se você tocou no tempo do metrônomo.",
                como = "Ao tocar em Começar, o metrônomo dá 2 cliques de contagem: só ouça. Depois vêm mais 8: toque qualquer " +
                    "tecla do piano junto com cada um, no tempo, como se tocasse com o metrônomo. Leva cerca de 10 segundos.",
                bluetooth = "Com fone ou caixa Bluetooth, o atraso é maior e muda de um aparelho para outro. Sempre que trocar " +
                    "de fone, caixa ou alto-falante, calibre de novo.",
                durante = "Qualquer tecla serve, uma vez a cada clique, até o último.",
            ),
            textos.calibracao(regra),
        )
        assertEquals("Contagem: só ouça.", textos.faseDaCalibracao(FaseDoMetronomo.CONTAGEM))
        assertEquals("Agora toque junto com cada clique.", textos.faseDaCalibracao(FaseDoMetronomo.AVALIADOS))
        assertEquals("Agora toque junto com cada clique.", textos.faseDaCalibracao(FaseDoMetronomo.FIM))
    }

    @Test
    fun `o resultado medido`() {
        assertEquals(
            TextoDoAtrasoMedido(
                atraso = "Atraso do seu celular: 42 ms.",
                saida = "Saída do som: alto-falante do celular.",
                variacao = "Variação dos seus toques: 2 ms (o app aceita até 30 ms).",
                guardado = "Guardado. O app vai descontar esse atraso nas fases com metrônomo.",
            ),
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(42_400_000, 2_000_000, 8, 8), SaidaDeAudio.ALTO_FALANTE, regra),
        )
        val semSaida = textos.atrasoMedido(ResultadoDaCalibracao.Aceita(250_000_000, 12_000_000, 6, 8), SaidaDeAudio.DESCONHECIDA, regra)
        assertEquals("Atraso do seu celular: 250 ms.", semSaida.atraso)
        assertNull(semSaida.saida)
        assertEquals(
            "Atraso do seu celular: quase nenhum. Você tocou, em média, 20 ms antes dos cliques; o app vai levar isso em conta.",
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(-20_000_000, 5_000_000, 8, 8), SaidaDeAudio.ALTO_FALANTE, regra).atraso,
        )
        // Arredondado para 0 ms: não é "antes".
        assertEquals(
            "Atraso do seu celular: 0 ms.",
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(-300_000, 5_000_000, 8, 8), SaidaDeAudio.ALTO_FALANTE, regra).atraso,
        )
    }

    @Test
    fun `os motivos de nao medir`() {
        assertEquals(
            "O celular não informou quando os cliques tocaram, então não dá para medir. Se estiver com fone ou caixa " +
                "Bluetooth, tente com o alto-falante do celular.",
            textos.motivoDaRecusa(MotivoDaRecusa.SemHorarioDoSom(0, 6)),
        )
        assertEquals(
            "Só 5 dos 8 cliques tiveram uma tecla junto, e o app precisa de pelo menos 6. Toque uma tecla a cada clique, do primeiro ao último.",
            textos.motivoDaRecusa(MotivoDaRecusa.PoucasTeclas(5, 8, 6)),
        )
        assertEquals(
            "Os toques variaram demais em volta dos cliques (60 ms; o app aceita até 30 ms). Tente tocar exatamente junto com cada clique, sem pressa.",
            textos.motivoDaRecusa(MotivoDaRecusa.Espalhado(60_000_000, 30_000_000)),
        )
        assertEquals(
            "O atraso medido, 450 ms, é grande demais para ser só do celular. Toque junto com cada clique, e não depois dele.",
            textos.motivoDaRecusa(MotivoDaRecusa.AtrasoGrandeDemais(450_000_000, 400_000_000)),
        )
        assertEquals(
            "Você tocou, em média, 150 ms antes dos cliques: adiantado demais para medir. Toque junto com cada clique, e não antes dele.",
            textos.motivoDaRecusa(MotivoDaRecusa.AdiantadoDemais(-150_000_000, -100_000_000)),
        )
    }

    @Test
    fun `depois de nao medir, o atraso anterior continua valendo`() {
        assertNull(textos.continuaValendo(null))
        assertEquals("Continua valendo o atraso calibrado antes: 42 ms.", textos.continuaValendo(salva(42_000_000, SaidaDeAudio.BLUETOOTH)))
    }
}
