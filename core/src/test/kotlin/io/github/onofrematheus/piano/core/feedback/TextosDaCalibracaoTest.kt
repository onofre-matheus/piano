package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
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

    private fun salva(atrasoNs: Long, saida: SaidaDeAudio, id: Long = 1): CalibracaoSalva {
        val sintetica = CalibracaoSintetica()
        return Calibracao(
            inicioEpochMs = 1_766_000_000_000,
            atrasoNs = atrasoNs,
            dispersaoNs = 2_000_000,
            cliquesCasados = 12,
            cliques = 12,
            saida = saida,
            versaoDoApp = "build-70",
            versaoDasRegras = 2,
            medicao = sintetica.medicao(sintetica.toques(42.0)).relativa(),
        ).salva(id)
    }

    private val naoCalibrado = "Antes das fases com metrônomo, calibre o atraso do som. Leva cerca de 16 segundos."

    private fun linha(saida: SaidaDeAudio, vararg ultimas: CalibracaoSalva) = textos.linhaDoAtraso(ultimas.toList(), saida, regra)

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
    fun `a linha do atraso no Inicio, com a calibracao da saida de agora`() {
        assertEquals("Atraso calibrado: 42 ms (alto-falante do celular).", linha(SaidaDeAudio.ALTO_FALANTE, salva(42_000_000, SaidaDeAudio.ALTO_FALANTE)))
        assertEquals("Atraso calibrado: 250 ms (fone ou caixa Bluetooth).", linha(SaidaDeAudio.BLUETOOTH, salva(250_000_000, SaidaDeAudio.BLUETOOTH)))
        assertEquals("Atraso calibrado: 18 ms (fone ou caixa com fio).", linha(SaidaDeAudio.FONE_COM_FIO, salva(18_000_000, SaidaDeAudio.FONE_COM_FIO)))
        assertEquals(
            "Atraso calibrado: 31 ms (som pelo cabo USB, talvez o próprio piano).",
            linha(SaidaDeAudio.USB, salva(31_000_000, SaidaDeAudio.USB)),
        )
        assertEquals("Atraso calibrado: 60 ms (outra saída de som).", linha(SaidaDeAudio.OUTRA, salva(60_000_000, SaidaDeAudio.OUTRA)))
        // Negativo, sempre com o sinal de menos tipográfico.
        assertEquals("Atraso calibrado: −12 ms (alto-falante do celular).", linha(SaidaDeAudio.ALTO_FALANTE, salva(-12_000_000, SaidaDeAudio.ALTO_FALANTE)))
    }

    @Test
    fun `nada calibrado ainda, a linha diz para que serve e quanto leva`() {
        assertEquals(naoCalibrado, linha(SaidaDeAudio.ALTO_FALANTE))
        assertEquals(naoCalibrado, linha(SaidaDeAudio.DESCONHECIDA))
    }

    @Test
    fun `com outra saida calibrada, mas nao a de agora, a linha diz qual falta`() {
        val altoFalante = salva(42_000_000, SaidaDeAudio.ALTO_FALANTE, id = 1)
        val bluetooth = salva(230_000_000, SaidaDeAudio.BLUETOOTH, id = 2)
        assertEquals(
            "Atraso ainda não calibrado com fone ou caixa com fio. Calibre antes das fases com metrônomo.",
            linha(SaidaDeAudio.FONE_COM_FIO, altoFalante, bluetooth),
        )
        assertEquals(
            "Atraso ainda não calibrado com fone ou caixa Bluetooth. Calibre antes das fases com metrônomo.",
            linha(SaidaDeAudio.BLUETOOTH, altoFalante),
        )
        // Voltou ao alto-falante: vale de novo a calibração dele, não a do Bluetooth (mais nova).
        assertEquals("Atraso calibrado: 42 ms (alto-falante do celular).", linha(SaidaDeAudio.ALTO_FALANTE, altoFalante, bluetooth))
        assertEquals("Atraso calibrado: 230 ms (fone ou caixa Bluetooth).", linha(SaidaDeAudio.BLUETOOTH, altoFalante, bluetooth))
    }

    @Test
    fun `sem saber a saida de agora, vale a calibracao mais nova de todas`() {
        val altoFalante = salva(42_000_000, SaidaDeAudio.ALTO_FALANTE, id = 3)
        val bluetooth = salva(230_000_000, SaidaDeAudio.BLUETOOTH, id = 2)
        assertEquals("Atraso calibrado: 42 ms (alto-falante do celular).", linha(SaidaDeAudio.DESCONHECIDA, bluetooth, altoFalante))
        assertEquals("Atraso calibrado: 42 ms.", linha(SaidaDeAudio.DESCONHECIDA, salva(42_000_000, SaidaDeAudio.DESCONHECIDA)))
        // Uma calibração de saída desconhecida não vale para uma saída conhecida.
        assertEquals(
            "Atraso ainda não calibrado com alto-falante do celular. Calibre antes das fases com metrônomo.",
            linha(SaidaDeAudio.ALTO_FALANTE, salva(42_000_000, SaidaDeAudio.DESCONHECIDA)),
        )
    }

    @Test
    fun `os textos fixos da tela, com a contagem, os cliques e a duracao da regra`() {
        assertEquals(
            TextoDaCalibracao(
                paraQue = "O som do celular sai com um pequeno atraso, o piano leva um instante para avisar o app, e cada pessoa toca " +
                    "junto com o metrônomo de um jeito um pouco diferente. O app mede tudo isso de uma vez para saber, nas fases " +
                    "com metrônomo, se você tocou no tempo.",
                como = "Ao tocar em Começar, o metrônomo dá 4 cliques de contagem: só ouça e conte junto, em silêncio. Depois vêm " +
                    "mais 12: toque uma tecla do meio do teclado junto com cada um, no mesmo instante do clique. Não espere ouvir " +
                    "o clique para então tocar: acompanhe o pulso, como quem bate palmas no tempo de uma música. Mão solta e " +
                    "toque leve. Leva cerca de 16 segundos.",
                volume = "Antes de começar, ajuste o volume de mídia do celular para ouvir bem o clique mesmo com o piano soando.",
                bluetooth = "Com fone ou caixa Bluetooth, o atraso é maior, pode mudar a cada conexão e às vezes nem dá para medir; " +
                    "para estudar com metrônomo, prefira o alto-falante do celular ou um fone com fio. Calibre de novo sempre que " +
                    "trocar de fone, caixa ou alto-falante.",
                durante = "Uma tecla a cada clique, no mesmo instante dele, até o último.",
            ),
            textos.calibracao(regra),
        )
        assertEquals("Contagem: ouça e conte junto.", textos.faseDaCalibracao(FaseDoMetronomo.CONTAGEM))
        assertEquals("Agora toque junto com cada clique.", textos.faseDaCalibracao(FaseDoMetronomo.AVALIADOS))
        assertEquals("Agora toque junto com cada clique.", textos.faseDaCalibracao(FaseDoMetronomo.FIM))
    }

    @Test
    fun `o aviso de volume baixo so aparece abaixo do minimo`() {
        assertEquals(
            "O volume de mídia do celular está baixo: aumente antes de começar, para ouvir os cliques.",
            textos.volumeBaixo(VolumeDeMidia(4, 15), regra),
        )
        assertNull(textos.volumeBaixo(VolumeDeMidia(5, 15), regra))
    }

    @Test
    fun `o resultado medido`() {
        assertEquals(
            TextoDoAtrasoMedido(
                atraso = "Atraso medido: 42 ms.",
                saida = "Saída do som: alto-falante do celular.",
                variacao = "Variação dos seus toques: 2 ms (o app aceita até 30 ms).",
                guardado = "Guardado. O app vai descontar esse atraso nas fases com metrônomo. Se trocar de fone, caixa ou alto-falante, calibre de novo.",
            ),
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(42_400_000, 2_000_000, 12, 12), SaidaDeAudio.ALTO_FALANTE, regra),
        )
        val semSaida = textos.atrasoMedido(ResultadoDaCalibracao.Aceita(140_000_000, 12_000_000, 9, 12), SaidaDeAudio.DESCONHECIDA, regra)
        assertEquals("Atraso medido: 140 ms.", semSaida.atraso)
        assertNull(semSaida.saida)
        // Negativo: o número aparece duas vezes, com o sinal na primeira.
        assertEquals(
            "Atraso medido: −20 ms. Você tocou, em média, 20 ms antes dos cliques, o que é comum ao tocar com metrônomo; " +
                "o app vai tratar esse ponto como o seu “junto com o clique”.",
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(-20_000_000, 5_000_000, 12, 12), SaidaDeAudio.ALTO_FALANTE, regra).atraso,
        )
        // Arredondado para 0 ms: não é "antes".
        assertEquals(
            "Atraso medido: 0 ms.",
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(-300_000, 5_000_000, 12, 12), SaidaDeAudio.ALTO_FALANTE, regra).atraso,
        )
    }

    @Test
    fun `os motivos de nao medir`() {
        assertEquals(
            "O celular não informou quando os cliques tocaram, então não dá para medir. Se estiver com fone ou caixa " +
                "Bluetooth, tente com o alto-falante do celular ou um fone com fio; se já estiver assim, toque em Calibrar de novo.",
            textos.motivoDaRecusa(MotivoDaRecusa.SemHorarioDoSom(0, 9)),
        )
        assertEquals(
            "Só 8 dos 12 cliques tiveram uma tecla junto, e o app precisa de pelo menos 9. Toque uma tecla a cada clique, do " +
                "primeiro depois da contagem até o último. Se o clique estiver baixo, aumente o volume de mídia do celular.",
            textos.motivoDaRecusa(MotivoDaRecusa.PoucasTeclas(8, 12, 9)),
        )
        assertEquals(
            "Os toques variaram demais em volta dos cliques (60 ms; o app aceita até 30 ms). Desta vez, conte “um e dois e” " +
                "baixinho junto com os cliques e toque sempre a mesma tecla, com o mesmo dedo e a mão solta.",
            textos.motivoDaRecusa(MotivoDaRecusa.Espalhado(60_000_000, 30_000_000)),
        )
        assertEquals(
            "O atraso medido, 230 ms, é grande demais para ser só do som: parece que você esperou ouvir cada clique para " +
                "então tocar. Desta vez, conte junto com a contagem e toque no mesmo instante do clique, como quem bate palmas " +
                "no tempo de uma música. Se estiver com fone ou caixa Bluetooth, tente com o alto-falante do celular.",
            textos.motivoDaRecusa(MotivoDaRecusa.AtrasoGrandeDemais(230_000_000, 150_000_000)),
        )
        assertEquals(
            "Você tocou, em média, 100 ms antes dos cliques: adiantado demais para medir. Deixe o clique chegar: conte junto " +
                "com a contagem e toque no mesmo instante dele, sem correr.",
            textos.motivoDaRecusa(MotivoDaRecusa.AdiantadoDemais(-100_000_000, -80_000_000)),
        )
        assertEquals(
            "A saída do som mudou durante a calibração. Toque em Calibrar de novo.",
            textos.motivoDaRecusa(MotivoDaRecusa.SaidaMudou),
        )
    }

    @Test
    fun `depois de nao medir, o atraso anterior continua valendo, com a saida`() {
        assertNull(textos.continuaValendo(null))
        assertEquals(
            "Continua valendo o atraso calibrado antes: 42 ms (fone ou caixa Bluetooth).",
            textos.continuaValendo(salva(42_000_000, SaidaDeAudio.BLUETOOTH)),
        )
        assertEquals(
            "Continua valendo o atraso calibrado antes: −12 ms (alto-falante do celular).",
            textos.continuaValendo(salva(-12_000_000, SaidaDeAudio.ALTO_FALANTE)),
        )
        assertEquals("Continua valendo o atraso calibrado antes: 42 ms.", textos.continuaValendo(salva(42_000_000, SaidaDeAudio.DESCONHECIDA)))
    }
}
