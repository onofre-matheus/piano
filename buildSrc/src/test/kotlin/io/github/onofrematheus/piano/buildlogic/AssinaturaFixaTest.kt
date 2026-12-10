package io.github.onofrematheus.piano.buildlogic

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import org.gradle.api.GradleException
import org.junit.jupiter.api.io.TempDir

/** Os keystores são gerados pelo keytool do JDK durante o teste; nenhum é versionado. */
class AssinaturaFixaTest {

    @TempDir
    lateinit var pasta: File

    private val senha = "senha-de-teste"

    private fun keytool(vararg argumentos: String): String {
        val bin = File(System.getProperty("java.home"), "bin")
        val executavel = File(bin, "keytool").takeIf { it.isFile } ?: File(bin, "keytool.exe")
        val processo = ProcessBuilder(listOf(executavel.path, "-J-Duser.language=en", "-J-Duser.country=US") + argumentos)
            .redirectErrorStream(true)
            .start()
        val saida = processo.inputStream.bufferedReader().readText()
        check(processo.waitFor() == 0) { "keytool falhou: $saida" }
        return saida
    }

    private fun gerarKeystore(nome: String, alias: String = "pianocoach"): File {
        val arquivo = File(pasta, nome)
        keytool(
            "-genkeypair", "-storetype", "PKCS12", "-keystore", arquivo.path,
            "-storepass", senha, "-keypass", senha, "-alias", alias,
            "-keyalg", "EC", "-validity", "1", "-dname", "CN=teste $nome",
        )
        return arquivo
    }

    @Test
    fun `impressao igual a do keytool`() {
        val keystore = gerarKeystore("a.p12")
        val listagem = keytool("-list", "-v", "-storetype", "PKCS12", "-keystore", keystore.path, "-storepass", senha, "-alias", "pianocoach")
        val doKeytool = Regex("""SHA256:\s*([0-9A-F:]+)""").find(listagem)?.groupValues?.get(1)
        assertEquals(doKeytool, impressaoSha256DoCertificado(keystore, senha, "pianocoach"))
    }

    @Test
    fun `fora do CI, sem keystore nem senha, passa`() {
        exigirAssinaturaFixa(noCi = false, keystore = null, senha = null, alias = "pianocoach", sha256Esperado = "AA")
    }

    @Test
    fun `no CI, sem nada, falha citando os dois secrets`() {
        val erro = assertFailsWith<GradleException> {
            exigirAssinaturaFixa(noCi = true, keystore = null, senha = null, alias = "pianocoach", sha256Esperado = "AA")
        }
        assertContains(erro.message.orEmpty(), "falta ASSINATURA_KEYSTORE_B64 e ASSINATURA_SENHA.")
    }

    @Test
    fun `no CI, so com a senha, falha citando o keystore`() {
        val erro = assertFailsWith<GradleException> {
            exigirAssinaturaFixa(noCi = true, keystore = null, senha = senha, alias = "pianocoach", sha256Esperado = "AA")
        }
        assertContains(erro.message.orEmpty(), "falta ASSINATURA_KEYSTORE_B64.")
    }

    @Test
    fun `no CI, com o keystore mas sem a senha, falha citando a senha`() {
        val keystore = gerarKeystore("a.p12")
        val erro = assertFailsWith<GradleException> {
            exigirAssinaturaFixa(noCi = true, keystore = keystore, senha = null, alias = "pianocoach", sha256Esperado = "AA")
        }
        assertContains(erro.message.orEmpty(), "falta ASSINATURA_SENHA.")
    }

    @Test
    fun `keystore com o certificado esperado passa, no CI ou fora dele`() {
        val keystore = gerarKeystore("a.p12")
        val esperada = impressaoSha256DoCertificado(keystore, senha, "pianocoach")
        exigirAssinaturaFixa(noCi = true, keystore = keystore, senha = senha, alias = "pianocoach", sha256Esperado = esperada)
        exigirAssinaturaFixa(noCi = false, keystore = keystore, senha = senha, alias = "pianocoach", sha256Esperado = esperada.lowercase())
    }

    @Test
    fun `keystore com outro certificado falha citando as duas impressoes`() {
        val esperada = impressaoSha256DoCertificado(gerarKeystore("certo.p12"), senha, "pianocoach")
        val outro = gerarKeystore("outro.p12")
        val recebida = impressaoSha256DoCertificado(outro, senha, "pianocoach")
        assertNotEquals(esperada, recebida)
        val erro = assertFailsWith<GradleException> {
            exigirAssinaturaFixa(noCi = false, keystore = outro, senha = senha, alias = "pianocoach", sha256Esperado = esperada)
        }
        val mensagem = erro.message.orEmpty()
        assertContains(mensagem, esperada)
        assertContains(mensagem, recebida)
    }

    @Test
    fun `senha errada falha sem mostrar a senha`() {
        val keystore = gerarKeystore("a.p12")
        val erro = assertFailsWith<GradleException> {
            exigirAssinaturaFixa(noCi = true, keystore = keystore, senha = "senha-errada", alias = "pianocoach", sha256Esperado = "AA")
        }
        val mensagem = erro.message.orEmpty()
        assertContains(mensagem, "Não foi possível abrir o keystore")
        assertFalse(mensagem.contains("senha-errada"))
    }

    @Test
    fun `keystore sem a chave pianocoach falha`() {
        val keystore = gerarKeystore("a.p12", alias = "outra")
        val erro = assertFailsWith<GradleException> {
            exigirAssinaturaFixa(noCi = true, keystore = keystore, senha = senha, alias = "pianocoach", sha256Esperado = "AA")
        }
        assertContains(erro.message.orEmpty(), "não tem a chave 'pianocoach'")
    }
}
