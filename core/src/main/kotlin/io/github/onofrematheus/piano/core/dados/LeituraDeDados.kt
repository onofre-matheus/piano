package io.github.onofrematheus.piano.core.dados

import io.github.onofrematheus.piano.core.model.DadosInvalidosException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Lê [texto] com [formato] e converte o resultado com [converter]. Qualquer problema (JSON
 * malformado, campo faltando ou desconhecido, valor fora do permitido) vira uma
 * [DadosInvalidosException] com a mensagem "<[oQue]> inválido: <problema>".
 *
 * A leitura usa o `Json` padrão: campo desconhecido, campo faltando e texto no lugar de número dão
 * erro, em vez de serem ignorados. Números e booleanos entre aspas (`"14"`, `"false"`) são aceitos,
 * porque a biblioteca os lê assim; quem confere os valores é o modelo.
 *
 * Interno ao `:core`: só os leitores dos arquivos usam a biblioteca de JSON; o modelo não a conhece.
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
