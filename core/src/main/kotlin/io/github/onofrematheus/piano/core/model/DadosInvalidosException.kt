package io.github.onofrematheus.piano.core.model

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Um arquivo de dados do app (um exercício como `hanon-01.json`, ou o `progression.json`) não pôde
 * ser lido. A mensagem diz qual arquivo, o campo e o problema, em pt-BR.
 *
 * É um [IllegalArgumentException]: quem não quiser tratá-la à parte não precisa.
 */
class DadosInvalidosException(mensagem: String, causa: Throwable? = null) : IllegalArgumentException(mensagem, causa)

/**
 * Lê [texto] com [formato] e converte o resultado com [converter]. Qualquer problema (JSON
 * malformado, campo faltando ou desconhecido, valor fora do permitido) vira uma
 * [DadosInvalidosException] com a mensagem "<[oQue]> inválido: <problema>".
 *
 * A leitura é estrita (o `Json` padrão): um erro de digitação, como um campo desconhecido, aparece
 * na hora em vez de ser ignorado.
 */
internal fun <J, T> lerDados(texto: String, formato: DeserializationStrategy<J>, oQue: String, converter: (J) -> T): T {
    val lido = try {
        Json.decodeFromString(formato, texto)
    } catch (e: SerializationException) {
        throw DadosInvalidosException("$oQue inválido: JSON malformado ou fora do formato (${e.message})", e)
    }
    return try {
        converter(lido)
    } catch (e: IllegalArgumentException) {
        throw DadosInvalidosException("$oQue inválido: ${e.message}", e)
    }
}

/** Executa [bloco] e, se ele recusar um valor, acrescenta [campo] no começo da mensagem. */
internal inline fun <T> noCampo(campo: String, bloco: () -> T): T = try {
    bloco()
} catch (e: IllegalArgumentException) {
    throw IllegalArgumentException("$campo: ${e.message}", e)
}
