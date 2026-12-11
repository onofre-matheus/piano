package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.NotaEsperada
import java.util.EnumMap
import kotlin.math.abs

/** O que o [AlinhadorModoEspera] responde, na hora, a cada evento (para o aviso discreto da tela Tocando). */
sealed interface RespostaDoAlinhador {

    /**
     * O evento não conta: nota solta, pedal ou outro controle, uma tecla já aceita no passo atual
     * tocada de novo, ou qualquer evento depois de a execução terminar.
     */
    data object Ignorado : RespostaDoAlinhador

    /**
     * Nota certa. Com [passoConcluido], todas as notas do passo foram tocadas e o alinhador passou
     * ao seguinte; com [terminou], aquele era o último passo.
     */
    data class NotaCerta(val passoConcluido: Boolean, val terminou: Boolean) : RespostaDoAlinhador

    /** A tecla [nota] não é nenhuma das que o passo atual ainda espera. */
    data class NotaErrada(val nota: Int) : RespostaDoAlinhador
}

/**
 * Alinhamento em modo espera (fases 1 a 3; PLANO §4, §6 e §7; ADR 0004): o app espera a nota
 * certa antes de seguir.
 *
 * É incremental: [receber] recebe um [MidiEvent] por vez e responde na hora. Quando [terminou],
 * [resultado] entrega a avaliação da execução.
 *
 * Regras:
 * - **Passos:** as notas esperadas com o mesmo `tempoEmBatidas` formam um passo (com as mãos
 *   juntas, a nota da mão direita e a da esquerda). O passo termina quando todas as notas dele
 *   foram tocadas, em qualquer ordem; então começa o seguinte.
 * - **Eventos:** só [MidiEvent.NotaLigada] conta. Nota solta e controles (pedal) são ignorados;
 *   assim, notas e pedais "sem par" depois de o cabo cair e voltar não atrapalham. Tocar de novo
 *   uma tecla já aceita no passo atual também é ignorado, não é erro.
 * - **Nota errada:** qualquer outra nota ligada enquanto o passo está pendente, inclusive uma nota
 *   do passo seguinte tocada antes da hora. A nota esperada pendente mais próxima em altura (com o
 *   deslocamento de oitava da mão, ou 0 enquanto ele não é conhecido) perde o acerto na primeira
 *   tentativa; empatadas, perdem as duas.
 * - **Acerto na primeira tentativa:** a nota foi tocada sem que nenhuma nota errada tivesse sido
 *   atribuída a ela antes.
 * - **Oitava tolerante:** até a primeira nota de uma mão ser acertada, vale a mesma nota em
 *   qualquer oitava; o deslocamento (múltiplo de 12) fica fixo para essa mão pelo resto da
 *   execução. Quando uma tecla serve às duas mãos (no primeiro passo das mãos juntas, a mesma nota
 *   em oitavas diferentes), a decisão espera a segunda tecla, que tem de ser outra: a mais grave
 *   fica com a mão cuja nota esperada é mais grave (a esquerda). É a atribuição que deixa cada
 *   tecla mais perto da sua nota esperada, qualquer que seja a ordem em que as mãos chegam. Uma
 *   nota errada nesse meio-tempo conta para a nota que ficar com a segunda tecla.
 *
 * Por enquanto, cada passo tem no máximo uma nota de cada mão (acordes numa mão ficam para as
 * músicas). Não há relógio: o instante de cada nota é o `instanteNs` do evento.
 *
 * Tem estado: use uma instância por execução, chamada sempre pela mesma thread.
 */
class AlinhadorModoEspera(notas: List<NotaEsperada>) {

    private val notas: List<NotaEsperada> = notas.toList()

    /** Índices em [notas] de cada passo, em ordem de tempo. */
    private val passos: List<List<Int>> =
        this.notas.indices.groupBy { this.notas[it].tempoEmBatidas }.toSortedMap().values.toList()

    init {
        require(this.notas.isNotEmpty()) { "Execução sem notas esperadas" }
        for (passo in passos) {
            val maos = passo.map { this.notas[it].mao }
            require(maos.toSet().size == maos.size) {
                "Mais de uma nota da mesma mão no tempo ${this.notas[passo.first()].tempoEmBatidas}: " +
                    "o modo espera ainda não aceita acordes numa mão"
            }
        }
    }

    /** A tecla aceita para cada nota esperada; `null` enquanto ela não foi tocada. */
    private val toques = arrayOfNulls<Toque>(this.notas.size)
    private val perdeuAPrimeira = BooleanArray(this.notas.size)
    private val deslocamentoDaMao = EnumMap<Mao, Int>(Mao::class.java)
    private var passoAtual = 0
    private var notasErradas = 0

    /** Tecla que serve às duas mãos, esperando a segunda tecla para saber de qual mão é. */
    private var toqueSemMao: Toque? = null

    /** Se houve nota errada depois do [toqueSemMao]: ela conta para a nota que ficar com a segunda tecla. */
    private var errouDepoisDoToqueSemMao = false

    /** Se o último passo já foi concluído. */
    val terminou: Boolean get() = passoAtual == passos.size

    /** O grupo (no trecho "primeiro grupo × N", a repetição) do passo atual; `null` depois de terminar. */
    val grupoAtual: Int? get() = passos.getOrNull(passoAtual)?.let { notas[it.first()].grupo }

    /** Recebe o próximo evento do piano e diz, na hora, o que ele foi. */
    fun receber(evento: MidiEvent): RespostaDoAlinhador {
        if (evento !is MidiEvent.NotaLigada || terminou) return RespostaDoAlinhador.Ignorado
        val tecla = evento.nota
        val passo = passos[passoAtual]
        if (passo.any { toques[it]?.tecla == tecla } || toqueSemMao?.tecla == tecla) return RespostaDoAlinhador.Ignorado

        val pendentes = passo.filter { toques[it] == null }
        val candidatas = pendentes.filter { aceita(it, tecla) }
        if (candidatas.isEmpty()) return notaErrada(tecla, pendentes)

        val toque = Toque(tecla, evento.velocidade, evento.instanteNs)
        val comOitavaConhecida = candidatas.filter { notas[it].mao in deslocamentoDaMao }
        when {
            candidatas.size == 1 -> atribuir(candidatas.single(), toque)
            // A mão que já tem a oitava fixa casa a tecla exata; a outra só a classe de altura.
            comOitavaConhecida.isNotEmpty() -> atribuir(comOitavaConhecida.first(), toque)
            else -> {
                val primeiro = toqueSemMao
                if (primeiro == null) {
                    toqueSemMao = toque
                    return RespostaDoAlinhador.NotaCerta(passoConcluido = false, terminou = false)
                }
                decidirAsMaos(candidatas, primeiro, toque)
            }
        }
        return concluirSePuder()
    }

    /** O resultado da execução; só depois que ela [terminou]. */
    fun resultado(): ResultadoModoEspera {
        check(terminou) { "A execução ainda não terminou: faltam ${passos.size - passoAtual} passos" }
        val avaliadas = notas.indices.map { i ->
            val toque = checkNotNull(toques[i])
            NotaAvaliada(notas[i], !perdeuAPrimeira[i], toque.tecla, toque.forca, toque.instanteNs)
        }
        return ResultadoModoEspera(avaliadas, notasErradas)
    }

    private fun aceita(nota: Int, tecla: Int): Boolean {
        val esperada = notas[nota]
        val deslocamento = deslocamentoDaMao[esperada.mao]
        return if (deslocamento != null) {
            tecla == esperada.alturaMidi + deslocamento
        } else {
            (tecla - esperada.alturaMidi) % 12 == 0
        }
    }

    private fun atribuir(nota: Int, toque: Toque) {
        toques[nota] = toque
        val mao = notas[nota].mao
        if (mao !in deslocamentoDaMao) deslocamentoDaMao[mao] = toque.tecla - notas[nota].alturaMidi
    }

    /**
     * As [candidatas] (uma nota de cada mão, as duas sem oitava conhecida e com a mesma classe de
     * altura) recebem as duas teclas: a mais grave vai para a nota esperada mais grave.
     */
    private fun decidirAsMaos(candidatas: List<Int>, primeiro: Toque, segundo: Toque) {
        val (esperadaGrave, esperadaAguda) = candidatas.sortedBy { notas[it].alturaMidi }
        val (toqueGrave, toqueAgudo) = listOf(primeiro, segundo).sortedBy { it.tecla }
        if (errouDepoisDoToqueSemMao) {
            perdeuAPrimeira[if (segundo === toqueGrave) esperadaGrave else esperadaAguda] = true
        }
        atribuir(esperadaGrave, toqueGrave)
        atribuir(esperadaAguda, toqueAgudo)
        toqueSemMao = null
        errouDepoisDoToqueSemMao = false
    }

    private fun notaErrada(tecla: Int, pendentes: List<Int>): RespostaDoAlinhador {
        notasErradas++
        if (toqueSemMao != null) {
            // As pendentes são as duas notas que esperam a segunda tecla.
            errouDepoisDoToqueSemMao = true
        } else {
            val distancia = pendentes.associateWith { abs(tecla - teclaEsperada(it)) }
            val menor = distancia.values.min()
            for ((nota, d) in distancia) if (d == menor) perdeuAPrimeira[nota] = true
        }
        return RespostaDoAlinhador.NotaErrada(tecla)
    }

    /** A tecla esperada para a [nota]: a altura escrita mais o deslocamento da mão (0 enquanto não é conhecido). */
    private fun teclaEsperada(nota: Int): Int = notas[nota].alturaMidi + (deslocamentoDaMao[notas[nota].mao] ?: 0)

    private fun concluirSePuder(): RespostaDoAlinhador {
        if (passos[passoAtual].any { toques[it] == null }) {
            return RespostaDoAlinhador.NotaCerta(passoConcluido = false, terminou = false)
        }
        passoAtual++
        return RespostaDoAlinhador.NotaCerta(passoConcluido = true, terminou = terminou)
    }

    /** Uma tecla abaixada: a nota MIDI, a força (velocidade) e o instante. */
    private class Toque(val tecla: Int, val forca: Int, val instanteNs: Long)
}
