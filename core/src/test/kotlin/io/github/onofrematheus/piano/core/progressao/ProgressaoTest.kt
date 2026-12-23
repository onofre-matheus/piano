package io.github.onofrematheus.piano.core.progressao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.RegraDeRessincronia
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

    private val A = RegistroDeExecucao(SituacaoDaExecucao.Aprovada)
    private val R = RegistroDeExecucao(SituacaoDaExecucao.Reprovada)
    private val PERDEU = RegistroDeExecucao(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS))
    private val DESCONECTOU = RegistroDeExecucao(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO))
    private val CONCLUIU = RegistroDeExecucao(SituacaoDaExecucao.Aprovada, concluiuAFase = true)

    private fun situacao(aprovadas: Int, reprovadas: Int = 0, concluida: Boolean = false, exigidas: Int = 3) =
        SituacaoDaFase(aprovadasSeguidas = aprovadas, reprovadasSeguidas = reprovadas, exigidas = exigidas, concluida = concluida)

    @Test
    fun `veredito da execucao`() {
        assertEquals(SituacaoDaExecucao.Aprovada, fase1.situacaoDaExecucao(0.95, motivoParaNaoContar = null))
        assertEquals(SituacaoDaExecucao.Reprovada, fase1.situacaoDaExecucao(0.9, motivoParaNaoContar = null))
        // Com eventos perdidos ou o piano desconectado, nem uma execução perfeita conta.
        assertEquals(
            SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS),
            fase1.situacaoDaExecucao(1.0, MotivoDeNaoContar.EVENTOS_PERDIDOS),
        )
        assertEquals(
            SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.PIANO_DESCONECTADO),
            fase1.situacaoDaExecucao(0.0, MotivoDeNaoContar.PIANO_DESCONECTADO),
        )
    }

    @Test
    fun `conta as aprovadas e as reprovadas seguidas no fim do historico`() {
        assertEquals(situacao(aprovadas = 0), fase1.situacao(emptyList()))
        assertEquals(situacao(aprovadas = 1), fase1.situacao(listOf(A)))
        assertEquals(situacao(aprovadas = 2), fase1.situacao(listOf(A, A)))
        assertEquals(situacao(aprovadas = 0, reprovadas = 1), fase1.situacao(listOf(A, A, R)))
        assertEquals(situacao(aprovadas = 2), fase1.situacao(listOf(A, A, R, A, A)))
        assertEquals(situacao(aprovadas = 0, reprovadas = 3), fase1.situacao(listOf(A, R, R, R)))
    }

    @Test
    fun `execucao que nao conta nao soma nem zera`() {
        // Aprovada, aprovada, não conta e aprovada: 3 aprovadas seguidas.
        assertEquals(situacao(aprovadas = 3), fase1.situacao(listOf(A, A, PERDEU, A)))
        assertTrue(fase1.concluiCom(listOf(A, A, PERDEU), SituacaoDaExecucao.Aprovada))
        // Reprovada, não conta, reprovada e reprovada: 3 reprovadas seguidas (a sugestão de consolidar).
        assertEquals(situacao(aprovadas = 0, reprovadas = 3), fase1.situacao(listOf(R, DESCONECTOU, R, R)))
        assertEquals(situacao(aprovadas = 0), fase1.situacao(listOf(PERDEU, DESCONECTOU)))
        assertFalse(fase1.concluiCom(listOf(A, A), SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS)))
    }

    @Test
    fun `a terceira aprovada seguida conclui a fase`() {
        assertFalse(fase1.concluiCom(emptyList(), SituacaoDaExecucao.Aprovada))
        assertFalse(fase1.concluiCom(listOf(A), SituacaoDaExecucao.Aprovada))
        assertTrue(fase1.concluiCom(listOf(A, A), SituacaoDaExecucao.Aprovada))
        assertTrue(fase1.concluiCom(listOf(R, A, R, A, A), SituacaoDaExecucao.Aprovada))
        assertFalse(fase1.concluiCom(listOf(A, A), SituacaoDaExecucao.Reprovada))
        assertFalse(fase1.concluiCom(listOf(A, R), SituacaoDaExecucao.Aprovada))
    }

    @Test
    fun `fase concluida e a que tem uma execucao com a marca`() {
        assertEquals(situacao(aprovadas = 3, concluida = true), fase1.situacao(listOf(A, A, CONCLUIU)))
        // Três aprovadas sem a marca não concluem: a marca é decidida ao salvar.
        assertEquals(situacao(aprovadas = 3, concluida = false), fase1.situacao(listOf(A, A, A)))
        // Continua concluída depois de reprovar, e uma nova sequência não marca de novo.
        assertEquals(situacao(aprovadas = 0, reprovadas = 1, concluida = true), fase1.situacao(listOf(A, A, CONCLUIU, R)))
        assertFalse(fase1.concluiCom(listOf(A, A, CONCLUIU, R, A, A), SituacaoDaExecucao.Aprovada))
    }

    @Test
    fun `so uma execucao aprovada conclui a fase`() {
        assertFailsWith<IllegalArgumentException> { RegistroDeExecucao(SituacaoDaExecucao.Reprovada, concluiuAFase = true) }
        assertFailsWith<IllegalArgumentException> {
            RegistroDeExecucao(SituacaoDaExecucao.NaoConta(MotivoDeNaoContar.EVENTOS_PERDIDOS), concluiuAFase = true)
        }
    }

    @Test
    fun `mudar execucoes seguidas nao tira nem da fase concluida`() {
        fun comSeguidas(n: Int) = lerProgressao(
            progressaoCom("\"execucoes_seguidas\": 3", "\"execucoes_seguidas\": $n"),
        ).fase(1)

        // Concluída com 3; o progression.json passa a pedir 4: continua concluída.
        val pedeQuatro = comSeguidas(4)
        assertEquals(situacao(aprovadas = 3, concluida = true, exigidas = 4), pedeQuatro.situacao(listOf(A, A, CONCLUIU)))

        // Duas aprovadas com a regra de 3; o progression.json passa a pedir 2: não conclui
        // retroativamente. A próxima aprovada conclui pela regra nova.
        val pedeDuas = comSeguidas(2)
        assertEquals(situacao(aprovadas = 2, concluida = false, exigidas = 2), pedeDuas.situacao(listOf(A, A)))
        assertTrue(pedeDuas.concluiCom(listOf(A, A), SituacaoDaExecucao.Aprovada))
        assertFalse(pedeDuas.concluiCom(listOf(A, A), SituacaoDaExecucao.Reprovada))
        assertTrue(pedeDuas.concluiCom(listOf(R, A), SituacaoDaExecucao.Aprovada))
    }

    @Test
    fun `situacao da execucao guardada por codigo`() {
        val todas = listOf(SituacaoDaExecucao.Aprovada, SituacaoDaExecucao.Reprovada) +
            MotivoDeNaoContar.entries.map { SituacaoDaExecucao.NaoConta(it) }
        assertEquals(
            listOf("aprovada", "reprovada", "nao_conta_eventos_perdidos", "nao_conta_piano_desconectado"),
            todas.map { it.codigo },
        )
        for (situacao in todas) assertEquals(situacao, SituacaoDaExecucao.doCodigo(situacao.codigo))
        val erro = assertFailsWith<IllegalArgumentException> { SituacaoDaExecucao.doCodigo("aprovadissima") }
        assertTrue("aprovadissima" in erro.message.orEmpty())
    }

    @Test
    fun `o numero de execucoes seguidas e o limiar vem do progression json`() {
        val outra = lerProgressao(
            progressaoCom("\"execucoes_seguidas\": 3, \"acerto_primeira_minimo\": 0.95", "\"execucoes_seguidas\": 2, \"acerto_primeira_minimo\": 0.9"),
        ).fase(1)

        assertEquals(situacao(aprovadas = 1, exigidas = 2), outra.situacao(listOf(A)))
        assertTrue(outra.concluiCom(listOf(A), SituacaoDaExecucao.Aprovada))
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
        assertTrue(
            "nenhuma fase" in erroAoLer(
                "{ \"consolidar_apos_reprovadas_seguidas\": 3, \"duracao_maxima_da_execucao_min\": 10, " +
                    "\"mostrar_a_nota_apos_erradas\": 2, \"arredondar_volume_pct\": 5, \"ressincronizar_apos_passos\": 3, " +
                    "\"ressincronizar_ate_passos_perdidos\": 2, \"calibracao\": {\"bpm\": 60, \"tempos_por_compasso\": 2, " +
                    "\"compassos_de_contagem\": 2, \"cliques\": 12, \"minimo_de_cliques_casados\": 9, \"dispersao_maxima_ms\": 30, " +
                    "\"atraso_minimo_ms\": -80, \"atraso_maximo_ms\": 150, \"volume_minimo_pct\": 30}, \"fases\": [] }",
            ),
        )
    }

    @Test
    fun `os numeros que valem para todas as fases vem do progression json`() {
        assertEquals(3, progressao.consolidarAposReprovadasSeguidas)
        assertEquals(10, progressao.duracaoMaximaDaExecucaoMin)
        assertEquals(600_000_000_000L, progressao.duracaoMaximaDaExecucaoNs)
        assertEquals(2, progressao.mostrarANotaAposErradas)
        assertEquals(5, progressao.arredondarVolumePct)
        assertEquals(RegraDeRessincronia(aposPassos = 3, atePassosPerdidos = 2), progressao.ressincronia)
        assertFalse(progressao.sugereConsolidar(situacao(aprovadas = 0, reprovadas = 2)))
        assertTrue(progressao.sugereConsolidar(situacao(aprovadas = 0, reprovadas = 3)))
        assertTrue(progressao.sugereConsolidar(situacao(aprovadas = 0, reprovadas = 5)))
    }

    @Test
    fun `os numeros gerais fora do permitido sao recusados`() {
        assertEquals(
            "progression.json inválido: consolidar_apos_reprovadas_seguidas: deve ser pelo menos 1: 0",
            erroAoLer(progressaoCom("\"consolidar_apos_reprovadas_seguidas\": 3", "\"consolidar_apos_reprovadas_seguidas\": 0")),
        )
        // Acima de 10 minutos, a gravação pode não voltar do banco.
        val longa = erroAoLer(progressaoCom("\"duracao_maxima_da_execucao_min\": 10", "\"duracao_maxima_da_execucao_min\": 12"))
        assertTrue(longa.startsWith("progression.json inválido: duracao_maxima_da_execucao_min: deve estar entre 1 e 10"), longa)
        assertTrue("mostrar_a_nota_apos_erradas" in erroAoLer(progressaoCom("\"mostrar_a_nota_apos_erradas\": 2", "\"mostrar_a_nota_apos_erradas\": 0")))
        assertTrue("duracao_maxima_da_execucao_min" in erroAoLer(progressaoCom("\"duracao_maxima_da_execucao_min\": 10,", "")))
        assertEquals(
            "progression.json inválido: arredondar_volume_pct: deve estar entre 1 e 100: 0",
            erroAoLer(progressaoCom("\"arredondar_volume_pct\": 5", "\"arredondar_volume_pct\": 0")),
        )
        assertEquals(
            "progression.json inválido: ressincronizar_apos_passos: deve ser pelo menos 1: 0",
            erroAoLer(progressaoCom("\"ressincronizar_apos_passos\": 3", "\"ressincronizar_apos_passos\": 0")),
        )
        assertEquals(
            "progression.json inválido: ressincronizar_ate_passos_perdidos: deve ser pelo menos 1: 0",
            erroAoLer(progressaoCom("\"ressincronizar_ate_passos_perdidos\": 2", "\"ressincronizar_ate_passos_perdidos\": 0")),
        )
        assertTrue("ressincronizar_apos_passos" in erroAoLer(progressaoCom("\"ressincronizar_apos_passos\": 3,", "")))
    }

    @Test
    fun `quantas notas certas de primeira aprovam`() {
        val fase1 = progressao.fase(1)
        assertEquals(31, fase1.acertosParaAprovar(32), "95% de 32 é 30,4")
        assertEquals(61, progressao.fase(3).acertosParaAprovar(64), "95% de 64 é 60,8")
        assertEquals(24, fase1.copy(aprovacao = fase1.aprovacao.copy(acertoPrimeiraMinimo = 0.75)).acertosParaAprovar(32), "exato")
        assertEquals(1, fase1.acertosParaAprovar(1))
    }

    @Test
    fun `a calibracao do atraso vem do bloco calibracao`() {
        assertEquals(
            io.github.onofrematheus.piano.core.calibracao.RegraDeCalibracao(
                bpm = 60,
                temposPorCompasso = 2,
                compassosDeContagem = 2,
                cliques = 12,
                minimoDeCliquesCasados = 9,
                dispersaoMaximaMs = 30,
                atrasoMinimoMs = -80,
                atrasoMaximoMs = 150,
                volumeMinimoPct = 30,
            ),
            progressao.calibracao,
        )
    }

    @Test
    fun `calibracao sem sentido ou faltando e recusada, com o campo`() {
        val rapida = erroAoLer(progressaoCom("\"bpm\": 60,", "\"bpm\": 240,"))
        assertTrue("calibracao" in rapida && "meio intervalo" in rapida, rapida)
        val minimo = erroAoLer(progressaoCom("\"minimo_de_cliques_casados\": 9", "\"minimo_de_cliques_casados\": 13"))
        assertTrue("calibracao" in minimo && "minimo_de_cliques_casados" in minimo, minimo)
        val faixa = erroAoLer(progressaoCom("\"atraso_minimo_ms\": -80", "\"atraso_minimo_ms\": 500"))
        assertTrue("atraso_minimo_ms" in faixa, faixa)
        val volume = erroAoLer(progressaoCom("\"volume_minimo_pct\": 50", "\"volume_minimo_pct\": 130"))
        assertTrue("volume_minimo_pct" in volume, volume)
        val semVolume = erroAoLer(progressaoCom(",\n    \"volume_minimo_pct\": 50", ""))
        assertTrue("volume_minimo_pct" in semVolume, semVolume)
        val semBloco = erroAoLer(textoDaProgressao.replace(Regex("""\s*"calibracao": \{[^}]*\},"""), ""))
        assertTrue("calibracao" in semBloco, semBloco)
    }
}
