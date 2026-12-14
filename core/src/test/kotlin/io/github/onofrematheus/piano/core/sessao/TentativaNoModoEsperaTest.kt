package io.github.onofrematheus.piano.core.sessao

import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.RepositorioEmMemoria
import io.github.onofrematheus.piano.core.execucao.rodar
import io.github.onofrematheus.piano.core.feedback.CabecalhoDaFase
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.midi.BlocoMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EstadoDoLeitorMidi
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaFase
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.blocosDoPiano
import io.github.onofrematheus.piano.core.teste.receberComoOApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A tentativa da tela Tocando, do Começar ao fim, com blocos do piano como o app recebe. */
class TentativaNoModoEsperaTest {

    private val mundo = Mundo.primeiro()
    private val repositorio = RepositorioEmMemoria()
    private val inicioNs = 4_000_000_000L
    private val nenhuma = SituacaoDaFase(0, 0, 3, concluida = false)

    /** Os blocos que o app receberia do piano com a [fase] tocada pelo [PerformanceSynth]. */
    private fun blocos(fase: Fase, vararg perturbacoes: Perturbacao, eventosAMais: List<MidiEvent> = emptyList()): List<BlocoRecebido> {
        val eventos = (PerformanceSynth().tocar(mundo.notas(fase), *perturbacoes) + eventosAMais).sortedBy { it.instanteNs }
        return receberComoOApp(blocosDoPiano(eventos)).first
    }

    private fun tentativa(numero: Int, situacao: SituacaoDaFase = nenhuma) =
        mundo.novaTentativa(mundo.progressao.fase(numero), situacao, inicioNs)

    /** O relatório como o app o monta: com a situação da fase lida depois de salvar. */
    private suspend fun relatorio(salva: ExecucaoSalva, usouOPedal: Boolean) =
        mundo.relatorio(salva, mundo.progresso(repositorio).situacoes.getValue(salva.fase), usouOPedal)

    private fun TentativaNoModoEspera.tocando() = assertIs<EstadoDaTentativa.Tocando>(estado)

    @Test
    fun `fase 1 sem erro, do comece ao relatorio aprovada 1 de 3`() = rodar {
        val tentativa = tentativa(1)
        assertEquals(CabecalhoDaFase("Fase 1 · Reconhecimento", "Mão direita"), tentativa.cabecalho)
        assertEquals(EstadoDaTentativa.Tocando("Repetição 1 de 4", "Nota 1 de 8", "Comece quando quiser, pelo dó."), tentativa.estado)

        val blocos = blocos(tentativa.fase)
        val repeticoes = mutableListOf<String>()
        val posicoes = mutableListOf(tentativa.tocando().posicao)
        for (bloco in blocos) {
            tentativa.receber(bloco)
            (tentativa.estado as? EstadoDaTentativa.Tocando)?.let {
                repeticoes += it.repeticao
                if (posicoes.lastOrNull() != it.posicao) posicoes += it.posicao
            }
        }
        assertEquals(listOf("Repetição 1 de 4", "Repetição 2 de 4", "Repetição 3 de 4", "Repetição 4 de 4"), repeticoes.distinct())
        // A posição anda nota a nota e recomeça a cada repetição.
        assertEquals(List(4) { (1..8).map { "Nota $it de 8" } }.flatten(), posicoes)
        assertEquals(EstadoDaTentativa.Terminou, tentativa.estado)
        assertFalse(tentativa.usouOPedal)

        val paraSalvar = assertNotNull(tentativa.paraSalvar)
        val salva = paraSalvar.salvarEm(repositorio, 1_765_500_000_000, "build-42", "Digital Piano")
        assertEquals(SituacaoDaExecucao.Aprovada, salva.situacao)
        assertEquals(32, salva.resumo.acertadasNaPrimeira)
        val relatorio = assertNotNull(relatorio(salva, paraSalvar.usouOPedal))
        assertEquals("Aprovada", relatorio.titulo)
        assertEquals(listOf("Aprovadas seguidas: 1 de 3"), relatorio.progresso)
    }

    @Test
    fun `o aviso acompanha as teclas`() {
        val tentativa = tentativa(1)
        val avisos = mutableListOf<String?>()
        // No lugar do mi, primeiro o ré (o fá seria a próxima nota: "Pulou o mi.").
        for (bloco in blocos(tentativa.fase, NotasErradas(setOf(1), desvioSemitons = -2))) {
            tentativa.receber(bloco)
            (tentativa.estado as? EstadoDaTentativa.Tocando)?.let { if (avisos.lastOrNull() != it.aviso) avisos += it.aviso }
        }
        assertEquals(listOf("Comece quando quiser, pelo dó.", null, "Não é o ré. Confira no livro.", null), avisos)
    }

    @Test
    fun `erra e segue - a posicao pula para acompanhar e o aviso some`() = rodar {
        val tentativa = tentativa(1)
        val avisos = mutableListOf<String?>()
        val posicoes = mutableListOf(tentativa.tocando().posicao)
        // Dó, ré no lugar do mi, e segue lendo: fá, sol, lá…
        for (bloco in blocos(tentativa.fase, Perturbacao.ErraESegue(setOf(1), desvioSemitons = -2))) {
            tentativa.receber(bloco)
            (tentativa.estado as? EstadoDaTentativa.Tocando)?.let {
                if (avisos.lastOrNull() != it.aviso) avisos += it.aviso
                if (posicoes.last() != it.posicao) posicoes += it.posicao
            }
        }
        assertEquals(listOf("Comece quando quiser, pelo dó.", null, "Não é o ré. Confira no livro.", null), avisos)
        // Da nota 2 direto para a 6, na terceira nota certa seguida (o lá); depois, as repetições inteiras.
        assertEquals(listOf(1, 2, 6, 7, 8).map { "Nota $it de 8" } + List(3) { (1..8).map { "Nota $it de 8" } }.flatten(), posicoes)
        assertEquals(EstadoDaTentativa.Terminou, tentativa.estado)
        val salva = assertNotNull(tentativa.paraSalvar).salvarEm(repositorio, 0, "build-42", null)
        assertEquals(SituacaoDaExecucao.Aprovada, salva.situacao)
        assertEquals(31, salva.resumo.acertadasNaPrimeira)
    }

    @Test
    fun `um bloco que nao chegou interrompe na hora e salva o que foi tocado, que nao conta`() = rodar {
        val tentativa = tentativa(1, SituacaoDaFase(1, 0, 3, concluida = false))
        val blocos = blocos(tentativa.fase)
        val perdido = blocos.size / 2
        blocos.filterIndexed { i, _ -> i != perdido }.forEach { tentativa.receber(it) }
        assertEquals(
            EstadoDaTentativa.Interrompida(
                MotivoDeNaoContar.EVENTOS_PERDIDOS,
                "Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra: " +
                    "você continua com 1 de 3 aprovadas seguidas. Quando quiser, toque em Começar de novo.",
            ),
            tentativa.estado,
        )
        val salva = assertNotNull(tentativa.paraSalvar).salvarEm(repositorio, 0, "build-42", null)
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS), salva.situacao)
        assertTrue(salva.resumo.notas < 32)
        assertEquals(1, salva.metadados.blocosPerdidos)
        assertNull(relatorio(salva, usouOPedal = false))
    }

    @Test
    fun `na revisao, o texto dos blocos perdidos nao fala em contagem`() {
        val tentativa = tentativa(1, SituacaoDaFase(0, 0, 3, concluida = true))
        val blocos = blocos(tentativa.fase)
        // Até a primeira nota certa (o "Comece…" some); depois, um bloco não chega.
        val ate = blocos.indexOfFirst { tentativa.receber(it); tentativa.tocando().aviso == null }
        tentativa.receber(blocos[ate + 2])
        val interrompida = assertIs<EstadoDaTentativa.Interrompida>(tentativa.estado)
        assertEquals(
            "Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra. " +
                "Quando quiser, toque em Começar de novo.",
            interrompida.texto,
        )
        assertNotNull(tentativa.paraSalvar, "já tinha começado: os eventos brutos são guardados")
    }

    @Test
    fun `um bloco que nao chegou antes da primeira nota certa nao salva nada e nao fala em nao contar`() {
        for (situacao in listOf(SituacaoDaFase(1, 0, 3, concluida = false), SituacaoDaFase(0, 0, 3, concluida = true))) {
            val tentativa = tentativa(1, situacao)
            // Uma tecla antes de começar (o ré) e, depois, um bloco que não chegou (falta o 2).
            tentativa.receber(BlocoRecebido(1, BlocoMidi(byteArrayOf(0x90.toByte(), 62, 64), inicioNs + 1_000_000), EstadoDoLeitorMidi.INICIAL))
            tentativa.receber(BlocoRecebido(3, BlocoMidi(byteArrayOf(0x90.toByte(), 60, 64), inicioNs + 9_000_000), EstadoDoLeitorMidi.INICIAL))
            assertEquals(
                EstadoDaTentativa.Interrompida(
                    MotivoDeNaoContar.EVENTOS_PERDIDOS,
                    "Parte do que você tocou não chegou ao app (não foi erro seu). Quando quiser, toque em Começar de novo.",
                ),
                tentativa.estado,
            )
            assertNull(tentativa.paraSalvar, "ainda não tinha começado: nada a salvar")
        }
    }

    @Test
    fun `nas maos juntas, desconectar depois da primeira tecla do primeiro par ja conta como comecou, no texto e no salvar`() = rodar {
        val tentativa = tentativa(3)
        // Só o dó da mão esquerda do primeiro par (dó + dó): o app espera o outro dó.
        tentativa.receber(BlocoRecebido(1, BlocoMidi(byteArrayOf(0x90.toByte(), 48, 64), inicioNs + 1_000_000), EstadoDoLeitorMidi.INICIAL))
        assertNull(tentativa.tocando().aviso)
        tentativa.pianoDesconectou()
        assertEquals(
            EstadoDaTentativa.Interrompida(
                MotivoDeNaoContar.PIANO_DESCONECTADO,
                "O piano desconectou na 1ª repetição. Esta execução não conta, nem a favor nem contra. " +
                    "Quando ele voltar, toque em Começar de novo.",
            ),
            tentativa.estado,
        )
        val salva = assertNotNull(tentativa.paraSalvar, "o texto diz \"não conta\": a execução é guardada").salvarEm(repositorio, 0, "build-42", null)
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), salva.situacao)
        assertEquals(1, salva.resumo.notas, "a tecla do par entra como a nota da mão esquerda")
    }

    @Test
    fun `o piano desconecta na segunda repeticao`() = rodar {
        val tentativa = tentativa(3)
        val blocos = blocos(tentativa.fase)
        val ate = blocos.indexOfFirst { tentativa.receber(it); tentativa.tocando().repeticao == "Repetição 2 de 4" }
        tentativa.pianoDesconectou()
        assertEquals(
            EstadoDaTentativa.Interrompida(
                MotivoDeNaoContar.PIANO_DESCONECTADO,
                "O piano desconectou na 2ª repetição. Esta execução não conta, nem a favor nem contra. " +
                    "Quando ele voltar, toque em Começar de novo.",
            ),
            tentativa.estado,
        )
        // O resto não muda mais nada.
        blocos.drop(ate + 1).forEach { tentativa.receber(it) }
        tentativa.verificarTempo(inicioNs + 3_600_000_000_000)
        assertIs<EstadoDaTentativa.Interrompida>(tentativa.estado)

        val salva = assertNotNull(tentativa.paraSalvar).salvarEm(repositorio, 0, "build-42", null)
        assertEquals(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), salva.situacao)
        assertEquals(16, salva.resumo.notas, "a 1ª repetição inteira, nas duas mãos")
    }

    @Test
    fun `desconectar antes da primeira nota certa nao salva nada e nao fala em nao contar`() {
        val tentativa = tentativa(1)
        // Teclas antes de começar não fazem a execução começar.
        tentativa.receber(BlocoRecebido(1, BlocoMidi(byteArrayOf(0x90.toByte(), 62, 64), inicioNs + 1_000_000), EstadoDoLeitorMidi.INICIAL))
        assertEquals("Comece quando quiser, pelo dó.", tentativa.tocando().aviso)
        tentativa.pianoDesconectou()
        assertEquals(
            EstadoDaTentativa.Interrompida(
                MotivoDeNaoContar.PIANO_DESCONECTADO,
                "O piano desconectou. Quando ele voltar, toque em Começar de novo.",
            ),
            tentativa.estado,
        )
        assertNull(tentativa.paraSalvar)
    }

    @Test
    fun `passou de 10 minutos, encerra e descarta`() {
        val tentativa = tentativa(1)
        val blocos = blocos(tentativa.fase)
        blocos.take(10).forEach { tentativa.receber(it) }
        tentativa.verificarTempo(inicioNs + 10 * 60_000_000_000L - 1)
        tentativa.tocando()
        tentativa.verificarTempo(inicioNs + 10 * 60_000_000_000L)
        assertEquals(
            EstadoDaTentativa.Encerrada("A execução passou de 10 minutos e foi encerrada. Faça uma pausa; quando quiser, toque em Começar."),
            tentativa.estado,
        )
        assertNull(tentativa.paraSalvar)
        blocos.drop(10).forEach { tentativa.receber(it) }
        assertIs<EstadoDaTentativa.Encerrada>(tentativa.estado)
    }

    @Test
    fun `um bloco depois de 10 minutos tambem encerra`() {
        val tentativa = mundo.novaTentativa(mundo.progressao.fase(1), nenhuma, inicioNs = 4_000_000_000L - 10 * 60_000_000_000L)
        tentativa.receber(blocos(tentativa.fase).first())
        assertIs<EstadoDaTentativa.Encerrada>(tentativa.estado)
    }

    @Test
    fun `a gravacao perto do teto de tamanho encerra antes de passar dele`() {
        val tentativa = tentativa(1)
        val activeSensing = ByteArray(1_000) { 0xFE.toByte() }
        var sequencia = 0L
        while (tentativa.estado is EstadoDaTentativa.Tocando) {
            sequencia++
            tentativa.receber(BlocoRecebido(sequencia, BlocoMidi(activeSensing, inicioNs + sequencia * 1_000_000), EstadoDoLeitorMidi.INICIAL))
        }
        assertEquals(
            EstadoDaTentativa.Encerrada("A execução ficou grande demais para o app guardar e foi encerrada. Faça uma pausa; quando quiser, toque em Começar."),
            tentativa.estado,
        )
        // Cada bloco ocupa 1005 bytes no formato: o tamanho (2), o delta de 1 ms (3) e os 1000 bytes.
        assertTrue(1_005 * (sequencia - 1) <= TentativaNoModoEspera.ENCERRAR_ACIMA_DE_BYTES, "parou no primeiro bloco acima")
        assertTrue(1_005 * sequencia + 32 < FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS, "bem antes do teto")
    }

    @Test
    fun `a folga do teto de tamanho cabe o maior bloco e o maior cabecalho`() {
        val maiorBloco = FormatoMidiBruto.tamanhoDoBloco(Long.MAX_VALUE, FormatoMidiBruto.MAXIMO_DE_BYTES_POR_BLOCO)
        val maiorCabecalho = FormatoMidiBruto.tamanhoDoCabecalho(
            EstadoDoLeitorMidi(statusEmVigor = 0x90, inicioDaMensagemNs = Long.MIN_VALUE, primeiroDado = 60),
            blocosPerdidos = Long.MAX_VALUE,
            quantidadeDeBlocos = Long.MAX_VALUE,
        )
        // Abaixo do limiar, um bloco a mais (com o cabeçalho que cresce) nunca passa do teto do formato.
        assertTrue(
            FormatoMidiBruto.MAXIMO_DE_BYTES_DESCOMPRIMIDOS - TentativaNoModoEspera.ENCERRAR_ACIMA_DE_BYTES > maiorBloco + maiorCabecalho,
        )
    }

    @Test
    fun `o pedal abaixado depois de comecar vira a dica do pedal`() = rodar {
        val fase1 = mundo.progressao.fase(1)
        fun pedal(valor: Int, instanteNs: Long) = MidiEvent.Controle(64, valor, 0, instanteNs)

        // Abaixado e solto antes de começar: não conta.
        val antes = tentativa(1)
        blocos(fase1, eventosAMais = listOf(pedal(127, 4_500_000_000), pedal(0, 4_600_000_000))).forEach { antes.receber(it) }
        assertEquals(EstadoDaTentativa.Terminou, antes.estado)
        assertFalse(antes.usouOPedal)

        // Abaixado antes de começar e segurado: conta.
        val segurado = tentativa(1)
        blocos(fase1, eventosAMais = listOf(pedal(127, 4_500_000_000))).forEach { segurado.receber(it) }
        assertTrue(segurado.usouOPedal)

        // Abaixado no meio.
        val noMeio = tentativa(1)
        blocos(fase1, eventosAMais = listOf(pedal(100, 12_100_000_000), pedal(0, 13_000_000_000))).forEach { noMeio.receber(it) }
        assertTrue(noMeio.usouOPedal)
        val paraSalvar = assertNotNull(noMeio.paraSalvar)
        assertTrue(paraSalvar.usouOPedal)
        val salva = paraSalvar.salvarEm(repositorio, 0, "build-42", null)
        assertEquals(
            "Você usou o pedal. O Hanon é tocado sem pedal: deixe o pé fora dele.",
            assertNotNull(relatorio(salva, paraSalvar.usouOPedal)).dicaPrincipal,
        )
    }
}
