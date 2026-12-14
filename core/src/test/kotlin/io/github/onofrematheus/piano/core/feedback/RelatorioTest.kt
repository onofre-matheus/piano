package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera
import io.github.onofrematheus.piano.core.alinhamento.Ressincronia
import io.github.onofrematheus.piano.core.execucao.ExecucaoSalva
import io.github.onofrematheus.piano.core.execucao.RepositorioEmMemoria
import io.github.onofrematheus.piano.core.execucao.progressoDoMundo
import io.github.onofrematheus.piano.core.execucao.rodar
import io.github.onofrematheus.piano.core.execucao.salvarDoModoEspera
import io.github.onofrematheus.piano.core.exercicios.gerarNotas
import io.github.onofrematheus.piano.core.exercicios.lerExercicio
import io.github.onofrematheus.piano.core.gravacao.GravadorMidi
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.progressao.SituacaoDaExecucao
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import io.github.onofrematheus.piano.core.teste.PerformanceSynth
import io.github.onofrematheus.piano.core.teste.Perturbacao
import io.github.onofrematheus.piano.core.teste.Perturbacao.DedoFraco
import io.github.onofrematheus.piano.core.teste.Perturbacao.MaosDesencontradas
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotaExtra
import io.github.onofrematheus.piano.core.teste.Perturbacao.NotasErradas
import io.github.onofrematheus.piano.core.teste.RESSINCRONIA
import io.github.onofrematheus.piano.core.teste.blocosDoPiano
import io.github.onofrematheus.piano.core.teste.receberComoOApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O relatório depois de cada execução, com execuções do [PerformanceSynth] salvas como o app salva. */
class RelatorioTest {

    private val hanon1 = lerExercicio(Recursos.lerTexto(Recursos.HANON_01))
    private val progressao = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO))
    private val textos = lerTextosDeFeedback(Recursos.lerTexto(Recursos.FEEDBACK))
    private val repositorio = RepositorioEmMemoria()

    private val semCompensar = "Não tente compensar apertando; o som igual vem da mão solta e do peso do braço."
    private val dicaDeNotas =
        "Antes de tocar de novo, leia o trecho no livro dizendo o nome e o dedo de cada nota. Depois toque bem devagar, uma nota de cada vez."
    private val dicaDaSincronia = "As mãos estão chegando uma depois da outra. Toque as duas juntas, mesmo que fique mais devagar."
    private val dicaDoPedal = "Você usou o pedal. O Hanon é tocado sem pedal: deixe o pé fora dele."
    private val consolidarUmaMao = "Vamos consolidar: tire a mão do teclado, solte o braço e respire. Depois leia o trecho no livro " +
        "dizendo o nome de cada nota e toque bem devagar: o app espera."
    private val volumeIgualDaDireita = "Volume de cada dedo da mão direita, em % da média da mão (não conta para aprovar): dedo 1 100%, dedo 2 100%, dedo 3 100%, dedo 4 100% e dedo 5 100%."

    /** Toca a fase [numero] como o app, salva e devolve a execução salva e o relatório dela. */
    private fun tocar(
        numero: Int,
        vararg perturbacoes: Perturbacao,
        perderUmBloco: Boolean = false,
        usouOPedal: Boolean = false,
    ): Pair<ExecucaoSalva, Relatorio?> = rodar {
        val fase = progressao.fase(numero)
        val notas = gerarNotas(hanon1, fase.trecho, fase.maos)
        val (recebidos, _) = receberComoOApp(blocosDoPiano(PerformanceSynth().tocar(notas, *perturbacoes)))
        val gravador = GravadorMidi(inicioNs = 4_000_000_000)
        val alinhador = AlinhadorModoEspera(notas, RESSINCRONIA)
        recebidos.filterIndexed { i, _ -> !(perderUmBloco && i == 10) }
            .forEach { recebido -> gravador.receber(recebido).forEach { alinhador.receber(it) } }
        val salva = repositorio.salvarDoModoEspera(
            hanon1.id, fase, 1_765_500_000_000, alinhador.resultado(), gravador.concluir(), "build-42", "Digital Piano",
            pianoDesconectou = false,
        )
        val depois = repositorio.progressoDoMundo(hanon1.id, progressao).situacoes.getValue(numero)
        val relatorio = if (salva.situacao is SituacaoDaExecucao.NaoConta) {
            null
        } else {
            textos.relatorioDoModoEspera(fase, progressao, salva, depois, usouOPedal)
        }
        salva to relatorio
    }

    private fun relatorio(numero: Int, vararg perturbacoes: Perturbacao, usouOPedal: Boolean = false): Relatorio =
        checkNotNull(tocar(numero, *perturbacoes, usouOPedal = usouOPedal).second)

    @Test
    fun `tecla errada antes da primeira nota certa nao aparece no relatorio`() {
        val antes = relatorio(1, NotasErradas(setOf(0)))
        assertEquals(listOf("32 de 32 notas certas de primeira."), antes.resumo)
    }

    @Test
    fun `aprovada sem erro, 1 de 3`() {
        assertEquals(
            Relatorio(
                fase = "Fase 1 · Reconhecimento",
                titulo = "Aprovada",
                resumo = listOf("32 de 32 notas certas de primeira."),
                dicaPrincipal = null,
                outrasDicas = emptyList(),
                volume = listOf(volumeIgualDaDireita, semCompensar),
                comentarios = emptyList(),
                progresso = listOf("Aprovadas seguidas: 1 de 3"),
                proximaFase = null,
            ),
            relatorio(1),
        )
    }

    @Test
    fun `aprovada com um erro diz onde errou e continua aprovada`() {
        val umErro = relatorio(1, NotasErradas(setOf(12)))
        assertEquals("Aprovada", umErro.titulo)
        assertEquals(listOf("31 de 32 notas certas de primeira.", "Onde errou: na 2ª repetição."), umErro.resumo)
        assertNull(umErro.dicaPrincipal, "aprovada: sem dica de notas")
    }

    @Test
    fun `erra e segue - o re no lugar do mi e uma nota so, na 1a repeticao`() {
        // Dó, ré no lugar do mi, e segue lendo: o app acompanha, sem esperar o mi.
        val (salva, relatorio) = tocar(1, Perturbacao.ErraESegue(setOf(1), desvioSemitons = -2))
        assertEquals("Aprovada", checkNotNull(relatorio).titulo)
        assertEquals(listOf("31 de 32 notas certas de primeira.", "Onde errou: na 1ª repetição."), relatorio.resumo)
        assertEquals(31, salva.resumo.acertadasNaPrimeira)
        assertEquals(listOf(Ressincronia(grupo = 1, passo = 2, passosPerdidos = 1, notasPerdidas = 1)), salva.resumo.ressincronias)

        // Nas mãos juntas, o mesmo nas duas mãos: 2 das 64 notas.
        val (juntas, relatorioDasJuntas) = tocar(3, Perturbacao.ErraESegue(setOf(2, 3), desvioSemitons = -2))
        assertEquals(listOf("62 de 64 notas certas de primeira.", "Onde errou: na 1ª repetição."), checkNotNull(relatorioDasJuntas).resumo)
        assertEquals(listOf(Ressincronia(grupo = 1, passo = 2, passosPerdidos = 1, notasPerdidas = 2)), juntas.resumo.ressincronias)
    }

    @Test
    fun `nao aprovada por uma nota so diz isso, quanto aprova, e a dica principal e ler o trecho no livro`() {
        val porUma = relatorio(1, NotasErradas(setOf(3, 20)))
        assertEquals("Não aprovada por uma nota", porUma.titulo)
        assertEquals(
            listOf("30 de 32 notas certas de primeira.", "Para aprovar: 31 de 32.", "Onde errou: na 1ª e na 3ª repetição."),
            porUma.resumo,
        )
        assertEquals(dicaDeNotas, porUma.dicaPrincipal)
        assertEquals(listOf("Aprovadas seguidas: 0 de 3"), porUma.progresso)
        assertTrue(porUma.volume.isEmpty(), "o volume só aparece na aprovada")

        val porTres = relatorio(1, NotasErradas(setOf(1, 9, 18)))
        assertEquals("Não aprovada", porTres.titulo, "29 de 32: com mais uma, 30 de 32 ainda não aprova")
        assertEquals("Onde errou: na 1ª, na 2ª e na 3ª repetição.", porTres.resumo[2])

        val emTodas = relatorio(1, NotasErradas(setOf(1, 9, 18, 27)))
        assertEquals(
            listOf("28 de 32 notas certas de primeira.", "Para aprovar: 31 de 32.", "Onde errou: em todas as repetições."),
            emTodas.resumo,
        )
    }

    @Test
    fun `a terceira aprovada seguida conclui a fase e diz a proxima`() {
        relatorio(1)
        assertEquals(listOf("Aprovadas seguidas: 2 de 3"), relatorio(1).progresso)
        val terceira = relatorio(1)
        assertEquals(listOf("Fase 1 concluída. Próxima: Fase 2 · Espelho."), terceira.progresso)
        assertEquals(2, terceira.proximaFase)

        // De volta à fase 1: revisão, sem contagem e sem próxima fase.
        val revisao = relatorio(1)
        assertEquals(listOf("Revisão: esta fase já está concluída."), revisao.progresso)
        assertNull(revisao.proximaFase)
    }

    @Test
    fun `concluir a ultima fase que existe diz que todas estao concluidas`() {
        relatorio(3)
        relatorio(3)
        val ultima = relatorio(3)
        assertEquals(
            listOf("Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta."),
            ultima.progresso,
        )
        assertNull(ultima.proximaFase, "não há fase 4")
    }

    @Test
    fun `tres reprovadas seguidas sugerem consolidar no lugar da dica de notas, sem contar a que nao conta`() {
        val erros = NotasErradas(setOf(1, 9, 18))
        assertEquals(dicaDeNotas, relatorio(1, erros).dicaPrincipal)
        assertNull(tocar(1, perderUmBloco = true).second, "a que não conta não tem relatório")
        assertEquals(dicaDeNotas, relatorio(1, erros).dicaPrincipal)
        val terceira = relatorio(1, erros)
        assertEquals(consolidarUmaMao, terceira.dicaPrincipal)
        assertTrue(terceira.outrasDicas.isEmpty(), "a dica de notas não aparece junto")
        assertEquals(consolidarUmaMao, relatorio(1, erros).dicaPrincipal)
        assertNull(relatorio(1).dicaPrincipal, "a aprovada zera")
        assertEquals(dicaDeNotas, relatorio(1, erros).dicaPrincipal)
    }

    @Test
    fun `consolidando, a sincronia e o pedal vao para Tambem, e o volume nao aparece`() {
        val erros = NotasErradas(setOf(1, 17, 34, 51, 60))
        repeat(2) { relatorio(3, erros) }
        val terceira = relatorio(3, erros, MaosDesencontradas(atrasoMs = 200), usouOPedal = true)
        assertTrue(terceira.dicaPrincipal!!.startsWith("Vamos consolidar: solte as mãos e respire."), terceira.dicaPrincipal)
        assertEquals(listOf(dicaDaSincronia, dicaDoPedal), terceira.outrasDicas)
        assertTrue(terceira.volume.isEmpty())
    }

    @Test
    fun `nas maos juntas, consolidar com a mao que mais errou`() {
        val fase3 = progressao.fase(3)
        val notas = gerarNotas(hanon1, fase3.trecho, fase3.maos)
        val daDireita = notas.indices.filter { notas[it].mao == Mao.DIREITA }
        // 59 de 64: nem com mais uma nota aprovaria.
        val erros = NotasErradas(setOf(daDireita[1], daDireita[5], daDireita[9], daDireita[17], daDireita[25]))
        repeat(2) { relatorio(3, erros) }
        val terceira = relatorio(3, erros)
        assertEquals("Não aprovada", terceira.titulo)
        assertEquals(
            "Vamos consolidar: solte as mãos e respire. Antes de tocar em De novo, toque o trecho uma vez só com a mão direita, " +
                "bem devagar, por conta própria. Depois volte às duas.",
            terceira.dicaPrincipal,
        )
    }

    @Test
    fun `nas maos juntas, com o mesmo acerto nas duas maos, consolidar com a esquerda`() {
        val fase3 = progressao.fase(3)
        val notas = gerarNotas(hanon1, fase3.trecho, fase3.maos)
        val daDireita = notas.indices.filter { notas[it].mao == Mao.DIREITA }
        val daEsquerda = notas.indices.filter { notas[it].mao == Mao.ESQUERDA }
        val erros = NotasErradas(setOf(daDireita[3], daDireita[19], daEsquerda[11], daEsquerda[27]))
        repeat(2) { relatorio(3, erros) }
        assertEquals(
            "Vamos consolidar: solte as mãos e respire. Antes de tocar em De novo, toque o trecho uma vez só com a mão esquerda, " +
                "bem devagar, por conta própria. Depois volte às duas.",
            relatorio(3, erros).dicaPrincipal,
        )
    }

    @Test
    fun `na revisao de uma fase concluida nao se sugere consolidar`() {
        repeat(3) { relatorio(1) }
        val erros = NotasErradas(setOf(1, 9, 18))
        repeat(3) { assertEquals(dicaDeNotas, relatorio(1, erros).dicaPrincipal) }
    }

    @Test
    fun `maos desencontradas na fase 3 dao a dica da sincronia`() {
        val desencontradas = relatorio(3, MaosDesencontradas(atrasoMs = 200))
        assertEquals("Aprovada", desencontradas.titulo)
        assertEquals(
            "As mãos estão chegando uma depois da outra. Toque as duas juntas, mesmo que fique mais devagar.",
            desencontradas.dicaPrincipal,
        )
        assertNull(relatorio(3, MaosDesencontradas(atrasoMs = 40)).dicaPrincipal, "juntas o bastante: sem dica")
    }

    @Test
    fun `pedal vira dica, e as dicas seguem a prioridade notas, sincronia, pedal`() {
        assertEquals(dicaDoPedal, relatorio(1, usouOPedal = true).dicaPrincipal)

        val tudo = relatorio(3, NotasErradas(setOf(1, 17, 34, 51)), MaosDesencontradas(atrasoMs = 200), usouOPedal = true)
        // Nas mãos juntas, a dica de notas é a das duas mãos.
        assertEquals(
            "As duas mãos tocam as mesmas notas. Toque de novo bem devagar, dizendo o nome de cada nota em voz alta, e só siga " +
                "quando as duas tiverem tocado.",
            tudo.dicaPrincipal,
        )
        assertEquals(listOf(dicaDaSincronia, dicaDoPedal), tudo.outrasDicas)
    }

    @Test
    fun `o volume de cada dedo em porcentagem da media da mao, arredondado de 5 em 5, sem achado`() {
        val fraco = relatorio(1, DedoFraco(Mao.DIREITA, dedo = 4, fator = 0.75))
        // Dedo 4 com 60 e os outros com 80: a média dos dedos é 76; 60/76 = 78,9% e 80/76 = 105,3%.
        assertEquals(
            listOf(
                "Volume de cada dedo da mão direita, em % da média da mão (não conta para aprovar): " +
                    "dedo 1 105%, dedo 2 105%, dedo 3 105%, dedo 4 80% e dedo 5 105%.",
                semCompensar,
            ),
            fraco.volume,
        )
        assertNull(fraco.dicaPrincipal, "o volume só informa")

        val juntas = relatorio(3).volume
        assertEquals(3, juntas.size)
        assertEquals(volumeIgualDaDireita, juntas[0])
        assertTrue(juntas[1].startsWith("Volume de cada dedo da mão esquerda, em % da média da mão (não conta para aprovar): dedo 1 100%"))
    }

    @Test
    fun `repeticoes viram comentario, nao erro`() {
        val repetiu = relatorio(1, NotaExtra(depoisDoIndice = 0, tecla = 60))
        assertEquals("Aprovada", repetiu.titulo)
        assertEquals("32 de 32 notas certas de primeira.", repetiu.resumo.single())
        assertEquals(
            listOf("Algumas notas foram tocadas de novo depois de certas. Não precisa: siga em frente mesmo que a nota saia fraca."),
            repetiu.comentarios,
        )
    }

    @Test
    fun `a execucao que nao conta nao tem relatorio`() {
        val (salva, _) = tocar(1, perderUmBloco = true)
        val depois = rodar { repositorio.progressoDoMundo(hanon1.id, progressao).situacoes.getValue(1) }
        assertFailsWith<IllegalArgumentException> {
            textos.relatorioDoModoEspera(progressao.fase(1), progressao, salva, depois, usouOPedal = false)
        }
        assertEquals(
            "Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem contra: " +
                "você continua com 0 de 3 aprovadas seguidas. Quando quiser, toque em Começar de novo.",
            textos.textoDeEventosPerdidos(depois),
        )
    }
}
