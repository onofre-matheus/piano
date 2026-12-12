package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import io.github.onofrematheus.piano.core.model.LimitesDeSincronia
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.Metrica
import io.github.onofrematheus.piano.core.model.Modo
import io.github.onofrematheus.piano.core.model.RegraDeAprovacao
import io.github.onofrematheus.piano.core.model.Trecho
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ProgressaoTest {

    private val textoDaProgressao = Recursos.lerTexto(Recursos.PROGRESSAO)
    private val progressao = lerProgressao(textoDaProgressao)
    private val fase1 = progressao.fase(1)

    /** O `progression.json` real com um trecho trocado (todas as ocorrências). */
    private fun progressaoCom(trocar: String, por: String): String {
        assertTrue(trocar in textoDaProgressao, "o trecho \"$trocar\" não está no progression.json")
        return textoDaProgressao.replace(trocar, por)
    }

    private fun erroAoLer(json: String): String =
        assertFailsWith<DadosInvalidosException> { lerProgressao(json) }.message.orEmpty()

    @Test
    fun `progression json traz as fases 1 a 3 do modo espera`() {
        assertEquals(listOf(1, 2, 3), progressao.fases.map { it.numero })
        assertEquals(listOf("Reconhecimento", "Espelho", "Encaixe"), progressao.fases.map { it.nome })
        assertEquals(listOf(Maos.DIREITA, Maos.ESQUERDA, Maos.JUNTAS), progressao.fases.map { it.maos })
        for (fase in progressao.fases) {
            assertEquals(Trecho.PrimeiroGrupo(repeticoes = 4), fase.trecho)
            assertEquals(Modo.ESPERA, fase.modo)
            assertEquals(listOf(Metrica.NOTAS), fase.avalia)
            assertEquals(RegraDeAprovacao(execucoesSeguidas = 3, acertoPrimeiraMinimo = 0.95), fase.aprovacao)
        }
        assertEquals(listOf(Metrica.IGUALDADE_DE_FORCA), progressao.fase(1).informa)
        assertEquals(listOf(Metrica.IGUALDADE_DE_FORCA), progressao.fase(2).informa)
        assertEquals(listOf(Metrica.SINCRONIA, Metrica.IGUALDADE_DE_FORCA), progressao.fase(3).informa)
    }

    @Test
    fun `aprovada com acerto na primeira tentativa de pelo menos 95 por cento`() {
        assertTrue(fase1.aprova(1.0))
        assertTrue(fase1.aprova(0.95))
        assertTrue(fase1.aprova(38.0 / 40)) // exatamente 95%
        assertTrue(fase1.aprova(31.0 / 32)) // 1 nota perdida em 32
        assertFalse(fase1.aprova(30.0 / 32)) // 2 notas perdidas em 32: 93,75%
        assertFalse(fase1.aprova(0.0))
        assertFailsWith<IllegalArgumentException> { fase1.aprova(95.0) }
    }

    @Test
    fun `conta as aprovadas seguidas no fim do historico`() {
        assertEquals(SituacaoDaFase(aprovadasSeguidas = 0, exigidas = 3, concluida = false), fase1.situacao(emptyList()))
        assertEquals(SituacaoDaFase(1, 3, false), fase1.situacao(listOf(true)))
        assertEquals(SituacaoDaFase(2, 3, false), fase1.situacao(listOf(true, true)))
        assertEquals(SituacaoDaFase(0, 3, false), fase1.situacao(listOf(true, true, false)))
        assertEquals(SituacaoDaFase(2, 3, false), fase1.situacao(listOf(true, true, false, true, true)))
    }

    @Test
    fun `tres aprovadas seguidas concluem a fase`() {
        assertEquals(SituacaoDaFase(3, 3, true), fase1.situacao(listOf(true, true, true)))
        assertEquals(SituacaoDaFase(3, 3, true), fase1.situacao(listOf(false, true, false, true, true, true)))
        assertEquals(SituacaoDaFase(4, 3, true), fase1.situacao(listOf(true, true, true, true)))
    }

    @Test
    fun `fase concluida continua concluida depois de uma reprovada`() {
        assertEquals(SituacaoDaFase(0, 3, true), fase1.situacao(listOf(true, true, true, false)))
    }

    @Test
    fun `o numero de execucoes seguidas e o limiar vem do progression json`() {
        val outra = lerProgressao(
            progressaoCom("\"execucoes_seguidas\": 3, \"acerto_primeira_minimo\": 0.95", "\"execucoes_seguidas\": 2, \"acerto_primeira_minimo\": 0.9"),
        ).fase(1)

        assertEquals(SituacaoDaFase(2, 2, true), outra.situacao(listOf(true, true)))
        assertTrue(outra.aprova(0.9))
        assertFalse(outra.aprova(0.89))
    }

    @Test
    fun `proxima fase`() {
        assertSame(progressao.fase(2), progressao.proxima(progressao.fase(1)))
        assertSame(progressao.fase(3), progressao.proxima(progressao.fase(2)))
        assertNull(progressao.proxima(progressao.fase(3))) // as fases 4 a 6 ainda não existem
    }

    @Test
    fun `fase que nao existe`() {
        assertFailsWith<IllegalArgumentException> { progressao.fase(0) }
        assertFailsWith<IllegalArgumentException> { progressao.fase(4) }
        val deOutraProgressao = fase1.copy(nome = "Outra")
        assertFailsWith<IllegalArgumentException> { progressao.proxima(deOutraProgressao) }
    }

    @Test
    fun `JSON malformado ou com campo faltando da erro claro`() {
        assertTrue(erroAoLer("{ \"fases\": [").startsWith("progression.json inválido: JSON malformado"))
        val semNome = erroAoLer(progressaoCom("\"nome\": \"Espelho\",", ""))
        assertTrue(semNome.startsWith("progression.json inválido"), semNome)
        assertTrue("nome" in semNome, semNome)
    }

    @Test
    fun `valores desconhecidos dizem quais valem`() {
        assertEquals(
            "progression.json inválido: fase 1: maos: \"direta\" não é um valor aceito; use \"direita\" ou \"esquerda\" ou \"juntas\"",
            erroAoLer(progressaoCom("\"maos\": \"direita\"", "\"maos\": \"direta\"")),
        )
        assertEquals(
            "progression.json inválido: fase 1: modo: \"metronomo\" não é um valor aceito; use \"espera\"",
            erroAoLer(progressaoCom("\"maos\": \"direita\",\n      \"modo\": \"espera\"", "\"maos\": \"direita\",\n      \"modo\": \"metronomo\"")),
        )
        assertTrue("\"ritmo\" não é um valor aceito" in erroAoLer(progressaoCom("\"informa\": [\"sincronia\"", "\"informa\": [\"ritmo\"")))
        assertTrue("tipo \"inteiro\" desconhecido" in erroAoLer(progressaoCom("\"tipo\": \"primeiro_grupo\"", "\"tipo\": \"inteiro\"")))
    }

    @Test
    fun `trecho primeiro_grupo precisa de repeticoes, e os outros nao usam`() {
        assertTrue(
            "precisa de repeticoes" in erroAoLer(progressaoCom("\"tipo\": \"primeiro_grupo\", \"repeticoes\": 4", "\"tipo\": \"primeiro_grupo\"")),
        )
        assertTrue(
            "repeticoes só vale" in erroAoLer(progressaoCom("\"tipo\": \"primeiro_grupo\", \"repeticoes\": 4", "\"tipo\": \"subida\", \"repeticoes\": 4")),
        )
        assertEquals(
            Trecho.Completo,
            lerProgressao(progressaoCom("\"tipo\": \"primeiro_grupo\", \"repeticoes\": 4", "\"tipo\": \"completo\"")).fase(1).trecho,
        )
    }

    @Test
    fun `no modo espera so notas conta para a aprovacao`() {
        val mensagem = erroAoLer(progressaoCom("\"avalia\": [\"notas\"],\n      \"informa\": [\"sincronia\", ", "\"avalia\": [\"notas\", \"sincronia\"],\n      \"informa\": ["))

        assertTrue(mensagem.startsWith("progression.json inválido: fase 3: no modo espera, só \"notas\""), mensagem)
    }

    @Test
    fun `limiares fora do permitido`() {
        assertTrue("execucoes_seguidas" in erroAoLer(progressaoCom("\"execucoes_seguidas\": 3", "\"execucoes_seguidas\": 0")))
        // 95 em vez de 0.95: a fração é recusada em vez de nunca aprovar ninguém.
        assertTrue("acerto_primeira_minimo" in erroAoLer(progressaoCom("\"acerto_primeira_minimo\": 0.95", "\"acerto_primeira_minimo\": 95")))
    }

    @Test
    fun `a fase 3 traz os limites da sincronia, que so informam`() {
        assertEquals(
            LimitesDeSincronia(juntosAteMs = 50, alertaSeMedianaAcimaDeMs = 150, minimoDePassos = 16),
            progressao.fase(3).limitesDeSincronia,
        )
        assertNull(progressao.fase(1).limitesDeSincronia)
        assertNull(progressao.fase(2).limitesDeSincronia)
    }

    @Test
    fun `os limites da sincronia nao mudam a aprovacao`() {
        val fase3 = progressao.fase(3)
        val outraFase3 = lerProgressao(
            progressaoCom("\"juntos_ate_ms\": 50, \"alerta_se_mediana_acima_de_ms\": 150", "\"juntos_ate_ms\": 1, \"alerta_se_mediana_acima_de_ms\": 1"),
        ).fase(3)

        assertEquals(LimitesDeSincronia(1, 1, 16), outraFase3.limitesDeSincronia)
        assertEquals(fase3.aprovacao, outraFase3.aprovacao)
        for (acerto in listOf(1.0, 0.95, 0.94, 0.0)) assertEquals(fase3.aprova(acerto), outraFase3.aprova(acerto))
    }

    @Test
    fun `limites da sincronia so com sincronia em informa e com as maos juntas`() {
        val limites = ",\n      \"limites_informativos\": {\n        \"sincronia\": { \"juntos_ate_ms\": 50, \"alerta_se_mediana_acima_de_ms\": 150, \"minimo_de_passos\": 16 }\n      }"
        assertTrue(limites in textoDaProgressao)

        assertEquals(
            "progression.json inválido: fase 3: a fase informa a sincronia, mas não tem limites_informativos.sincronia",
            erroAoLer(progressaoCom(limites, "")),
        )
        // Os limites sozinhos, sem "sincronia" em informa, também são recusados.
        assertEquals(
            "progression.json inválido: fase 3: limites_informativos.sincronia só vale se \"sincronia\" estiver em informa",
            erroAoLer(progressaoCom("\"informa\": [\"sincronia\", ", "\"informa\": [")),
        )
        assertEquals(
            "progression.json inválido: fase 1: sincronia só existe com as mãos juntas: DIREITA",
            erroAoLer(progressaoCom("\"maos\": \"direita\",\n      \"modo\": \"espera\",\n      \"avalia\": [\"notas\"],\n      \"informa\": [", "\"maos\": \"direita\",\n      \"modo\": \"espera\",\n      \"avalia\": [\"notas\"],\n      \"informa\": [\"sincronia\", ")),
        )
    }

    @Test
    fun `limites da sincronia fora do permitido`() {
        val limites = "\"juntos_ate_ms\": 50, \"alerta_se_mediana_acima_de_ms\": 150"

        assertEquals(
            "progression.json inválido: fase 3: limites_informativos: sincronia: juntos_ate_ms deve estar entre 1 e 1000 (milissegundos): 0",
            erroAoLer(progressaoCom(limites, "\"juntos_ate_ms\": 0, \"alerta_se_mediana_acima_de_ms\": 150")),
        )
        assertEquals(
            "progression.json inválido: fase 3: limites_informativos: sincronia: alerta_se_mediana_acima_de_ms deve estar entre juntos_ate_ms (50) e 1000 (milissegundos): 40",
            erroAoLer(progressaoCom(limites, "\"juntos_ate_ms\": 50, \"alerta_se_mediana_acima_de_ms\": 40")),
        )
        // Em segundos (0.05) em vez de milissegundos: não é um número inteiro, o JSON é recusado.
        assertTrue(erroAoLer(progressaoCom(limites, "\"juntos_ate_ms\": 0.05, \"alerta_se_mediana_acima_de_ms\": 150")).startsWith("progression.json inválido: JSON"))
        assertTrue("1000" in erroAoLer(progressaoCom(limites, "\"juntos_ate_ms\": 50, \"alerta_se_mediana_acima_de_ms\": 1500")))
        assertEquals(
            "progression.json inválido: fase 3: limites_informativos: sincronia: minimo_de_passos deve ser pelo menos 1: 0",
            erroAoLer(progressaoCom("\"minimo_de_passos\": 16", "\"minimo_de_passos\": 0")),
        )
        // Sem minimo_de_passos, o JSON está fora do formato.
        assertTrue(erroAoLer(progressaoCom(", \"minimo_de_passos\": 16", "")).startsWith("progression.json inválido: JSON"))
    }

    @Test
    fun `limites informativos vazios sao recusados`() {
        val mensagem = "limites_informativos: vazio; use {\"sincronia\": {...}} ou tire o bloco"
        // Numa fase sem sincronia.
        assertEquals(
            "progression.json inválido: fase 1: $mensagem",
            erroAoLer(
                progressaoCom(
                    "\"informa\": [\"igualdade_de_forca\"],\n      \"aprovacao\": { \"execucoes_seguidas\": 3, \"acerto_primeira_minimo\": 0.95 }\n    },\n    {\n      \"numero\": 2",
                    "\"informa\": [\"igualdade_de_forca\"],\n      \"aprovacao\": { \"execucoes_seguidas\": 3, \"acerto_primeira_minimo\": 0.95 },\n      \"limites_informativos\": {}\n    },\n    {\n      \"numero\": 2",
                ),
            ),
        )
        // E na fase 3, no lugar dos limites.
        assertEquals(
            "progression.json inválido: fase 3: $mensagem",
            erroAoLer(progressaoCom("{\n        \"sincronia\": { \"juntos_ate_ms\": 50, \"alerta_se_mediana_acima_de_ms\": 150, \"minimo_de_passos\": 16 }\n      }", "{}")),
        )
    }

    @Test
    fun `fases numeradas em ordem, sem buracos`() {
        val mensagem = erroAoLer(progressaoCom("\"numero\": 2,", "\"numero\": 4,"))

        assertTrue("numeradas 1, 2, 3" in mensagem, mensagem)
        assertTrue("nenhuma fase" in erroAoLer("{ \"fases\": [] }"))
    }
}
