package io.github.onofrematheus.piano.buildlogic

import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

const val PERMISSAO_INTERNET = "android.permission.INTERNET"

private const val NAMESPACE_ANDROID = "http://schemas.android.com/apk/res/android"
private val ELEMENTOS_DE_PERMISSAO = listOf("uses-permission", "uses-permission-sdk-23")

/**
 * Procura, no XML de um AndroidManifest, os elementos que pedem [PERMISSAO_INTERNET].
 * Devolve o nome de cada elemento encontrado (ex.: `uses-permission`), ou uma lista vazia.
 * Compara o nome da permissão por inteiro: `ACCESS_NETWORK_STATE` e afins não contam.
 */
fun declaracoesDeInternet(manifesto: String): List<String> {
    val fabrica = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
        setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }
    val documento = fabrica.newDocumentBuilder().parse(InputSource(StringReader(manifesto)))
    return ELEMENTOS_DE_PERMISSAO.flatMap { elemento ->
        val nos = documento.getElementsByTagName(elemento)
        (0 until nos.length)
            .map { nos.item(it) as Element }
            .filter { it.getAttributeNS(NAMESPACE_ANDROID, "name").trim() == PERMISSAO_INTERNET }
            .map { elemento }
    }
}
