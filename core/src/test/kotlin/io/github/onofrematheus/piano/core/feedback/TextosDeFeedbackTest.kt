package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TextosDeFeedbackTest {

    private val json = Recursos.lerTexto(Recursos.FEEDBACK)
    private val textos = lerTextosDeFeedback(json)

    private fun trocar(de: String, por: String): String {
        assertTrue(de in json, "o trecho \"$de\" não está no feedback_pt.json")
        return json.replace(de, por)
    }

    private fun erroAoLer(texto: String): String =
        assertFailsWith<DadosInvalidosException> { lerTextosDeFeedback(texto) }.message.orEmpty()

    @Test
    fun `o feedback_pt json tem cada texto que o codigo usa, com os marcadores que o codigo preenche`() {
        // A leitura já recusa texto faltando e marcador sobrando ou faltando; aqui, o arquivo real.
        for (texto in Texto.entries) {
            val bruto = textos.bruto(texto)
            for (marcador in texto.marcadores) assertTrue("{$marcador}" in bruto, "${texto.chave} sem {$marcador}")
            val valores = texto.marcadores.map { it to "<$it>" }.toTypedArray()
            val pronto = textos.formatar(texto, *valores)
            assertTrue('{' !in pronto && '}' !in pronto, "${texto.chave} ficou com marcador: $pronto")
        }
    }

    @Test
    fun `os textos do professor estao como ele escreveu`() {
        assertEquals("É o mi, dedo 2.", textos.formatar(Texto.E_A_NOTA, "nota" to "mi", "dedo" to 2))
        assertEquals(
            "Devagar, sem pressa. Dedos perto das teclas, punho e ombros soltos. Depois de tocar, deixe a tecla subir; " +
                "não precisa apertar o fundo.",
            textos.formatar(Texto.CONTRA_TENSAO),
        )
        assertEquals("Comece quando quiser, pelo dó.", textos.formatar(Texto.COMECE, "nota" to "dó"))
        assertEquals(
            "Não tente compensar apertando; o som igual vem da mão solta e do peso do braço.",
            textos.formatar(Texto.FORCA_SEM_COMPENSAR),
        )
        assertEquals(
            "Você usou o pedal. O Hanon é tocado sem pedal: deixe o pé fora dele.",
            textos.formatar(Texto.DICA_PEDAL),
        )
        assertEquals(
            "As mãos estão chegando uma depois da outra. Toque as duas juntas, mesmo que fique mais devagar.",
            textos.formatar(Texto.DICA_SINCRONIA),
        )
        assertEquals(
            "Vamos consolidar: solte as mãos e respire. Antes de tocar em De novo, toque o trecho uma vez só com a mão esquerda, " +
                "bem devagar, por conta própria. Depois volte às duas.",
            textos.formatar(Texto.CONSOLIDAR_MAOS_JUNTAS, "mao" to "esquerda"),
        )
        assertEquals(
            "O piano desconectou na 3ª repetição. Esta execução não conta, nem a favor nem contra. " +
                "Quando ele voltar, toque em Começar de novo.",
            textos.formatar(Texto.PIANO_DESCONECTOU, "repeticao" to 3),
        )
        assertEquals(
            "Parte do que você tocou não chegou ao app (não foi erro seu). Esta execução não conta, nem a favor nem " +
                "contra: você continua com 1 de 3 aprovadas seguidas. Quando quiser, toque em Começar de novo.",
            textos.formatar(Texto.EVENTOS_PERDIDOS, "aprovadas" to 1, "exigidas" to 3),
        )
        assertEquals(
            "A execução passou de 10 minutos e foi encerrada. Faça uma pausa; quando quiser, toque em Começar.",
            textos.formatar(Texto.TEMPO_ESGOTADO, "minutos" to 10),
        )
        assertEquals("Aprovadas seguidas: 1 de 3", textos.formatar(Texto.APROVADAS_SEGUIDAS, "aprovadas" to 1, "exigidas" to 3))
        assertEquals(
            "Fases 1 a 3 concluídas. As próximas fases chegam numa versão futura; até lá, uma revisão curta por dia basta.",
            textos.formatar(Texto.TODAS_CONCLUIDAS, "ultima" to 3),
        )
        assertEquals("Sem metrônomo: o app espera cada nota.", textos.formatar(Texto.SEM_METRONOMO))
    }

    @Test
    fun `nenhum texto repete o conselho do Hanon de levantar bem os dedos`() {
        for (texto in Texto.entries) {
            val bruto = textos.bruto(texto).lowercase()
            assertTrue("levant" !in bruto, "${texto.chave}: $bruto")
        }
    }

    @Test
    fun `formatar exige exatamente os marcadores do texto`() {
        assertFailsWith<IllegalArgumentException> { textos.formatar(Texto.E_A_NOTA, "nota" to "mi") }
        assertFailsWith<IllegalArgumentException> { textos.formatar(Texto.E_A_NOTA, "nota" to "mi", "dedo" to 2, "mao" to "x") }
        assertFailsWith<IllegalArgumentException> { textos.formatar(Texto.E_A_NOTA, "nota" to "mi", "nota" to "fá") }
    }

    @Test
    fun `texto faltando, desconhecido ou vazio e recusado`() {
        assertEquals(
            "feedback_pt.json inválido: faltam os textos [tocando.pulou]",
            erroAoLer(trocar("\"pulou\": \"Pulou o {nota}.\",", "")),
        )
        assertEquals(
            "feedback_pt.json inválido: textos que o app não usa (nome trocado?): [tocando.pulo]",
            erroAoLer(trocar("\"pulou\":", "\"pulou\": \"Pulou o {nota}.\", \"pulo\":")),
        )
        assertEquals(
            "feedback_pt.json inválido: tocando.pulou: texto vazio",
            erroAoLer(trocar("\"pulou\": \"Pulou o {nota}.\"", "\"pulou\": \" \"")),
        )
        assertTrue(erroAoLer("{ \"notas\": [").startsWith("feedback_pt.json inválido: JSON malformado"))
    }

    @Test
    fun `marcador que o codigo nao preenche, ou que o texto esquece, e recusado`() {
        assertEquals(
            "feedback_pt.json inválido: tocando.pulou: o app não preenche {dedo}; use só {nota}",
            erroAoLer(trocar("\"Pulou o {nota}.\"", "\"Pulou o {nota}, dedo {dedo}.\"")),
        )
        assertEquals(
            "feedback_pt.json inválido: tocando.pulou: o texto precisa usar {nota}",
            erroAoLer(trocar("\"Pulou o {nota}.\"", "\"Pulou uma nota.\"")),
        )
        assertEquals(
            "feedback_pt.json inválido: preparacao.sem_metronomo: o app não preenche {bpm}; use só texto sem marcadores",
            erroAoLer(trocar("\"Sem metrônomo: o app espera cada nota.\"", "\"Sem metrônomo ({bpm}).\"")),
        )
    }

    @Test
    fun `nomes das notas em solfejo, com a grafia das teclas pretas do professor`() {
        val nomes = (60..71).map { textos.nomeDaNota(it) }
        assertEquals(listOf("dó", "dó♯", "ré", "mi♭", "mi", "fá", "fá♯", "sol", "sol♯", "lá", "si♭", "si"), nomes)
        assertEquals("dó", textos.nomeDaNota(36)) // qualquer oitava
        assertFailsWith<IllegalArgumentException> { textos.nomeDaNota(128) }
    }

    @Test
    fun `tecla preta nomeada em relacao a nota esperada`() {
        val do4 = 60
        val re4 = 62
        val mi4 = 64
        val si4 = 71
        assertEquals("mi♭", textos.nomeDaTecla(tocada = 63, esperada = mi4)) // esperado mi, tocou ré♯
        assertEquals("ré♯", textos.nomeDaTecla(tocada = 63, esperada = re4)) // meio tom acima do ré
        assertEquals("ré♭", textos.nomeDaTecla(tocada = 61, esperada = re4))
        assertEquals("dó♯", textos.nomeDaTecla(tocada = 61, esperada = do4))
        assertEquals("si♭", textos.nomeDaTecla(tocada = 70, esperada = si4))
        assertEquals("lá♯", textos.nomeDaTecla(tocada = 70, esperada = 69))
        // Em outra oitava, a mesma regra.
        assertEquals("mi♭", textos.nomeDaTecla(tocada = 51, esperada = mi4))
        // Longe da esperada: a grafia de sempre.
        assertEquals("fá♯", textos.nomeDaTecla(tocada = 66, esperada = do4))
        assertEquals("sol♯", textos.nomeDaTecla(tocada = 68, esperada = mi4))
        // Teclas brancas: sempre o nome delas.
        assertEquals("fá", textos.nomeDaTecla(tocada = 65, esperada = mi4))
        assertEquals("dó", textos.nomeDaTecla(tocada = 72, esperada = si4))
    }
}
