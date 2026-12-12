package io.github.onofrematheus.piano.core.execucao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.gravacao.FormatoMidiBruto
import io.github.onofrematheus.piano.core.gravacao.GravadorMidi
import io.github.onofrematheus.piano.core.gravacao.reproduzir
import io.github.onofrematheus.piano.core.model.Fase
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.blocosDoPiano
import io.github.onofrematheus.piano.core.teste.receberComoOApp
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Montar uma execução a partir do alinhador e da gravação, salvar e saber a fase atual do mundo. */
class ExecucaoTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))
    private val repositorio = RepositorioEmMemoria()

    /** Toca a [fase] como o app faria: blocos brutos, gravador, alinhador ao vivo; devolve a execução montada. */
    private fun tocar(fase: Fase, vararg perturbacoes: Perturbacao, inicioEpochMs: Long = 1_765_500_000_000): Execucao {
        val notas = gerarNotas(hanon1, fase.trecho, fase.maos)
        val (recebidos, _) = receberComoOApp(blocosDoPiano(PerformanceSynth().tocar(notas, *perturbacoes)))
        val gravador = GravadorMidi(inicioNs = 4_000_000_000)
        val alinhador = AlinhadorModoEspera(notas)
        recebidos.forEach { recebido -> gravador.receber(recebido).forEach { alinhador.receber(it) } }
        return execucaoDoModoEspera(
            exercicio = hanon1.id,
            fase = fase,
            inicioEpochMs = inicioEpochMs,
            resultado = alinhador.resultado(),
            gravacao = gravador.concluir(),
            versaoDoApp = "build-42",
            aparelhoMidi = "Digital Piano",
        )
    }

    @Test
    fun `execucao montada aprova pela regra da fase e guarda as versoes`() {
        val fase1 = progressao.fase(1)
        val umErro = tocar(fase1, NotasErradas(setOf(3)))
        assertTrue(umErro.aprovada, "31 de 32 é 96,9%: aprovada com o mínimo de 95%")
        assertEquals(31.0 / 32, umErro.acertoPrimeira)
        assertEquals(MetadadosDaExecucao("build-42", "Digital Piano", FormatoMidiBruto.VERSAO, AlinhadorModoEspera.VERSAO_DAS_REGRAS, 0), umErro.metadados)
        assertEquals("hanon-01", umErro.exercicio)
        assertEquals(1, umErro.fase)

        val doisErros = tocar(fase1, NotasErradas(setOf(3, 20)))
        assertFalse(doisErros.aprovada, "30 de 32 é 93,75%")
    }

    @Test
    fun `os eventos brutos salvos reproduzem a execucao e dao o mesmo resumo`() {
        val fase3 = progressao.fase(3)
        val execucao = tocar(fase3, NotasErradas(setOf(10)))
        val gravacao = FormatoMidiBruto.decodificar(execucao.eventosBrutos)

        val alinhador = AlinhadorModoEspera(gerarNotas(hanon1, fase3.trecho, fase3.maos))
        reproduzir(gravacao).forEach { alinhador.receber(it) }
        assertEquals(execucao.resumo, resumir(alinhador.resultado(), fase3))
    }

    @Test
    fun `salvar, historico da fase e eventos brutos`() = rodar {
        val fase1 = progressao.fase(1)
        val primeira = tocar(fase1, inicioEpochMs = 1_000)
        val daFase2 = tocar(progressao.fase(2), inicioEpochMs = 2_000)
        val segunda = tocar(fase1, NotasErradas(setOf(1, 2)), inicioEpochMs = 500) // relógio de parede voltou

        val idPrimeira = repositorio.salvar(primeira)
        repositorio.salvar(daFase2)
        val idSegunda = repositorio.salvar(segunda)
        assertTrue(idSegunda > idPrimeira)

        val historico = repositorio.historico("hanon-01", 1)
        assertEquals(listOf(idPrimeira, idSegunda), historico.map { it.id }, "na ordem em que foram salvas")
        assertEquals(listOf(true, false), historico.map { it.aprovada })
        assertEquals(listOf(1_000L, 500), historico.map { it.inicioEpochMs })
        assertEquals(primeira.resumo, historico.first().resumo)
        assertEquals(primeira.metadados, historico.first().metadados)
        assertEquals(emptyList(), repositorio.historico("hanon-02", 1))

        assertContentEquals(segunda.eventosBrutos, repositorio.eventosBrutos(idSegunda))
        assertNull(repositorio.eventosBrutos(999))
    }

    @Test
    fun `fase atual do mundo vem das execucoes salvas`() = rodar {
        assertEquals(1, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)

        val fase1 = progressao.fase(1)
        repositorio.salvar(tocar(fase1))
        repositorio.salvar(tocar(fase1, NotasErradas(setOf(1, 2)))) // reprovada: zera a contagem
        repeat(2) { repositorio.salvar(tocar(fase1)) }
        val quase = repositorio.progressoDoMundo("hanon-01", progressao)
        assertEquals(1, quase.faseAtual.numero)
        assertEquals(2, quase.situacoes.getValue(1).aprovadasSeguidas)

        repositorio.salvar(tocar(fase1))
        assertEquals(2, repositorio.progressoDoMundo("hanon-01", progressao).faseAtual.numero)
        assertEquals(1, repositorio.progressoDoMundo("hanon-02", progressao).faseAtual.numero, "outro mundo não muda")
    }

    @Test
    fun `execucoes comparam os eventos brutos pelo conteudo`() {
        val execucao = tocar(progressao.fase(1))
        assertEquals(execucao, execucao.copy(eventosBrutos = execucao.eventosBrutos.copyOf()))
        assertEquals(execucao.hashCode(), execucao.copy(eventosBrutos = execucao.eventosBrutos.copyOf()).hashCode())
        assertNotEquals(execucao, execucao.copy(eventosBrutos = execucao.eventosBrutos + 0))
    }
}
