package io.github.onofrematheus.piano.core.alinhamento

import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.model.Mao
import io.github.onofrematheus.piano.core.model.NotaEsperada
import java.util.EnumMap
import java.util.EnumSet
import kotlin.math.abs

/** O que o [AlinhadorModoEspera] responde, na hora, a cada evento (para o aviso discreto da tela Tocando). */
sealed interface RespostaDoAlinhador {

    /**
     * O evento não conta: nota solta, pedal ou outro controle; a última tecla aceita de uma mão
     * tocada de novo (repetição); tecla errada antes da primeira nota certa; ou qualquer evento
     * depois de a execução terminar.
     */
    data object Ignorado : RespostaDoAlinhador

    /**
     * Nota certa. Com [passoConcluido], todas as notas do passo foram tocadas e o alinhador passou
     * ao seguinte; com [terminou], aquele era o último passo. Com [mudouDeOitava], a mão passou a
     * tocar em outra oitava: não é erro, só informação.
     */
    data class NotaCerta(
        val passoConcluido: Boolean,
        val terminou: Boolean,
        val mudouDeOitava: Boolean = false,
    ) : RespostaDoAlinhador

    /**
     * A tecla [nota] está errada e foi atribuída à [mao]. Com [adiantada], ela é a próxima nota
     * dessa mão, tocada antes da hora; continua sendo erro.
     *
     * No primeiro passo das mãos juntas, entre a primeira e a segunda tecla, ainda não se sabe de
     * que mão é a primeira: [mao] e [adiantada] são um palpite, e o resultado usa a mão decidida
     * quando a segunda tecla chega.
     */
    data class NotaErrada(val nota: Int, val mao: Mao, val adiantada: Boolean) : RespostaDoAlinhador
}

/**
 * Alinhamento em modo espera (fases 1 a 3; PLANO §4, §6 e §7): o app espera a nota certa antes de
 * seguir. As regras e o porquê de cada uma estão em docs/decisoes/0004-alinhamento-modo-espera.md.
 *
 * É incremental: [receber] recebe um [MidiEvent] por vez e responde na hora. Quando [terminou],
 * [resultado] entrega a avaliação da execução.
 *
 * - **Passos:** as notas esperadas com o mesmo `tempoEmBatidas` formam um passo (com as mãos
 *   juntas, a nota da mão direita e a da esquerda). O passo termina quando todas as notas dele
 *   foram tocadas, em qualquer ordem; então começa o seguinte. Só [MidiEvent.NotaLigada] conta.
 * - **Começo:** a execução começa na primeira nota certa. Teclas erradas antes dela não custam
 *   nada: são ignoradas e contadas à parte ([ResultadoModoEspera.teclasAntesDeComecar]).
 * - **Oitava:** a primeira nota de cada mão vale em qualquer oitava e diz onde a mão está (o
 *   deslocamento da mão, um múltiplo de 12). No primeiro passo das mãos juntas, a mesma nota serve
 *   às duas mãos; a decisão espera a segunda tecla, que tem de ser outra: a mais grave fica com a
 *   mão esquerda.
 * - **Nota certa:** a tecla da nota pendente da mão, na oitava em que a mão está.
 * - **Repetição (regra C):** a última tecla aceita de uma mão, tocada de novo antes de essa mão
 *   tocar a nota seguinte, é ignorada e contada à parte. Se a nota pendente da mão for a mesma
 *   tecla (nota repetida na partitura), ela conta como essa nota.
 * - **Dona da tecla errada (regra A):** a mão cuja nota esperada no passo atual (já tocada ou
 *   pendente, na oitava em que a mão está) fica mais perto em altura; com uma mão no passo, é
 *   dela. Empate (regra D): fica com a mão cuja última tecla está mais perto; persistindo, a
 *   direita. Se a dona ainda deve a nota do passo, essa nota perde o acerto na primeira
 *   tentativa; se já tocou, a próxima nota dela perde. Uma tecla nunca tira o acerto de mais de
 *   uma nota. Se a tecla é a próxima nota da dona, a resposta diz que foi adiantada.
 * - **Mudança de oitava (regra B):** a tecla da dona com a mesma classe de altura da nota pendente
 *   dela, em outra oitava, é aceita como certa, e a mão passa a estar nessa oitava. Não é erro: o
 *   resultado registra a mudança ([ResultadoModoEspera.mudancasDeOitava]). Com as duas mãos no
 *   exercício, só vale se a esquerda continuar abaixo da direita; senão é nota errada.
 * - **Sincronia:** nos passos com as duas mãos e sem tecla errada entre os dois toques, guarda a
 *   diferença entre os instantes das mãos ([ResultadoModoEspera.diferencasEntreAsMaosNs]).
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

    private val maosDoExercicio: Set<Mao> = this.notas.mapTo(EnumSet.noneOf(Mao::class.java)) { it.mao }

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

    /** Onde cada mão está: tecla tocada menos nota escrita (múltiplo de 12). Sem valor até a primeira nota da mão. */
    private val deslocamento = EnumMap<Mao, Int>(Mao::class.java)
    private val ultimaTeclaAceita = EnumMap<Mao, Int>(Mao::class.java)

    /** A última tecla atribuída a cada mão, certa ou errada: onde a mão está, para o desempate. */
    private val ultimaTeclaTocada = EnumMap<Mao, Int>(Mao::class.java)

    /** Mãos que erraram depois de tocar a nota do passo: a próxima nota delas perde o acerto na primeira. */
    private val perdeAProxima = EnumSet.noneOf(Mao::class.java)

    private var passoAtual = 0
    private var comecou = false
    private var notasErradas = 0
    private var teclasAntesDeComecar = 0
    private var repeticoesIgnoradas = 0
    private val mudancasDeOitava = mutableListOf<MudancaDeOitava>()
    private val diferencasEntreAsMaosNs = mutableListOf<Long>()

    /** Se houve tecla errada no passo atual depois do primeiro toque dele: o passo fica fora da sincronia. */
    private var errouNoPasso = false

    /** Tecla que serve às duas mãos, esperando a segunda tecla para saber de qual mão é. */
    private var toqueSemMao: Toque? = null

    /** Teclas erradas depois do [toqueSemMao]: a dona de cada uma só é decidida com a segunda tecla. */
    private val errosSemMao = mutableListOf<Int>()

    /** Se o último passo já foi concluído. */
    val terminou: Boolean get() = passoAtual == passos.size

    /** O grupo (no trecho "primeiro grupo × N", a repetição) do passo atual; `null` depois de terminar. */
    val grupoAtual: Int? get() = passos.getOrNull(passoAtual)?.let { notas[it.first()].grupo }

    /** Recebe o próximo evento do piano e diz, na hora, o que ele foi. */
    fun receber(evento: MidiEvent): RespostaDoAlinhador {
        if (evento !is MidiEvent.NotaLigada || terminou) return RespostaDoAlinhador.Ignorado
        val toque = Toque(evento.nota, evento.velocidade, evento.instanteNs)
        val tecla = toque.tecla
        val pendentes = passos[passoAtual].filter { toques[it] == null }

        // A tecla da nota pendente, na oitava em que a mão está. Vem antes da repetição: uma nota
        // repetida na partitura conta como a nota seguinte.
        val certa = pendentes.firstOrNull { teclaNaOitavaDaMao(it) == tecla }
        if (certa != null) return aceitar(certa, toque)

        if (tecla in ultimaTeclaAceita.values || tecla == toqueSemMao?.tecla) {
            repeticoesIgnoradas++
            return RespostaDoAlinhador.Ignorado
        }

        // Primeira nota de uma mão: a classe de altura, em qualquer oitava.
        val primeiras = pendentes.filter {
            notas[it].mao !in deslocamento && mesmaClasse(tecla, notas[it].alturaMidi) && respeitaAsMaos(notas[it].mao, tecla)
        }
        when (primeiras.size) {
            1 -> return aceitar(primeiras.single(), toque)
            2 -> return esperarOuDecidirAsMaos(primeiras, toque)
        }

        if (!comecou) {
            teclasAntesDeComecar++
            return RespostaDoAlinhador.Ignorado
        }
        if (toqueSemMao != null) return erroAntesDeDecidirAsMaos(tecla, pendentes)

        val dona = donaDaTecla(tecla)
        val pendenteDaDona = pendentes.firstOrNull { notas[it].mao == dona }
        if (pendenteDaDona != null && mesmaClasse(tecla, notas[pendenteDaDona].alturaMidi) && respeitaAsMaos(dona, tecla)) {
            return aceitar(pendenteDaDona, toque) // a mão mudou de oitava
        }
        return notaErrada(tecla, dona, pendenteDaDona)
    }

    /** O resultado da execução; só depois que ela [terminou]. */
    fun resultado(): ResultadoModoEspera {
        check(terminou) { "A execução ainda não terminou: faltam ${passos.size - passoAtual} passos" }
        val avaliadas = notas.indices.map { i ->
            val toque = checkNotNull(toques[i])
            NotaAvaliada(notas[i], !perdeuAPrimeira[i], toque.tecla, toque.forca, toque.instanteNs)
        }
        return ResultadoModoEspera(
            notas = avaliadas,
            notasErradas = notasErradas,
            teclasAntesDeComecar = teclasAntesDeComecar,
            repeticoesIgnoradas = repeticoesIgnoradas,
            mudancasDeOitava = mudancasDeOitava.toList(),
            diferencasEntreAsMaosNs = diferencasEntreAsMaosNs.toList(),
        )
    }

    private fun aceitar(nota: Int, toque: Toque): RespostaDoAlinhador.NotaCerta = concluirSePuder(registrar(nota, toque))

    /** Guarda o [toque] como o da [nota] e devolve se a mão mudou de oitava. */
    private fun registrar(nota: Int, toque: Toque): Boolean {
        val esperada = notas[nota]
        val mao = esperada.mao
        toques[nota] = toque
        if (perdeAProxima.remove(mao)) perdeuAPrimeira[nota] = true
        ultimaTeclaAceita[mao] = toque.tecla
        ultimaTeclaTocada[mao] = toque.tecla
        comecou = true
        val novo = toque.tecla - esperada.alturaMidi
        val antigo = deslocamento.put(mao, novo)
        if (antigo == null || antigo == novo) return false
        mudancasDeOitava += MudancaDeOitava(mao, esperada.grupo, (novo - antigo) / 12)
        return true
    }

    /**
     * As [candidatas] (uma nota de cada mão, as duas sem oitava conhecida e com a mesma classe de
     * altura) servem à tecla. A primeira tecla espera; com a segunda, a mais grave vai para a nota
     * esperada mais grave, e só então se sabe de que mão eram as teclas erradas entre as duas.
     */
    private fun esperarOuDecidirAsMaos(candidatas: List<Int>, toque: Toque): RespostaDoAlinhador.NotaCerta {
        val primeiro = toqueSemMao
        if (primeiro == null) {
            toqueSemMao = toque
            comecou = true
            return RespostaDoAlinhador.NotaCerta(passoConcluido = false, terminou = false)
        }
        val (esperadaGrave, esperadaAguda) = candidatas.sortedBy { notas[it].alturaMidi }
        val (toqueGrave, toqueAgudo) = listOf(primeiro, toque).sortedBy { it.tecla }
        toqueSemMao = null
        registrar(esperadaGrave, toqueGrave)
        registrar(esperadaAguda, toqueAgudo)

        val maoDoPrimeiro = notas[if (primeiro === toqueGrave) esperadaGrave else esperadaAguda].mao
        val notaDoSegundo = if (toque === toqueGrave) esperadaGrave else esperadaAguda
        for (erro in errosSemMao) {
            // A mão da primeira tecla já tinha tocado quando errou; a da segunda ainda devia a nota.
            val dona = donaDaTecla(erro)
            if (dona == maoDoPrimeiro) {
                perdeAProxima += dona
                ultimaTeclaTocada[dona] = erro
            } else {
                perdeuAPrimeira[notaDoSegundo] = true
            }
        }
        if (errosSemMao.isNotEmpty()) errouNoPasso = true
        errosSemMao.clear()
        return concluirSePuder(mudouDeOitava = false)
    }

    /**
     * Tecla errada entre a primeira e a segunda tecla do primeiro passo das mãos juntas. Conta já
     * no total, mas quem perde o acerto só se decide com a segunda tecla. A resposta leva um
     * palpite: a primeira tecla é da mão cuja nota escrita está mais perto, e a outra mão está no
     * mesmo deslocamento.
     */
    private fun erroAntesDeDecidirAsMaos(tecla: Int, pendentes: List<Int>): RespostaDoAlinhador.NotaErrada {
        notasErradas++
        errosSemMao += tecla
        val primeiro = checkNotNull(toqueSemMao)
        val notaDoPrimeiro = maisPerto(primeiro.tecla, pendentes.associate { notas[it].mao to notas[it].alturaMidi })
            .let { mao -> pendentes.first { notas[it].mao == mao } }
        val palpite = primeiro.tecla - notas[notaDoPrimeiro].alturaMidi
        val referencias = pendentes.associate { notas[it].mao to if (it == notaDoPrimeiro) primeiro.tecla else notas[it].alturaMidi + palpite }
        val dona = maisPerto(tecla, referencias)
        return RespostaDoAlinhador.NotaErrada(tecla, dona, eAProximaNota(dona, tecla, palpite))
    }

    private fun notaErrada(tecla: Int, dona: Mao, pendenteDaDona: Int?): RespostaDoAlinhador.NotaErrada {
        notasErradas++
        if (passos[passoAtual].any { toques[it] != null }) errouNoPasso = true
        val adiantada = eAProximaNota(dona, tecla, deslocamento[dona])
        if (pendenteDaDona != null) perdeuAPrimeira[pendenteDaDona] = true else perdeAProxima += dona
        ultimaTeclaTocada[dona] = tecla
        return RespostaDoAlinhador.NotaErrada(tecla, dona, adiantada)
    }

    /** Regra A: a mão cuja nota do passo atual (já tocada ou pendente, na oitava da mão) está mais perto da [tecla]. */
    private fun donaDaTecla(tecla: Int): Mao =
        maisPerto(tecla, passos[passoAtual].associate { notas[it].mao to (toques[it]?.tecla ?: referenciaPendente(it)) })

    /** A mão cuja referência está mais perto da [tecla]; empate (regra D): a última tecla da mão mais perto; depois, a direita. */
    private fun maisPerto(tecla: Int, referencias: Map<Mao, Int>): Mao = referencias.keys.minWith(
        compareBy<Mao>(
            { abs(tecla - referencias.getValue(it)) },
            { mao -> ultimaTeclaTocada[mao]?.let { abs(tecla - it) } ?: Int.MAX_VALUE },
            { if (it == Mao.DIREITA) 0 else 1 },
        ),
    )

    /** A tecla esperada para a [nota] pendente: na oitava da mão, ou na escrita se a mão ainda não tocou. */
    private fun referenciaPendente(nota: Int): Int = notas[nota].alturaMidi + (deslocamento[notas[nota].mao] ?: 0)

    private fun teclaNaOitavaDaMao(nota: Int): Int? = deslocamento[notas[nota].mao]?.let { notas[nota].alturaMidi + it }

    /**
     * Se a [tecla] é a próxima nota da [mao] depois do passo atual: com o [deslocamento] da mão,
     * a tecla exata; sem ele, a mesma classe de altura.
     */
    private fun eAProximaNota(mao: Mao, tecla: Int, deslocamento: Int?): Boolean {
        for (passo in passoAtual + 1 until passos.size) {
            val proxima = passos[passo].firstOrNull { notas[it].mao == mao } ?: continue
            val altura = notas[proxima].alturaMidi
            return if (deslocamento != null) tecla == altura + deslocamento else mesmaClasse(tecla, altura)
        }
        return false
    }

    /**
     * Com as duas mãos no exercício, a esquerda tem de ficar abaixo da direita. A referência da
     * outra mão é a tecla dela no passo atual (tocada, ou esperada na oitava dela) ou, se ela não
     * está no passo, a última tecla aceita dela.
     */
    private fun respeitaAsMaos(mao: Mao, tecla: Int): Boolean {
        val outra = if (mao == Mao.DIREITA) Mao.ESQUERDA else Mao.DIREITA
        if (outra !in maosDoExercicio) return true
        val notaDaOutra = passos[passoAtual].firstOrNull { notas[it].mao == outra }
        val referencia = notaDaOutra?.let { toques[it]?.tecla ?: teclaNaOitavaDaMao(it) }
            ?: ultimaTeclaAceita[outra]
            ?: return true
        return if (mao == Mao.ESQUERDA) tecla < referencia else tecla > referencia
    }

    private fun concluirSePuder(mudouDeOitava: Boolean): RespostaDoAlinhador.NotaCerta {
        val passo = passos[passoAtual]
        if (passo.any { toques[it] == null }) {
            return RespostaDoAlinhador.NotaCerta(passoConcluido = false, terminou = false, mudouDeOitava = mudouDeOitava)
        }
        if (passo.size == 2 && !errouNoPasso) {
            val (a, b) = passo.map { checkNotNull(toques[it]).instanteNs }
            diferencasEntreAsMaosNs += abs(a - b)
        }
        errouNoPasso = false
        passoAtual++
        return RespostaDoAlinhador.NotaCerta(passoConcluido = true, terminou = terminou, mudouDeOitava = mudouDeOitava)
    }

    private fun mesmaClasse(tecla: Int, altura: Int): Boolean = (tecla - altura) % 12 == 0

    /** Uma tecla abaixada: a nota MIDI, a força (velocidade) e o instante. */
    private class Toque(val tecla: Int, val forca: Int, val instanteNs: Long)
}
