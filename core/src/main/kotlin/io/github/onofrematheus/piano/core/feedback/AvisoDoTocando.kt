package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.alinhamento.RespostaDoAlinhador
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.Maos
import io.github.onofrematheus.piano.core.model.NotaEsperada

/**
 * O aviso discreto da tela Tocando (US-03): uma linha de texto, ou nada, que acompanha as respostas do
 * [io.github.onofrematheus.piano.core.alinhamento.AlinhadorModoEspera].
 *
 * - Tecla errada: um aviso neutro, que diz a tecla tocada mas não a esperada (o aluno lê do livro).
 *   Depois de [mostrarANotaAposErradas] teclas erradas na mesma nota, diz a nota e o dedo.
 * - A mesma nota da esperada, em outra oitava, só é errada com as mãos cruzadas (a esquerda acima da
 *   direita): o aviso é sempre o das mãos cruzadas, e essa tecla não conta para mostrar a nota.
 * - Tecla adiantada (a próxima nota da mão): se a mão ainda devia a nota do passo, "pulou" essa nota;
 *   se já tinha tocado, ela "não esperou" a outra mão.
 * - Teclas antes de começar, repetições e mudanças de oitava não geram aviso (o alinhador as
 *   responde como ignoradas ou certas).
 * - As teclas de uma sequência que pode ressincronizar (pendentes) não mudam o aviso nem contam para
 *   mostrar a nota. Se a sequência quebra, elas chegam de novo, uma a uma, e contam como hoje.
 * - Qualquer nota certa apaga o aviso, também a que ressincroniza.
 *
 * [inicial] é o texto antes da primeira tecla ("Comece quando quiser, pelo dó."). Tem estado: uma
 * instância por execução, chamada pela mesma thread do alinhador.
 */
class AvisoDoTocando(
    private val textos: TextosDeFeedback,
    private val maos: Maos,
    private val mostrarANotaAposErradas: Int,
    inicial: String?,
) {
    init {
        require(mostrarANotaAposErradas >= 1) { "mostrarANotaAposErradas deve ser pelo menos 1: $mostrarANotaAposErradas" }
    }

    /** O aviso agora; `null` = a linha fica vazia. */
    var texto: String? = inicial
        private set

    /** Teclas erradas em cada nota esperada (cada nota é única: o tempo dela é só dela). */
    private val erradasPorNota = HashMap<NotaEsperada, Int>()

    /**
     * Atualiza o aviso com a [resposta] do alinhador a uma tecla. [devidasAntes] são as notas do passo
     * que cada mão ainda devia **antes** dessa tecla (`AlinhadorModoEspera.devidas`).
     */
    fun aoResponder(devidasAntes: List<NotaEsperada>, resposta: RespostaDoAlinhador) {
        when (resposta) {
            RespostaDoAlinhador.Ignorado, RespostaDoAlinhador.Pendente -> Unit
            is RespostaDoAlinhador.NotaCerta -> texto = null
            is RespostaDoAlinhador.NotaErrada -> texto = teclaErrada(devidasAntes, resposta) ?: texto
            is RespostaDoAlinhador.Reavaliadas -> for (avaliada in resposta.avaliadas) aoResponder(avaliada.devidasAntes, avaliada.resposta)
        }
    }

    private fun teclaErrada(devidas: List<NotaEsperada>, errada: RespostaDoAlinhador.NotaErrada): String? {
        val daMao = devidas.firstOrNull { it.mao == errada.mao }
        // A nota que o aluno procura: a da mão que errou ou, se ela já tocou no passo, a que falta.
        val alvo = daMao ?: devidas.singleOrNull() ?: return null
        if (!errada.adiantada && (errada.nota - alvo.alturaMidi).mod(12) == 0) return textos.formatar(Texto.MAOS_CRUZADAS)
        val erradas = (erradasPorNota[alvo] ?: 0) + 1
        erradasPorNota[alvo] = erradas
        if (errada.adiantada) {
            return if (daMao != null) {
                textos.formatar(Texto.PULOU, "nota" to textos.nomeDaNota(daMao.alturaMidi))
            } else {
                textos.formatar(Texto.NAO_ESPEROU, "mao" to textos.nomeDaMao(errada.mao), "outra" to textos.nomeDaMao(outra(errada.mao)))
            }
        }
        if (erradas >= mostrarANotaAposErradas) return qualE(alvo)
        return textos.formatar(Texto.NOTA_ERRADA, "tocada" to textos.nomeDaTecla(errada.nota, alvo.alturaMidi))
    }

    private fun qualE(nota: NotaEsperada): String {
        val nome = textos.nomeDaNota(nota.alturaMidi)
        val dedo = nota.dedo ?: return textos.formatar(Texto.E_A_NOTA_SEM_DEDO, "nota" to nome)
        return if (maos == Maos.JUNTAS) {
            textos.formatar(Texto.E_A_NOTA_DA_MAO, "mao" to textos.nomeDaMao(nota.mao), "nota" to nome, "dedo" to dedo)
        } else {
            textos.formatar(Texto.E_A_NOTA, "nota" to nome, "dedo" to dedo)
        }
    }

    private fun outra(mao: Mao): Mao = if (mao == Mao.DIREITA) Mao.ESQUERDA else Mao.DIREITA
}
