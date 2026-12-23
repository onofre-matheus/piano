package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MotivoDaRecusa
import io.github.onofrematheus.piano.core.calibracao.ResultadoDaCalibracao
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.calibracao.calibracaoQueVale
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import io.github.onofrematheus.piano.core.teste.CalibracaoSintetica
import io.github.onofrematheus.piano.core.teste.REGRA_DA_CALIBRACAO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Os textos da tela Calibrar o atraso e a linha do atraso no Início. */
class TextosDaCalibracaoTest {

    private val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))
    private val regra = REGRA_DA_CALIBRACAO

    private fun salva(atrasoNs: Long, saida: SaidaDeAudio, id: Long = 1, versaoDasRegras: Int = 2): CalibracaoSalva {
        val sintetica = CalibracaoSintetica()
        return Calibracao(
            inicioEpochMs = 1_766_000_000_000,
            atrasoNs = atrasoNs,
            dispersaoNs = 2_000_000,
            cliquesCasados = 12,
            cliques = 12,
            saida = saida,
            versaoDoApp = "build-70",
            versaoDasRegras = versaoDasRegras,
            medicao = sintetica.medicao(sintetica.toques(42.0)).relativa(),
        ).salva(id)
    }

    private val naoCalibrado = "Atraso do som ainda não calibrado. Ele só vai ser usado a partir da fase 4, a primeira com " +
        "metrônomo; dá para calibrar quando quiser, em cerca de 16 segundos."

    private val bluetoothNaoCalibrado = "Com fone ou caixa Bluetooth, o atraso ainda não foi calibrado. Para as fases com " +
        "metrônomo, a partir da fase 4, prefira o alto-falante do celular ou um fone com fio."

    private fun naoCalibradoNestaSaida(saida: String) =
        "Atraso ainda não calibrado para a saída do som de agora ($saida). Ele só vai ser usado a partir da fase 4, a primeira com metrônomo."

    private fun linha(saida: SaidaDeAudio, vararg ultimas: CalibracaoSalva) = textos.linhaDoAtraso(ultimas.toList(), saida, regra)

    @Test
    fun `milissegundos arredondados, sempre sem sinal, e o sentido pelo valor arredondado`() {
        assertEquals("42", milissegundos(42_499_999))
        assertEquals("43", milissegundos(42_500_000))
        assertEquals("0", milissegundos(0))
        assertEquals("0", milissegundos(-400_000))
        assertEquals("12", milissegundos(-12_400_000))
        assertEquals("13", milissegundos(-12_500_000))
        assertEquals("250", milissegundos(250_000_000))
        assertTrue(antesDoClique(-12_400_000))
        assertTrue(antesDoClique(-500_000))
        // −0,4 ms arredonda para 0: é "depois do clique".
        assertFalse(antesDoClique(-400_000))
        assertFalse(antesDoClique(0))
        assertFalse(antesDoClique(42_000_000))
        // Nenhum texto da calibração usa o sinal de menos.
        Texto.entries.filter { it.chave.startsWith("calibracao.") || it.chave.startsWith("inicio.atraso") }
            .forEach { assertFalse('−' in textos.bruto(it), it.chave) }
    }

    @Test
    fun `a linha do atraso no Inicio, com a calibracao da saida de agora e o sentido em palavras`() {
        assertEquals(
            "Atraso calibrado: 42 ms depois do clique (alto-falante do celular).",
            linha(SaidaDeAudio.ALTO_FALANTE, salva(42_000_000, SaidaDeAudio.ALTO_FALANTE)),
        )
        assertEquals(
            "Atraso calibrado: 120 ms depois do clique (fone ou caixa Bluetooth).",
            linha(SaidaDeAudio.BLUETOOTH, salva(120_000_000, SaidaDeAudio.BLUETOOTH)),
        )
        assertEquals(
            "Atraso calibrado: 18 ms depois do clique (fone ou caixa com fio).",
            linha(SaidaDeAudio.FONE_COM_FIO, salva(18_000_000, SaidaDeAudio.FONE_COM_FIO)),
        )
        assertEquals(
            "Atraso calibrado: 31 ms depois do clique (fone, caixa ou piano pelo USB).",
            linha(SaidaDeAudio.USB, salva(31_000_000, SaidaDeAudio.USB)),
        )
        assertEquals(
            "Atraso calibrado: 60 ms depois do clique (outra saída de som).",
            linha(SaidaDeAudio.OUTRA, salva(60_000_000, SaidaDeAudio.OUTRA)),
        )
        assertEquals(
            "Atraso calibrado: 12 ms antes do clique (alto-falante do celular).",
            linha(SaidaDeAudio.ALTO_FALANTE, salva(-12_000_000, SaidaDeAudio.ALTO_FALANTE)),
        )
        assertEquals(
            "Atraso calibrado: 0 ms depois do clique (alto-falante do celular).",
            linha(SaidaDeAudio.ALTO_FALANTE, salva(-400_000, SaidaDeAudio.ALTO_FALANTE)),
        )
    }

    @Test
    fun `a linha do atraso so com calibracao, para a tela Calibrar o atraso`() {
        val altoFalante = salva(-12_000_000, SaidaDeAudio.ALTO_FALANTE)
        assertEquals(
            "Atraso calibrado: 12 ms antes do clique (alto-falante do celular).",
            textos.linhaDoAtrasoCalibrado(listOf(altoFalante), SaidaDeAudio.ALTO_FALANTE),
        )
        assertNull(textos.linhaDoAtrasoCalibrado(listOf(altoFalante), SaidaDeAudio.BLUETOOTH))
        assertNull(textos.linhaDoAtrasoCalibrado(emptyList(), SaidaDeAudio.ALTO_FALANTE))
    }

    @Test
    fun `nada calibrado ainda, a linha diz quando o atraso vai ser usado e quanto leva`() {
        assertEquals(naoCalibrado, linha(SaidaDeAudio.ALTO_FALANTE))
        assertEquals(naoCalibrado, linha(SaidaDeAudio.DESCONHECIDA))
        assertEquals(naoCalibrado, linha(SaidaDeAudio.FONE_COM_FIO))
    }

    @Test
    fun `com Bluetooth sem calibracao, a linha sugere o alto-falante ou um fone com fio`() {
        assertEquals(bluetoothNaoCalibrado, linha(SaidaDeAudio.BLUETOOTH))
        assertEquals(bluetoothNaoCalibrado, linha(SaidaDeAudio.BLUETOOTH, salva(42_000_000, SaidaDeAudio.ALTO_FALANTE)))
    }

    @Test
    fun `com outra saida calibrada, mas nao a de agora, a linha diz qual falta`() {
        val altoFalante = salva(42_000_000, SaidaDeAudio.ALTO_FALANTE, id = 1)
        val bluetooth = salva(120_000_000, SaidaDeAudio.BLUETOOTH, id = 2)
        assertEquals(naoCalibradoNestaSaida("fone ou caixa com fio"), linha(SaidaDeAudio.FONE_COM_FIO, altoFalante, bluetooth))
        assertEquals(naoCalibradoNestaSaida("alto-falante do celular"), linha(SaidaDeAudio.ALTO_FALANTE, bluetooth))
        // Voltou ao alto-falante: vale de novo a calibração dele, não a do Bluetooth (mais nova).
        assertEquals("Atraso calibrado: 42 ms depois do clique (alto-falante do celular).", linha(SaidaDeAudio.ALTO_FALANTE, altoFalante, bluetooth))
        assertEquals("Atraso calibrado: 120 ms depois do clique (fone ou caixa Bluetooth).", linha(SaidaDeAudio.BLUETOOTH, altoFalante, bluetooth))
    }

    @Test
    fun `sem saber a saida de agora, vale a calibracao mais nova de todas`() {
        val altoFalante = salva(42_000_000, SaidaDeAudio.ALTO_FALANTE, id = 3)
        val bluetooth = salva(120_000_000, SaidaDeAudio.BLUETOOTH, id = 2)
        assertEquals("Atraso calibrado: 42 ms depois do clique (alto-falante do celular).", linha(SaidaDeAudio.DESCONHECIDA, bluetooth, altoFalante))
        assertEquals("Atraso calibrado: 42 ms depois do clique.", linha(SaidaDeAudio.DESCONHECIDA, salva(42_000_000, SaidaDeAudio.DESCONHECIDA)))
        assertEquals("Atraso calibrado: 12 ms antes do clique.", linha(SaidaDeAudio.DESCONHECIDA, salva(-12_000_000, SaidaDeAudio.DESCONHECIDA)))
        // Uma calibração de saída desconhecida não vale para uma saída conhecida.
        assertEquals(naoCalibradoNestaSaida("alto-falante do celular"), linha(SaidaDeAudio.ALTO_FALANTE, salva(42_000_000, SaidaDeAudio.DESCONHECIDA)))
    }

    @Test
    fun `uma calibracao de regras antigas nao vale, e a saida aparece como nao calibrada`() {
        val antiga = salva(300_000_000, SaidaDeAudio.ALTO_FALANTE, versaoDasRegras = 1)
        assertEquals(naoCalibrado, linha(SaidaDeAudio.ALTO_FALANTE, antiga))
        assertEquals(naoCalibrado, linha(SaidaDeAudio.DESCONHECIDA, antiga))
        assertNull(textos.continuaValendo(calibracaoQueVale(listOf(antiga), SaidaDeAudio.ALTO_FALANTE)))
        val nova = salva(42_000_000, SaidaDeAudio.FONE_COM_FIO, id = 2)
        assertEquals(naoCalibradoNestaSaida("alto-falante do celular"), linha(SaidaDeAudio.ALTO_FALANTE, antiga, nova))
    }

    @Test
    fun `os textos fixos da tela, com a contagem, os cliques e a duracao da regra`() {
        assertEquals(
            TextoDaCalibracao(
                pulso = "Toque no pulso, junto com o clique: não espere ouvi-lo para então tocar.",
                como = "Ao tocar em Começar, vêm 4 cliques de contagem: ainda sem tocar, conte “um e dois e” baixinho junto com " +
                    "eles. Depois vêm mais 12: siga contando e toque uma tecla do meio do teclado junto com cada um, como quem " +
                    "bate palmas numa música, com a mão solta e toque leve. Leva cerca de 16 segundos.",
                paraQue = "O som do celular sai com um pequeno atraso, o piano leva um instante para avisar o app, e cada pessoa toca " +
                    "junto com o metrônomo de um jeito um pouco diferente. O app mede tudo isso de uma vez para saber, nas fases " +
                    "com metrônomo (a partir da fase 4), se você tocou no tempo.",
                volume = "Antes de começar, ajuste o volume de mídia do celular para ouvir bem o clique mesmo com o piano soando.",
                bluetooth = "Com fone ou caixa Bluetooth, o atraso é maior, pode mudar a cada conexão e às vezes nem dá para medir; " +
                    "para estudar com metrônomo, prefira o alto-falante do celular ou um fone com fio. Se usar Bluetooth, calibre " +
                    "de novo sempre que conectar.",
            ),
            textos.calibracao(regra),
        )
        assertEquals("Contagem: ainda sem tocar, conte “um e dois e”.", textos.faseDaCalibracao(FaseDoMetronomo.CONTAGEM))
        assertEquals("Depois da contagem, uma tecla a cada clique, até o último.", textos.faseDaCalibracao(FaseDoMetronomo.AVALIADOS))
        assertEquals("Depois da contagem, uma tecla a cada clique, até o último.", textos.faseDaCalibracao(FaseDoMetronomo.FIM))
    }

    @Test
    fun `o aviso de volume baixo so aparece abaixo de metade do maximo`() {
        assertEquals(
            "O volume de mídia do celular está baixo: aumente antes de calibrar, para ouvir os cliques.",
            textos.volumeBaixo(VolumeDeMidia(7, 15), regra),
        )
        assertNull(textos.volumeBaixo(VolumeDeMidia(8, 15), regra))
    }

    private val guardado = "Guardado. Nas fases com metrônomo, a partir da fase 4, esse instante vai valer como o seu “junto com o " +
        "clique”. O app guarda um atraso para cada saída do som e usa sozinho o da saída ligada, então não precisa calibrar a " +
        "cada dia. Calibre de novo se trocar de piano ou, com fone ou caixa Bluetooth, sempre que conectar."

    @Test
    fun `o resultado medido, depois do clique`() {
        assertEquals(
            TextoDoAtrasoMedido(
                atraso = "Atraso calibrado: 42 ms depois do clique.",
                saida = "Saída do som: alto-falante do celular.",
                explicacao = "Em média, suas teclas chegaram ao app 42 milésimos de segundo depois de cada clique, somando o atraso " +
                    "do som, o do piano e o seu jeito de tocar junto. Não é uma nota: qualquer valor aceito serve, e não precisa " +
                    "repetir para mudar o número.",
                guardado = guardado,
            ),
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(42_400_000, 2_000_000, 12, 12), SaidaDeAudio.ALTO_FALANTE),
        )
        val semSaida = textos.atrasoMedido(ResultadoDaCalibracao.Aceita(140_000_000, 12_000_000, 9, 12), SaidaDeAudio.DESCONHECIDA)
        assertEquals("Atraso calibrado: 140 ms depois do clique.", semSaida.atraso)
        assertNull(semSaida.saida)
        // Arredondado para 0 ms: não é "antes".
        assertEquals(
            "Atraso calibrado: 0 ms depois do clique.",
            textos.atrasoMedido(ResultadoDaCalibracao.Aceita(-300_000, 5_000_000, 12, 12), SaidaDeAudio.ALTO_FALANTE).atraso,
        )
    }

    @Test
    fun `o resultado medido, antes do clique, sem sinal de menos`() {
        val antes = textos.atrasoMedido(ResultadoDaCalibracao.Aceita(-12_400_000, 5_000_000, 12, 12), SaidaDeAudio.ALTO_FALANTE)
        assertEquals("Atraso calibrado: 12 ms antes do clique.", antes.atraso)
        assertEquals(
            "Em média, suas teclas chegaram ao app 12 milésimos de segundo antes de cada clique: quem toca com metrônomo " +
                "costuma antecipar um pouco, e isso é normal. Não é uma nota: qualquer valor aceito serve, e não precisa " +
                "repetir para mudar o número.",
            antes.explicacao,
        )
        assertEquals(guardado, antes.guardado)
    }

    private val atrasoGrandeDemaisBluetooth = "Com fone ou caixa Bluetooth, o clique chega tarde demais para o app saber se você " +
        "tocou no tempo. Para as fases com metrônomo, use o alto-falante do celular ou um fone com fio e toque em Calibrar de novo."

    @Test
    fun `os motivos de nao medir`() {
        val alto = SaidaDeAudio.ALTO_FALANTE
        assertEquals(
            "O celular não informou quando os cliques tocaram, então não dá para medir. Se estiver com fone ou caixa " +
                "Bluetooth, tente com o alto-falante do celular ou um fone com fio; se já estiver assim, toque em Calibrar de novo.",
            textos.motivoDaRecusa(MotivoDaRecusa.SemHorarioDoSom(0, 9), alto),
        )
        assertEquals(
            "Só 8 dos 12 cliques tiveram uma tecla junto, e o app precisa de pelo menos 9. Toque uma tecla a cada clique, do " +
                "primeiro depois da contagem até o último. Se o clique estiver baixo, aumente o volume de mídia do celular.",
            textos.motivoDaRecusa(MotivoDaRecusa.PoucasTeclas(8, 12, 9), alto),
        )
        assertEquals(
            "Os toques variaram demais em volta dos cliques: 31 milésimos de segundo, e o app aceita até 30. Desta vez, conte " +
                "“um e dois e” baixinho desde a contagem e toque sempre a mesma tecla, com o mesmo dedo e a mão solta.",
            textos.motivoDaRecusa(MotivoDaRecusa.Espalhado(30_600_000, 30_000_000), alto),
        )
        assertEquals(
            "Suas teclas chegaram, em média, 230 milésimos de segundo depois de cada clique: tarde demais para ser só o atraso " +
                "do som. Parece que você esperou ouvir o clique para então tocar. Desta vez, conte “um e dois e” baixinho desde " +
                "a contagem e toque no mesmo instante do clique, como quem bate palmas numa música. Se estiver com fone ou caixa " +
                "Bluetooth, tente com o alto-falante do celular.",
            textos.motivoDaRecusa(MotivoDaRecusa.AtrasoGrandeDemais(230_000_000, 150_000_000), alto),
        )
        assertEquals(
            "Suas teclas chegaram, em média, 100 milésimos de segundo antes de cada clique: adiantado demais para medir. Desta " +
                "vez, conte “um e dois e” baixinho desde a contagem e toque no mesmo instante do clique, sem correr na frente dele.",
            textos.motivoDaRecusa(MotivoDaRecusa.AdiantadoDemais(-100_000_000, -80_000_000), alto),
        )
        assertEquals(
            "A saída do som mudou durante a calibração. Deixe o som saindo por onde você vai estudar (alto-falante do " +
                "celular, fone ou caixa) e toque em Calibrar de novo.",
            textos.motivoDaRecusa(MotivoDaRecusa.SaidaMudou, alto),
        )
    }

    @Test
    fun `com Bluetooth, o atraso fora da faixa para qualquer lado tem um texto que nao culpa o aluno`() {
        val bluetooth = SaidaDeAudio.BLUETOOTH
        assertEquals(atrasoGrandeDemaisBluetooth, textos.motivoDaRecusa(MotivoDaRecusa.AtrasoGrandeDemais(230_000_000, 150_000_000), bluetooth))
        assertEquals(atrasoGrandeDemaisBluetooth, textos.motivoDaRecusa(MotivoDaRecusa.AdiantadoDemais(-400_000_000, -80_000_000), bluetooth))
        // Os outros motivos, e a saída desconhecida, ficam com os textos de sempre.
        assertTrue(
            textos.motivoDaRecusa(MotivoDaRecusa.AtrasoGrandeDemais(230_000_000, 150_000_000), SaidaDeAudio.DESCONHECIDA)
                .startsWith("Suas teclas chegaram, em média, 230 milésimos"),
        )
        assertTrue(textos.motivoDaRecusa(MotivoDaRecusa.Espalhado(45_000_000, 30_000_000), bluetooth).startsWith("Os toques variaram"))
        assertTrue(textos.motivoDaRecusa(MotivoDaRecusa.PoucasTeclas(3, 12, 9), bluetooth).startsWith("Só 3 dos 12"))
    }

    @Test
    fun `depois de nao medir, o atraso anterior continua valendo, com a saida e sem numero`() {
        assertNull(textos.continuaValendo(null))
        assertEquals(
            "Continua valendo o último atraso calibrado para a saída do som de agora (fone ou caixa Bluetooth).",
            textos.continuaValendo(salva(42_000_000, SaidaDeAudio.BLUETOOTH)),
        )
        assertEquals(
            "Continua valendo o último atraso calibrado para a saída do som de agora (alto-falante do celular).",
            textos.continuaValendo(salva(-12_000_000, SaidaDeAudio.ALTO_FALANTE)),
        )
        assertEquals("Continua valendo o último atraso calibrado.", textos.continuaValendo(salva(42_000_000, SaidaDeAudio.DESCONHECIDA)))
    }
}
