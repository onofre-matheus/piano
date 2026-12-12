package io.github.onofrematheus.piano.core.model

/**
 * Um arquivo de dados do app (um exercício como `hanon-01.json`, ou o `progression.json`) não pôde
 * ser lido. A mensagem diz qual arquivo, o campo e o problema, em pt-BR.
 *
 * É um [IllegalArgumentException]: quem não quiser tratá-la à parte não precisa.
 */
class DadosInvalidosException(mensagem: String, causa: Throwable? = null) : IllegalArgumentException(mensagem, causa)
