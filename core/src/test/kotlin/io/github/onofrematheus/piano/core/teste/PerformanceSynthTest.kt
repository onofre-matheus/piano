package io.github.onofrematheus.piano.core.teste

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaDesligada
import io.github.onofrematheus.piano.core.midi.MidiEvent.NotaLigada
import io.github.onofrematheus.piano.core.midi.nomeCientifico
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.Trecho
import io.github.onofrematheus.piano.core.teste.PerformanceSynth.Companion.ESPACO_ENTRE_AS_MAOS_NS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PerformanceSynthTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val grupoMd = gerarNotas(hanon1, Trecho.PrimeiroGrupo(1), Maos.DIREITA)
    private val grupoJuntas = gerarNotas(hanon1, Trecho.PrimeiroGrupo(1), Maos.JUNTAS)
    private val synth = PerformanceSynth(bpm = 60.0, forca = 80, inicioNs = 0L)

    private fun List<MidiEvent>.ligadas() = filterIsInstance<NotaLigada>()
    private fun List<NotaLigada>.nomes() = map { nomeCientifico(it.nota) }
    private fun nomes(texto: String) = texto.split(" ")

    @Test
    fun `execucao perfeita, uma nota por batida, solta aos 90 por cento`() {
        val eventos = synth.tocar(grupoMd)

        assertEquals(nomes("C4 E4 F4 G4 A4 G4 F4 E4"), eventos.ligadas().nomes())
        assertEquals((0L until 8L).map { it * 1_000_000_000L }, eventos.ligadas().map { it.instanteNs })
        assertTrue(eventos.ligadas().all { it.velocidade == 80 })
        val desligadas = eventos.filterIsInstance<NotaDesligada>()
        assertEquals(eventos.ligadas().map { it.nota }, desligadas.map { it.nota })
        assertEquals(eventos.ligadas().map { it.instanteNs + 900_000_000L }, desligadas.map { it.instanteNs })
        assertEquals(eventos.sortedBy { it.instanteNs }, eventos)
    }

    @Test
    fun `o andamento muda o espaco entre as notas`() {
        val eventos = PerformanceSynth(bpm = 120.0, inicioNs = 0L).tocar(grupoMd)

        assertEquals((0L until 8L).map { it * 500_000_000L }, eventos.ligadas().map { it.instanteNs })
    }

    @Test
    fun `maos juntas, a direita um pouco antes, ou a esquerda com EsquerdaAntes`() {
        val normal = synth.tocar(grupoJuntas).ligadas()
        assertEquals(nomes("C4 C3 E4 E3"), normal.take(4).nomes())
        assertEquals(ESPACO_ENTRE_AS_MAOS_NS, normal[1].instanteNs - normal[0].instanteNs)

        val invertida = synth.tocar(grupoJuntas, Perturbacao.EsquerdaAntes).ligadas()
        assertEquals(nomes("C3 C4 E3 E4"), invertida.take(4).nomes())
    }

    @Test
    fun `oitava deslocada so na mao escolhida`() {
        val eventos = synth.tocar(grupoJuntas, Perturbacao.OitavaDeslocada(Mao.ESQUERDA, -2)).ligadas()

        assertEquals(nomes("C4 C1 E4 E1"), eventos.take(4).nomes())
    }

    @Test
    fun `dedo fraco toca com menos forca`() {
        val eventos = synth.tocar(grupoMd, Perturbacao.DedoFraco(Mao.DIREITA, dedo = 4, fator = 0.75)).ligadas()

        // Dedos 1 2 3 4 5 4 3 2.
        assertEquals(listOf(80, 80, 80, 60, 80, 60, 80, 80), eventos.map { it.velocidade })
    }

    @Test
    fun `nota errada e depois a certa, um quarto de batida mais tarde`() {
        val eventos = synth.tocar(grupoMd, Perturbacao.NotasErradas(setOf(2))).ligadas()

        assertEquals(nomes("C4 E4 F#4 F4 G4 A4 G4 F4 E4"), eventos.nomes())
        assertEquals(2_000_000_000L, eventos[2].instanteNs)
        assertEquals(2_250_000_000L, eventos[3].instanteNs)
    }

    @Test
    fun `erra e segue toca a errada no lugar da certa e continua, podendo pular as seguintes`() {
        // O cenário do aluno: dó, ré no lugar do mi, e segue.
        val eventos = synth.tocar(grupoMd, Perturbacao.ErraESegue(setOf(1), desvioSemitons = -2)).ligadas()
        assertEquals(nomes("C4 D4 F4 G4 A4 G4 F4 E4"), eventos.nomes())
        assertEquals(1_000_000_000L, eventos[1].instanteNs) // no tempo do mi

        val pulando = synth.tocar(grupoMd, Perturbacao.ErraESegue(setOf(1), desvioSemitons = -2, pulaAsSeguintes = 1)).ligadas()
        assertEquals(nomes("C4 D4 G4 A4 G4 F4 E4"), pulando.nomes())

        // Nas mãos juntas, só a nota escolhida (a da esquerda no passo do mi) erra.
        val juntas = synth.tocar(grupoJuntas, Perturbacao.ErraESegue(setOf(3))).ligadas()
        assertEquals(nomes("C4 C3 E4 F3 F4 F3"), juntas.take(6).nomes())
    }

    @Test
    fun `forca diferente so nas notas escolhidas`() {
        val eventos = synth.tocar(grupoMd, Perturbacao.ForcaDiferente(setOf(1, 6), forca = 110)).ligadas()

        assertEquals(listOf(80, 110, 80, 80, 80, 80, 110, 80), eventos.map { it.velocidade })
    }

    @Test
    fun `maos desencontradas atrasam a segunda mao nos passos escolhidos`() {
        val eventos = synth.tocar(grupoJuntas, Perturbacao.MaosDesencontradas(atrasoMs = 80, passos = setOf(1, 3))).ligadas()
        val diferencas = eventos.chunked(2).map { (primeira, segunda) -> segunda.instanteNs - primeira.instanteNs }

        assertEquals(List(8) { if (it == 1 || it == 3) 80_000_000L else ESPACO_ENTRE_AS_MAOS_NS }, diferencas)
        assertEquals(List(8) { "MD" to "ME" }, eventos.chunked(2).map { (a, b) -> nomeDaMao(a) to nomeDaMao(b) })

        // Sem passos, vale para todos; com EsquerdaAntes, quem atrasa é a direita.
        val todos = synth.tocar(grupoJuntas, Perturbacao.EsquerdaAntes, Perturbacao.MaosDesencontradas(atrasoMs = 120)).ligadas()
        assertEquals(List(8) { 120_000_000L }, todos.chunked(2).map { (a, b) -> b.instanteNs - a.instanteNs })
        assertEquals(nomes("C3 C4 E3 E4"), todos.take(4).nomes())
    }

    /** No grupo das mãos juntas, a MD está da oitava 4 para cima e a ME abaixo. */
    private fun nomeDaMao(nota: NotaLigada) = if (nota.nota >= 60) "MD" else "ME"

    @Test
    fun `nota extra logo depois da nota escolhida`() {
        val eventos = synth.tocar(grupoMd, Perturbacao.NotaExtra(depoisDoIndice = 0, tecla = 30)).ligadas()

        assertEquals(nomes("C4 F#1 E4"), eventos.take(3).nomes())
        assertEquals(1_000_000L, eventos[1].instanteNs)
    }
}
