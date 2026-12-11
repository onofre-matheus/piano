package io.github.onofrematheus.piano.buildlogic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.gradle.api.GradleException

class BuildDePrTest {

    @Test
    fun `ausente vale false`() {
        assertEquals(false, lerBuildDePr(null))
    }

    @Test
    fun `aceita true e false`() {
        assertEquals(true, lerBuildDePr("true"))
        assertEquals(false, lerBuildDePr("false"))
    }

    @Test
    fun `qualquer outro valor e erro, com o valor na mensagem`() {
        for (valor in listOf("", "TRUE", "1", "sim", " true")) {
            val erro = assertFailsWith<GradleException> { lerBuildDePr(valor) }
            assertTrue("\"$valor\"" in erro.message.orEmpty(), erro.message)
        }
    }
}
