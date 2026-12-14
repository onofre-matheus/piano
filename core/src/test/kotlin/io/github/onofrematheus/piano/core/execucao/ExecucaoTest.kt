@file:OptIn(MontagemManualDaExecucao::class)

package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravadorMidi
import io.github.onofrematheus.piano.core.gravacao.reproduzir
import io.github.onofrematheus.piano.core.alinhamento.ResultadoModoEspera
import io.github.onofrematheus.piano.core.gravacao.GravacaoMidi
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.progressao.MotivoDeNaoContar
import io.github.onofrematheus.piano.core.progressao.Progressao
import io.github.onofrematheus.piano.core.progressao.RegistroDeExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao.Aprovada
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao.NaoConta
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao.Reprovada
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import io.github.onofrematheus.piano.core.teste.blocosDoPiano
import io.github.onofrematheus.piano.core.teste.receberComoOApp
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Montar uma execução a partir do alinhador e da gravação, decidir o veredito, salvar e saber a fase atual. */
class ExecucaoTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val textoDaProgressao = Recursos.lerTexto(Recursos.PROGRESSAO)
    private val progressao = lerProgressao(textoDaProgressao)
    private val repositorio = RepositorioEmMemoria()

    /** O `progression.json` real pedindo [n] execuções seguidas em todas as fases. */
    private fun progressaoPedindo(n: Int): Progressao {
        val trecho = "\"execucoes_seguidas\": 3"
        assertTrue(trecho in textoDaProgressao)
        return lerProgressao(textoDaProgressao.replace(trecho, "\"execucoes_seguidas\": $n"))
    }

    /** O que uma tentativa da fase produz no app: o resultado do alinhador ao vivo e a gravação. */
    private class Tentativa(val resultado: ResultadoModoEspera, val gravacao: GravacaoMidi)

    /**
     * Toca a [fase] como o app faria: blocos brutos, gravador, alinhador ao vivo. Com [perderUmBloco],
     * o 11º bloco não chega à gravação (o buffer da porta transbordou).
     */
    private fun tentativa(fase: Fase, vararg perturbacoes: Perturbacao, perderUmBloco: Boolean = false): Tentativa {
        val notas = gerarNotas(hanon1, fase.trecho, fase.maos)
        val (recebidos, _) = receberComoOApp(blocosDoPiano(PerformanceSynth().tocar(notas, *perturbacoes)))
        val gravador = GravadorMidi(inicioNs = 4_000_000_000)
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
        recebidos.filterIndexed { i, _ -> !(perderUmBloco && i == 10) }
            .forEach { recebido -> gravador.receber(recebido).forEach { alinhador.receber(it) } }
        return Tentativa(alinhador.resultado(), gravador.concluir())
    }

    /** A execução montada de uma [tentativa] da [fase], depois do [historico] da fase. */
    private fun tocar(
        fase: Fase,
        vararg perturbacoes: Perturbacao,
        inicioEpochMs: Long = 1_765_500_000_000,
        perderUmBloco: Boolean = false,
        pianoDesconectou: Boolean = false,
        historico: List<RegistroDeExecucao> = emptyList(),
    ): Execucao {
        val tentativa = tentativa(fase, *perturbacoes, perderUmBloco = perderUmBloco)
        return execucaoDoModoEspera(
            exercicio = hanon1.id,
            fase = fase,
            inicioEpochMs = inicioEpochMs,
            resultado = tentativa.resultado,
            gravacao = tentativa.gravacao,
            versaoDoApp = "build-42",
            aparelhoMidi = "Digital Piano",
            pianoDesconectou = pianoDesconectou,
            historicoDaFase = historico,
        )
    }

    /** Toca e salva pelo repositório, como a parte C fará; devolve a execução como ficou salva. */
    private suspend fun tocarESalvar(
        fase: Fase,
        vararg perturbacoes: Perturbacao,
        perderUmBloco: Boolean = false,
        pianoDesconectou: Boolean = false,
    ): ExecucaoSalva {
        val tentativa = tentativa(fase, *perturbacoes, perderUmBloco = perderUmBloco)
        return repositorio.salvarDoModoEspera(
            exercicio = hanon1.id,
            fase = fase,
            inicioEpochMs = 1_765_500_000_000,
            resultado = tentativa.resultado,
            gravacao = tentativa.gravacao,
            versaoDoApp = "build-42",
            aparelhoMidi = "Digital Piano",
            pianoDesconectou = pianoDesconectou,
        )
    }

    private val doisErros = NotasErradas(setOf(1, 2))

    @Test
    fun `execucao montada aprova pela regra da fase e guarda as versoes`() {
        val fase1 = progressao.fase(1)
        val umErro = tocar(fase1, NotasErradas(setOf(3)))
        assertEquals(Aprovada, umErro.situacao, "31 de 32 é 96,9%: aprovada com o mínimo de 95%")
        assertFalse(umErro.concluiuAFase)
        assertEquals(31.0 / 32, umErro.acertoPrimeira)
        assertEquals(MetadadosDaExecucao("build-42", "Digital Piano", FormatoMidiBruto.VERSAO, AlinhadorModoEspera.VERSAO_DAS_REGRAS, 0), umErro.metadados)
        assertEquals("hanon-01", umErro.exercicio)
        assertEquals(1, umErro.fase)

        assertEquals(Reprovada, tocar(fase1, NotasErradas(setOf(3, 20))).situacao, "30 de 32 é 93,75%")
    }

    @Test
    fun `com eventos perdidos ou o piano desconectado a execucao nao conta`() {
        val fase1 = progressao.fase(1)
        val perdeu = tocar(fase1, perderUmBloco = true)
        assertEquals(1, perdeu.metadados.blocosPerdidos)
        assertEquals(NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS), perdeu.situacao)

        val desconectou = tocar(fase1, pianoDesconectou = true)
        assertEquals(0, desconectou.metadados.blocosPerdidos)
        assertEquals(NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), desconectou.situacao)

        // As duas coisas: a desconexão é o motivo guardado.
        assertEquals(NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), tocar(fase1, perderUmBloco = true, pianoDesconectou = true).situacao)

        // Mesmo depois de duas aprovadas, uma que não conta não conclui a fase. Os eventos ficam guardados.
        val aprovadas = listOf(RegistroDeExecucao(Aprovada), RegistroDeExecucao(Aprovada))
        val terceira = tocar(fase1, perderUmBloco = true, historico = aprovadas)
        assertFalse(terceira.concluiuAFase)
        assertEquals(1, FormatoMidiBruto.decodificar(terceira.eventosBrutos).blocosPerdidos)
    }

    @Test
    fun `a execucao que completa as aprovadas seguidas leva a marca de concluiu a fase`() {
        val fase1 = progressao.fase(1)
        val aprovada = RegistroDeExecucao(Aprovada)
        assertFalse(tocar(fase1, historico = listOf(aprovada)).concluiuAFase)
        assertTrue(tocar(fase1, historico = listOf(aprovada, aprovada)).concluiuAFase)
        assertFalse(tocar(fase1, doisErros, historico = listOf(aprovada, aprovada)).concluiuAFase)
        // Só uma aprovada conclui a fase.
        assertFailsWith<IllegalArgumentException> { tocar(fase1, doisErros).copy(concluiuAFase = true) }
    }

    @Test
    fun `os eventos brutos salvos reproduzem a execucao e dao o mesmo resumo`() {
        val fase3 = progressao.fase(3)
        val execucao = tocar(fase3, NotasErradas(setOf(10)))
        val gravacao = FormatoMidiBruto.decodificar(execucao.eventosBrutos)

        val alinhador = AlinhadorModoEspera(gerarNotas(hanon1, fase3.trecho, fase3.maos), RESSINCRONIA)
        reproduzir(gravacao).forEach { alinhador.receber(it) }
        assertEquals(execucao.resumo, resumir(alinhador.resultado(), fase3))
    }

    @Test
    fun `a execucao interrompida no meio nao conta, resume so o que foi tocado e guarda os eventos`() = rodar {
        val fase3 = progressao.fase(3)
        val notas = gerarNotas(hanon1, fase3.trecho, fase3.maos)
        val (recebidos, _) = receberComoOApp(blocosDoPiano(PerformanceSynth().tocar(notas, NotasErradas(setOf(4)))))
        val gravador = GravadorMidi(inicioNs = 4_000_000_000)
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
        // O piano desconecta no meio da 2ª repetição.
        for (recebido in recebidos.take(recebidos.size / 3)) gravador.receber(recebido).forEach { alinhador.receber(it) }
        assertFalse(alinhador.terminou)
        val ateAgora = checkNotNull(alinhador.resultadoAteAgora())

        val aprovada = tocarESalvar(fase3)
        val salva = repositorio.salvarInterrompidaDoModoEspera(
            exercicio = hanon1.id,
            fase = fase3,
            inicioEpochMs = 1_765_500_000_000,
            resultadoAteAgora = ateAgora,
            gravacao = gravador.concluir(),
            versaoDoApp = "build-42",
            aparelhoMidi = "Digital Piano",
            motivo = MotivoDeNaoContar.PIANO_DESCONECTADO,
        )
        assertEquals(NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO), salva.situacao)
        assertFalse(salva.concluiuAFase)
        assertEquals(ateAgora.notas.size, salva.resumo.notas)
        assertTrue(salva.resumo.notas in 9 until notas.size, "só as notas tocadas: ${salva.resumo.notas}")
        assertEquals(setOf(1, 2), salva.resumo.acertoPrimeiraPorGrupo.keys)
        assertEquals(1, salva.resumo.notasErradas)

        // Os eventos brutos guardados reproduzem o mesmo resumo parcial.
        val reproduzido = AlinhadorModoEspera(notas, RESSINCRONIA)
        reproduzir(FormatoMidiBruto.decodificar(checkNotNull(repositorio.eventosBrutos(salva.id)))).forEach { reproduzido.receber(it) }
        assertEquals(salva.resumo, resumir(checkNotNull(reproduzido.resultadoAteAgora()), fase3))

        // Não conta: a aprovada de antes continua sendo a 1 de 3.
        val situacao = repositorio.progressoDoMundo("hanon-01", progressao).situacoes.getValue(3)
        assertEquals(1, situacao.aprovadasSeguidas)
        assertEquals(listOf(aprovada.situacao, salva.situacao), repositorio.historico("hanon-01", 3).map { it.situacao })
    }

    @Test
    fun `salvar, historico da fase e eventos brutos`() = rodar {
        val fase1 = progressao.fase(1)
        val primeira = tocar(fase1, inicioEpochMs = 1_000)
        val daFase2 = tocar(progressao.fase(2), inicioEpochMs = 2_000)
        val segunda = tocar(fase1, doisErros, inicioEpochMs = 500) // relógio de parede voltou

        val idPrimeira = repositorio.salvar(primeira)
        repositorio.salvar(daFase2)
        val idSegunda = repositorio.salvar(segunda)
        assertTrue(idSegunda > idPrimeira)

        val historico = repositorio.historico("hanon-01", 1)
        assertEquals(listOf(primeira.salva(idPrimeira), segunda.salva(idSegunda)), historico, "na ordem em que foram salvas")
        assertEquals(listOf<SituacaoDaExecucao>(Aprovada, Reprovada), historico.map { it.situacao })
        assertEquals(listOf(1_000L, 500), historico.map { it.inicioEpochMs })
        assertEquals(emptyList(), repositorio.historico("hanon-02", 1))

        assertContentEquals(segunda.eventosBrutos, repositorio.eventosBrutos(idSegunda))
        assertNull(repositorio.eventosBrutos(999))
    }

    @Test
    fun `fase atual do mundo vem das execucoes salvas`() = rodar {
        assertEquals(1, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)

        val fase1 = progressao.fase(1)
        tocarESalvar(fase1)
        tocarESalvar(fase1, doisErros) // reprovada: zera a contagem
        tocarESalvar(fase1)
        tocarESalvar(fase1, perderUmBloco = true) // não conta: não zera nem soma
        val segunda = tocarESalvar(fase1)
        assertEquals(Aprovada, segunda.situacao)
        assertFalse(segunda.concluiuAFase)
        val quase = repositorio.progressoDoMundo("hanon-01", progressao)
        assertEquals(1, quase.faseAtual.numero)
        assertEquals(2, quase.situacoes.getValue(1).aprovadasSeguidas)

        val terceira = tocarESalvar(fase1, pianoDesconectou = false)
        assertTrue(terceira.concluiuAFase, "a 3ª aprovada seguida conclui a fase")
        assertEquals(terceira, repositorio.historico("hanon-01", 1).last())
        assertEquals(2, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)
        assertEquals(1, repositorio.progressoDoMundo("hanon-02", progressao).faseAtual.numero, "outro mundo não muda")

        // De volta à fase 1 para consolidar: mais três aprovadas não marcam de novo.
        repeat(3) { assertFalse(tocarESalvar(fase1).concluiuAFase) }
    }

    @Test
    fun `tres reprovadas seguidas, com uma que nao conta no meio`() = rodar {
        val fase1 = progressao.fase(1)
        tocarESalvar(fase1, doisErros)
        tocarESalvar(fase1, pianoDesconectou = true)
        tocarESalvar(fase1, doisErros)
        tocarESalvar(fase1, doisErros)
        val situacao = repositorio.progressoDoMundo("hanon-01", progressao).situacoes.getValue(1)
        assertEquals(3, situacao.reprovadasSeguidas)
        assertEquals(0, situacao.aprovadasSeguidas)
    }

    @Test
    fun `mudar execucoes seguidas no progression json nao tira uma fase concluida`() = rodar {
        val fase1 = progressao.fase(1)
        repeat(3) { tocarESalvar(fase1) }
        assertEquals(2, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)

        // O progression.json passa a pedir 4 seguidas: quem concluiu com 3 continua na fase 2.
        val pedeQuatro = repositorio.progressoDoMundo("hanon-01", progressaoPedindo(4))
        assertEquals(2, pedeQuatro.faseAtual.numero)
        assertTrue(pedeQuatro.situacoes.getValue(1).concluida)
    }

    @Test
    fun `mudar execucoes seguidas no progression json nao conclui uma fase retroativamente`() = rodar {
        val fase1 = progressao.fase(1)
        repeat(2) { tocarESalvar(fase1) }

        // O progression.json passa a pedir 2 seguidas: as duas aprovadas, salvas com a regra de 3, não concluem.
        val pedeDuas = progressaoPedindo(2)
        assertEquals(1, repositorio.progressoDoMundo("hanon-01", pedeDuas).faseAtual.numero)
        assertFalse(repositorio.progressoDoMundo("hanon-01", pedeDuas).situacoes.getValue(1).concluida)

        // A próxima aprovada, salva com a regra nova, conclui.
        assertTrue(tocarESalvar(pedeDuas.fase(1)).concluiuAFase)
        assertEquals(2, repositorio.progressoDoMundo("hanon-01", pedeDuas).faseAtual.numero)
    }

    @Test
    fun `execucoes comparam os eventos brutos pelo conteudo`() {
        val execucao = tocar(progressao.fase(1))
        assertEquals(execucao, execucao.copy(eventosBrutos = execucao.eventosBrutos.copyOf()))
        assertEquals(execucao.hashCode(), execucao.copy(eventosBrutos = execucao.eventosBrutos.copyOf()).hashCode())
        assertNotEquals(execucao, execucao.copy(eventosBrutos = execucao.eventosBrutos + 0))
    }
}
