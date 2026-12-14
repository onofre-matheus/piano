package io.github.onofrematheus.piano.core.gravacao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.execucao.resumir
import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EstadoDoLeitorMidi
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.ReceptorMidi
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao.MaosDesencontradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotaExtra
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.OitavaDeslocada
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import io.github.onofrematheus.piano.core.teste.blocosDoPiano
import io.github.onofrematheus.piano.core.teste.receberComoOApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A gravação de uma execução: o que o app viu ao vivo é o que se reproduz depois. */
class GravadorMidiTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))
    private val fase3 = progressao.fase(3)
    private val notasDaFase3 = gerarNotas(hanon1, fase3.trecho, fase3.maos)

    /** Execução da fase 3 com erros, nota extra, ME uma oitava abaixo e mãos desencontradas. */
    private val eventosDaFase3: List<MidiEvent> = PerformanceSynth(inicioNs = 7_000_000_000).tocar(
        notasDaFase3,
        NotasErradas(setOf(5, 20)),
        NotaExtra(depoisDoIndice = 30, tecla = 50),
        OitavaDeslocada(Mao.ESQUERDA, -1),
        MaosDesencontradas(atrasoMs = 90, passos = setOf(4, 9, 17)),
    )
    private val blocos = blocosDoPiano(eventosDaFase3, dividir = setOf(0, 1, 2, 9, 40, 77))

    private fun idaEVolta(gravacao: GravacaoMidi) = FormatoMidiBruto.decodificar(FormatoMidiBruto.codificar(gravacao))

    @Test
    fun `os blocos do piano trazem exatamente os eventos da execucao sintetica`() {
        val (_, lidos) = receberComoOApp(blocos)
        assertEquals(eventosDaFase3, lidos.flatten())
    }

    @Test
    fun `comecando em qualquer bloco, ao vivo e reproducao dao os eventos que o app viu`() {
        val (recebidos, doApp) = receberComoOApp(blocos)
        for (primeiro in recebidos.indices step 7) {
            val inicioNs = recebidos[primeiro].bloco.instanteNs + 1_234 // o primeiro bloco chega "antes" do início
            val gravador = GravadorMidi(inicioNs)
            val aoVivo = recebidos.drop(primeiro).flatMap { gravador.receber(it) }
            val gravacao = idaEVolta(gravador.concluir())

            assertEquals(doApp.drop(primeiro).flatten(), aoVivo, "começando no bloco $primeiro")
            assertEquals(aoVivo, reproduzir(gravacao, inicioNs), "começando no bloco $primeiro")
            assertEquals(0, gravacao.blocosPerdidos)
            assertEquals(recebidos.size - primeiro, gravacao.blocos.size)
            // Instantes guardados a partir do início da execução; o primeiro bloco ficou negativo.
            assertEquals(-1_234, gravacao.blocos.first().instanteNs)
            // Sem o início, os mesmos eventos, com os instantes contados a partir dele.
            assertEquals(aoVivo.map { it.instanteNs - inicioNs }, reproduzir(gravacao).map { it.instanteNs })
        }
    }

    @Test
    fun `recalcular a partir da gravacao da o mesmo resultado do alinhador`() {
        val (recebidos, _) = receberComoOApp(blocos)
        val inicioNs = 6_500_000_000
        val gravador = GravadorMidi(inicioNs)
        val aoVivo = AlinhadorModoEspera(notasDaFase3, RESSINCRONIA)
        for (recebido in recebidos) {
            for (evento in gravador.receber(recebido)) aoVivo.receber(evento)
        }
        assertTrue(aoVivo.terminou)
        val gravacao = idaEVolta(gravador.concluir())

        fun recalcular(origemNs: Long): ResultadoModoEspera {
            val alinhador = AlinhadorModoEspera(notasDaFase3, RESSINCRONIA)
            reproduzir(gravacao, origemNs).forEach { alinhador.receber(it) }
            return alinhador.resultado()
        }
        val resultado = aoVivo.resultado()
        assertTrue(resultado.acertoPrimeira < 1.0 && resultado.notasErradas > 0 && resultado.diferencasEntreAsMaosNs.isNotEmpty())
        assertEquals(resultado, recalcular(inicioNs))
        // Em outro boot do celular o início é outro: muda só o instante absoluto de cada nota.
        val emOutroBoot = recalcular(0)
        assertNotEquals(resultado, emOutroBoot)
        assertEquals(resultado.notas.map { it.copy(instanteNs = checkNotNull(it.instanteNs) - inicioNs) }, emOutroBoot.notas)
        assertEquals(resumir(resultado, fase3), resumir(emOutroBoot, fase3))
    }

    @Test
    fun `buracos na sequencia contam como blocos perdidos`() {
        val gravador = GravadorMidi(inicioNs = 0)
        fun bloco(sequencia: Long, vararg bytes: Int) =
            BlocoRecebido(sequencia, BlocoMidi(ByteArray(bytes.size) { bytes[it].toByte() }, sequencia * 1_000), EstadoDoLeitorMidi.INICIAL)

        gravador.receber(bloco(10, 0xFE)) // começa no 10: não perdeu nada antes
        gravador.receber(bloco(11, 0xFE))
        gravador.receber(bloco(15, 0xFE)) // perdeu 12, 13 e 14
        gravador.receber(bloco(14, 0xFE)) // fora de ordem: gravado, sem contar perda
        gravador.receber(bloco(16, 0xFE))
        gravador.receber(bloco(18, 0xFE)) // perdeu 17
        assertEquals(4, gravador.blocosPerdidos)
        assertEquals(6, gravador.quantidadeDeBlocos)

        val gravacao = idaEVolta(gravador.concluir())
        assertEquals(4, gravacao.blocosPerdidos)
        assertEquals(listOf(10_000L, 11_000, 15_000, 14_000, 16_000, 18_000), gravacao.blocos.map { it.instanteNs })
    }

    @Test
    fun `piano desconectado no meio de uma mensagem e conectado de novo`() {
        // Como a fonte do app: cada conexão tem o seu ReceptorMidi (o leitor recomeça do zero), e a
        // sequência dos blocos continua de uma conexão para a outra.
        var sequencia = 1L
        val daPorta = mutableListOf<MidiEvent>()
        fun receptor() = ReceptorMidi { daPorta += it }
        fun ReceptorMidi.bloco(instanteNs: Long, vararg bytes: Int): BlocoRecebido {
            val trecho = ByteArray(bytes.size) { bytes[it].toByte() }
            return receber(trecho, 0, trecho.size, instanteNs, sequencia++)
        }

        val primeiraConexao = receptor()
        primeiraConexao.bloco(1_000, 0x90, 60, 100) // antes de a gravação começar
        val recebidos = listOf(
            primeiraConexao.bloco(2_000, 62, 90), // running status, da conexão antiga
            primeiraConexao.bloco(3_000, 64), // a nota começa... e o cabo sai
        ).let { daPrimeira ->
            val segundaConexao = receptor()
            daPrimeira + listOf(
                segundaConexao.bloco(9_000, 0x90, 65, 80), // a conexão nova manda o status completo
                segundaConexao.bloco(10_000, 65, 0),
                segundaConexao.bloco(10_300, 0xFE),
            )
        }
        assertEquals(EstadoDoLeitorMidi.INICIAL, recebidos[2].estadoAntes, "o leitor da conexão nova começa do zero")

        val gravador = GravadorMidi(inicioNs = 1_500)
        val aoVivo = recebidos.flatMap { gravador.receber(it) }
        val esperados = listOf(
            MidiEvent.NotaLigada(62, 90, 0, 2_000),
            MidiEvent.NotaLigada(65, 80, 0, 9_000),
            MidiEvent.NotaDesligada(65, 0, 0, 10_000),
        )
        // A nota 64, cortada pela desconexão, é abandonada; o resto chega igual ao que a porta leu.
        assertEquals(esperados, aoVivo)
        assertEquals(daPorta.drop(1), aoVivo)
        assertEquals(0, gravador.blocosPerdidos, "a sequência continuou: nada se perdeu")

        val gravacao = idaEVolta(gravador.concluir())
        assertEquals(EstadoDoLeitorMidi(statusEmVigor = 0x90), gravacao.estadoInicial, "o da conexão antiga")
        assertEquals(esperados, reproduzir(gravacao, inicioNs = 1_500))
    }

    @Test
    fun `o gravador conta os bytes descomprimidos como o formato`() {
        val (recebidos, _) = receberComoOApp(blocos)
        // Começa no meio de uma mensagem (estado inicial com instante), perde blocos e grava fora de ordem.
        val gravador = GravadorMidi(inicioNs = recebidos[2].bloco.instanteNs + 500)
        val gravados = recebidos.drop(2).filterIndexed { i, _ -> i != 7 && i != 30 }
        assertEquals(FormatoMidiBruto.tamanhoDescomprimido(GravacaoMidi(EstadoDoLeitorMidi.INICIAL, emptyList())), gravador.bytesDescomprimidos)
        for (recebido in gravados + gravados[3]) {
            gravador.receber(recebido)
        }
        val antesDeConcluir = gravador.bytesDescomprimidos
        val gravacao = gravador.concluir()
        assertTrue(gravacao.blocosPerdidos > 0)
        assertEquals(FormatoMidiBruto.tamanhoDescomprimido(gravacao), antesDeConcluir)
        val corpo = java.util.zip.GZIPInputStream(FormatoMidiBruto.codificar(gravacao).inputStream()).use { it.readBytes() }
        assertEquals(corpo.size.toLong(), antesDeConcluir)
    }

    @Test
    fun `gravacao sem nenhum bloco e gravacao concluida`() {
        val vazio = GravadorMidi(inicioNs = 99).concluir()
        assertEquals(GravacaoMidi(EstadoDoLeitorMidi.INICIAL, emptyList(), 0), vazio)
        assertEquals(emptyList(), reproduzir(vazio))

        val gravador = GravadorMidi(inicioNs = 0)
        gravador.concluir()
        val bloco = BlocoRecebido(1, BlocoMidi(byteArrayOf(0xFE.toByte()), 1), EstadoDoLeitorMidi.INICIAL)
        assertFailsWith<IllegalStateException> { gravador.receber(bloco) }
        assertFailsWith<IllegalStateException> { gravador.concluir() }
    }

    @Test
    fun `estado inicial guardado com o instante relativo ao inicio`() {
        // A porta já tinha lido o status e o primeiro dado de uma nota quando a gravação começou.
        val antes = EstadoDoLeitorMidi(statusEmVigor = 0x90, inicioDaMensagemNs = 9_999_000, primeiroDado = 60)
        val gravador = GravadorMidi(inicioNs = 10_000_000)
        val eventos = gravador.receber(BlocoRecebido(1, BlocoMidi(byteArrayOf(100), 10_001_000), antes))
        assertEquals(listOf<MidiEvent>(MidiEvent.NotaLigada(60, 100, 0, 9_999_000)), eventos)

        val gravacao = idaEVolta(gravador.concluir())
        assertEquals(antes.copy(inicioDaMensagemNs = -1_000), gravacao.estadoInicial)
        assertEquals(listOf<MidiEvent>(MidiEvent.NotaLigada(60, 100, 0, -1_000)), reproduzir(gravacao))
    }
}
