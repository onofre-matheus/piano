package io.github.onofrematheus.piano.core.sessao

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.execucao.RepositorioEmMemoria
import io.github.onofrematheus.piano.core.execucao.rodar
import io.github.onofrematheus.piano.core.progressao.lerProgressao
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MundoTest {

    private val mundo = Mundo.primeiro()

    @Test
    fun `o primeiro mundo e o Hanon 1 com as tres fases do modo espera`() = rodar {
        assertEquals(1, mundo.numero)
        assertEquals("hanon-01", mundo.exercicio.id)
        assertEquals(listOf(32, 32, 64), mundo.progressao.fases.map { mundo.notas(it).size })
        val inicio = mundo.inicio(mundo.progresso(RepositorioEmMemoria()))
        assertEquals("Mundo 1 · Hanon nº 1", inicio.mundo)
        assertEquals("Fase 1 · Reconhecimento", inicio.faseAtual?.texto)
    }

    @Test
    fun `um progression json com outro trecho no modo espera falha ao abrir, nao no meio de uma tela`() {
        val texto = Recursos.lerTexto(Recursos.PROGRESSAO)
        val trecho = """"trecho": { "tipo": "primeiro_grupo", "repeticoes": 4 },
      "maos": "esquerda""""
        assertTrue(trecho in texto)
        val comSubida = lerProgressao(texto.replace(trecho, """"trecho": { "tipo": "subida" },
      "maos": "esquerda""""))
        val erro = assertFailsWith<IllegalArgumentException> { Mundo(1, mundo.exercicio, comSubida, mundo.textos) }
        assertTrue("primeiro_grupo" in erro.message.orEmpty())
    }

    @Test
    fun `fase de outra progressao e recusada`() {
        val outra = mundo.progressao.fase(1).copy(nome = "Outra")
        assertFailsWith<IllegalArgumentException> { mundo.notas(outra) }
    }
}
