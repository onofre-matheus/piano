package io.github.onofrematheus.piano.buildlogic

import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import org.gradle.api.GradleException

const val SECRET_KEYSTORE = "ASSINATURA_KEYSTORE_B64"
const val SECRET_SENHA = "ASSINATURA_SENHA"

/**
 * Impressão SHA-256 do certificado da chave [alias], no formato do keytool e do apksigner
 * (`2F:E1:...`, em maiúsculas). Lança [GradleException] em pt-BR se o keystore não abrir ou
 * se a chave não existir.
 */
fun impressaoSha256DoCertificado(keystore: File, senha: String, alias: String, tipo: String = "PKCS12"): String {
    val chaves = try {
        KeyStore.getInstance(tipo).apply { keystore.inputStream().use { load(it, senha.toCharArray()) } }
    } catch (e: IOException) {
        throw GradleException(naoAbriu(tipo, e), e)
    } catch (e: GeneralSecurityException) {
        throw GradleException(naoAbriu(tipo, e), e)
    }
    if (!chaves.isKeyEntry(alias)) {
        throw GradleException("O keystore de assinatura não tem a chave '$alias'. Confira o secret $SECRET_KEYSTORE.")
    }
    val certificado = chaves.getCertificate(alias).encoded
    return MessageDigest.getInstance("SHA-256").digest(certificado)
        .joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
}

private fun naoAbriu(tipo: String, causa: Exception) =
    "Não foi possível abrir o keystore de assinatura ($tipo): ${causa.message}. " +
        "Confira os secrets $SECRET_KEYSTORE e $SECRET_SENHA."

/**
 * Regras da assinatura fixa do APK de release:
 * - com [keystore] e [senha], o certificado de [alias] precisa ter a impressão [sha256Esperado]
 *   (um APK assinado com outra chave não atualizaria o app instalado);
 * - sem eles, no CI falha dizendo quais secrets cadastrar; fora do CI, passa (o release sai sem
 *   assinatura).
 */
fun exigirAssinaturaFixa(noCi: Boolean, keystore: File?, senha: String?, alias: String, sha256Esperado: String) {
    if (keystore == null || senha == null) {
        if (noCi) {
            val faltando = listOfNotNull(
                SECRET_KEYSTORE.takeIf { keystore == null },
                SECRET_SENHA.takeIf { senha == null },
            )
            throw GradleException(
                "Assinatura fixa ausente no CI: falta ${faltando.joinToString(" e ")}. " +
                    "Cadastre os secrets do repositório $SECRET_KEYSTORE (keystore PKCS12 em base64, " +
                    "alias $alias) e $SECRET_SENHA em Settings > Secrets and variables > Actions. " +
                    "Sem a chave fixa, o APK sairia com outra assinatura e não atualizaria o app já instalado.",
            )
        }
        return
    }
    val recebida = impressaoSha256DoCertificado(keystore, senha, alias)
    if (!recebida.equals(sha256Esperado.trim(), ignoreCase = true)) {
        throw GradleException(
            "O keystore de assinatura não é o da chave fixa do PianoCoach: o certificado de '$alias' " +
                "tem a impressão SHA-256 $recebida, mas a esperada é $sha256Esperado. " +
                "Um APK assinado com outra chave não atualizaria o app instalado. " +
                "Confira o secret $SECRET_KEYSTORE. Se a chave mudou de propósito, atualize a impressão " +
                "em app/build.gradle.kts (e o app instalado terá de ser desinstalado).",
        )
    }
}
