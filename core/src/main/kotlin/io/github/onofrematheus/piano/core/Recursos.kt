package io.github.onofrematheus.piano.core

/**
 * Os arquivos de dados que vêm dentro do `:core` (em `core/src/main/resources/pianocoach/`): os
 * exercícios, o `progression.json` e o `feedback_pt.json`. Os testes leem os arquivos reais, e o app os lê pelo
 * classloader, sem nada do Android.
 *
 * As funções de leitura (`lerExercicio`, `lerProgressao`) recebem o texto; ler o recurso é à parte.
 */
object Recursos {
    /** Hanon nº 1 (dados provisórios, `"conferido": false`). */
    const val HANON_01 = "pianocoach/hanon-01.json"

    /** Fases, critérios de aprovação e limiares (PLANO §5). */
    const val PROGRESSAO = "pianocoach/progression.json"

    /** Os textos que dependem da execução: avisos, relatório, progresso, Preparação (PLANO §8). */
    const val FEEDBACK = "pianocoach/feedback_pt.json"

    /**
     * O texto (UTF-8) do recurso em [caminho]; [IllegalArgumentException] se ele não existir.
     *
     * Faz IO (lê o arquivo de dentro do jar, ou do APK no app): no app, chame fora da main thread,
     * por exemplo em `Dispatchers.IO`, e guarde o resultado em vez de ler de novo a cada tela.
     */
    fun lerTexto(caminho: String): String {
        val entrada = Recursos::class.java.classLoader.getResourceAsStream(caminho)
            ?: throw IllegalArgumentException("Recurso não encontrado no :core: $caminho")
        return entrada.use { String(it.readBytes(), Charsets.UTF_8) }
    }
}
