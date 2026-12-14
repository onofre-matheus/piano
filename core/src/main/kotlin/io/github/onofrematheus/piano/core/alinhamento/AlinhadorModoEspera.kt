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
     * O evento não conta como nota: nota solta, pedal ou outro controle; a última tecla aceita de
     * uma mão tocada de novo (repetição); a mão que se reposiciona (a nota que ela acabou de tocar,
     * em outra oitava); tecla errada antes da primeira nota certa; ou qualquer evento depois de a
     * execução terminar.
     */
    data object Ignorado : RespostaDoAlinhador

    /**
     * Nota certa. Com [passoConcluido], todas as notas do passo foram tocadas e o alinhador passou
     * ao seguinte; com [terminou], aquele era o último passo. Com [mudouDeOitava], uma mão passou a
     * tocar em outra oitava: não é erro, só informação.
     *
     * Num passo das duas mãos com a mesma nota (em oitavas diferentes), a primeira tecla espera a
     * segunda: a resposta a ela é só "certa", e a mudança de oitava, se houver, vem na segunda.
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
     * Num passo das duas mãos com a mesma nota, entre a primeira e a segunda tecla, ainda não se sabe
     * de que mão é a primeira: [mao] e [adiantada] são um palpite, e o resultado usa a mão decidida
     * quando a segunda tecla chega.
     */
    data class NotaErrada(val nota: Int, val mao: Mao, val adiantada: Boolean) : RespostaDoAlinhador
}

/**
 * Onde o alinhador está dentro do grupo (no trecho "primeiro grupo × N", a repetição): o [passo], de 1
 * a [passos]. Nas mãos juntas, cada passo tem as notas das duas mãos.
 */
data class PosicaoNoGrupo(val passo: Int, val passos: Int)

/**
 * Alinhamento em modo espera (fases 1 a 3; PLANO §4, §6 e §7): o app espera a nota certa antes de
 * seguir. As regras e o porquê de cada uma estão em docs/decisoes/0004-alinhamento-modo-espera.md.
 *
 * É incremental: [receber] recebe um [MidiEvent] por vez e responde na hora. Quando [terminou],
 * [resultado] entrega a avaliação da execução. Só [MidiEvent.NotaLigada] conta.
 *
 * As notas com o mesmo `tempoEmBatidas` formam um passo (com as mãos juntas, a da direita e a da
 * esquerda, a da esquerda mais grave); o passo termina quando todas foram tocadas. Cada tecla é
 * conferida nesta ordem:
 * 1. **Par:** num passo das duas mãos com a mesma classe de altura nas duas notas pendentes, uma
 *    tecla dessa classe espera a segunda, que tem de ser outra; com as duas, a mais grave é da
 *    esquerda e a mais aguda da direita, em qualquer oitava.
 * 2. **Nota certa:** a tecla da nota pendente de uma mão, na oitava em que a mão está.
 * 3. **Mudança de oitava (B):** se uma só nota pendente tem a classe da tecla, e a esquerda continua
 *    abaixo da direita, a tecla é dela, e a mão passa a estar nessa oitava. Vale também para a
 *    primeira nota de cada mão e para a nota repetida na partitura.
 * 4. **Repetição (C):** a última tecla aceita de uma mão é ignorada.
 * 5. **Reposicionar:** a nota que a mão acabou de tocar, em outra oitava, é ignorada e muda a
 *    oitava da mão; a nota anterior passa a ter essa tecla. Depois de um par, uma tecla da classe
 *    dele refaz o par com as duas últimas teclas distintas dessa classe.
 * 6. **Antes de começar:** até a primeira nota certa, as outras teclas não custam nada.
 * 7. **Tecla errada (A e D):** é da mão cuja nota do passo (tocada ou pendente, na oitava da mão)
 *    está mais perto; empate pela última tecla de cada mão, depois a direita. Se a mão ainda deve a
 *    nota do passo, ela perde o acerto na primeira tentativa; senão, a próxima nota dela perde.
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

    /** O passo (índice em [passos]) de cada nota. */
    private val passoDaNota = IntArray(this.notas.size).also { passoDe ->
        passos.forEachIndexed { passo, indices -> indices.forEach { passoDe[it] = passo } }
    }

    /** A posição de cada passo dentro do grupo dele. */
    private val posicaoDoPasso: List<PosicaoNoGrupo> = run {
        val grupoDoPasso = passos.map { this.notas[it.first()].grupo }
        val porGrupo = passos.indices.groupBy { grupoDoPasso[it] }
        passos.indices.map { passo ->
            val doGrupo = porGrupo.getValue(grupoDoPasso[passo])
            PosicaoNoGrupo(doGrupo.indexOf(passo) + 1, doGrupo.size)
        }
    }

    private val maosDoExercicio: Set<Mao> = this.notas.mapTo(EnumSet.noneOf(Mao::class.java)) { it.mao }

    init {
        require(this.notas.isNotEmpty()) { "Execução sem notas esperadas" }
        for (passo in passos) {
            val tempo = this.notas[passo.first()].tempoEmBatidas
            val maos = passo.map { this.notas[it].mao }
            require(maos.toSet().size == maos.size) {
                "Mais de uma nota da mesma mão no tempo $tempo: o modo espera ainda não aceita acordes numa mão"
            }
            if (passo.size == 2) {
                val (esquerda, direita) = passo.map { this.notas[it] }.sortedBy { it.mao != Mao.ESQUERDA }
                require(esquerda.alturaMidi < direita.alturaMidi) {
                    "No tempo $tempo, a nota da mão esquerda (${esquerda.alturaMidi}) tem de estar abaixo da " +
                        "nota da direita (${direita.alturaMidi})"
                }
            }
        }
    }

    /** A tecla aceita para cada nota esperada; `null` enquanto ela não foi tocada. */
    private val toques = arrayOfNulls<Toque>(this.notas.size)
    private val perdeuAPrimeira = BooleanArray(this.notas.size)
    private val reposicionada = BooleanArray(this.notas.size)

    /** A diferença entre as mãos de cada passo limpo das duas mãos; `null` nos outros. */
    private val diferencaDoPasso = arrayOfNulls<Long>(passos.size)

    private val estados = EnumMap<Mao, EstadoDaMao>(Mao::class.java).apply { for (mao in Mao.entries) put(mao, EstadoDaMao()) }

    private var passoAtual = 0

    /** A execução começou: já houve uma nota certa (as teclas antes disso não contam). */
    var comecou = false
        private set
    private var notasErradas = 0
    private var teclasAntesDeComecar = 0
    private var repeticoesIgnoradas = 0
    private val mudancasDeOitava = mutableListOf<MudancaDeOitava>()

    /** Houve tecla errada ou reposicionamento desde o fim do passo anterior: o passo atual fica fora da sincronia. */
    private var passoSujo = false

    /** A primeira tecla de um par, esperando a segunda. */
    private var espera: Espera? = null

    /** O último par concluído, que ainda pode ser refeito até o passo seguinte receber uma tecla certa. */
    private var parConcluido: ParConcluido? = null

    /** Se o último passo já foi concluído. */
    val terminou: Boolean get() = passoAtual == passos.size

    /** O grupo (no trecho "primeiro grupo × N", a repetição) do passo atual; `null` depois de terminar. */
    val grupoAtual: Int? get() = passos.getOrNull(passoAtual)?.let { notas[it.first()].grupo }

    /** O passo atual dentro do grupo dele ("Nota 3 de 8" na tela Tocando); `null` depois de terminar. Só leitura. */
    val posicaoNoGrupo: PosicaoNoGrupo? get() = posicaoDoPasso.getOrNull(passoAtual)

    /**
     * As notas do passo atual que cada mão ainda deve, para o aviso da tela Tocando (vazia depois de
     * terminar): as que ainda não foram tocadas, menos, num par esperando a segunda tecla, a nota da
     * mão a que a primeira tecla provavelmente pertence (o mesmo palpite de
     * [RespostaDoAlinhador.NotaErrada.mao]; as duas notas do par continuam sem tecla). Só leitura.
     */
    val devidas: List<NotaEsperada>
        get() {
            val indices = passos.getOrNull(passoAtual).orEmpty().filter { toques[it] == null }
            val primeira = espera ?: return indices.map { notas[it] }
            val maoDaPrimeira = maoDaPrimeiraDoPar(primeira, indices)
            return indices.filter { notas[it].mao != maoDaPrimeira }.map { notas[it] }
        }

    /** Recebe o próximo evento do piano e diz, na hora, o que ele foi. */
    fun receber(evento: MidiEvent): RespostaDoAlinhador {
        if (evento !is MidiEvent.NotaLigada || terminou) return RespostaDoAlinhador.Ignorado
        val toque = Toque(evento.nota, evento.velocidade, evento.instanteNs)
        val tecla = toque.tecla
        val pendentes = passos[passoAtual].filter { toques[it] == null }

        if (pendentes.size == 2 && pendentes.all { mesmaClasse(tecla, notas[it].alturaMidi) }) return tocarNoPar(pendentes, toque)

        val certa = pendentes.firstOrNull { teclaNaOitavaDaMao(it) == tecla }
            ?: pendentes.singleOrNull { mesmaClasse(tecla, notas[it].alturaMidi) }?.takeIf { respeitaAsMaos(notas[it].mao, tecla) }
        if (certa != null) return concluirSePuder(registrar(certa, toque))

        if (eRepeticao(tecla)) {
            repeticoesIgnoradas++
            return RespostaDoAlinhador.Ignorado
        }
        if (reposicionar(tecla)) return RespostaDoAlinhador.Ignorado
        if (!comecou) {
            teclasAntesDeComecar++
            return RespostaDoAlinhador.Ignorado
        }
        val primeira = espera
        return if (primeira != null) erroNaEspera(tecla, pendentes, primeira) else notaErrada(tecla, pendentes)
    }

    /** O resultado da execução; só depois que ela [terminou]. */
    fun resultado(): ResultadoModoEspera {
        check(terminou) { "A execução ainda não terminou: faltam ${passos.size - passoAtual} passos" }
        return checkNotNull(resultadoAteAgora())
    }

    /**
     * O resultado das notas tocadas até agora, para guardar uma execução interrompida (o piano
     * desconectou, blocos se perderam), que não conta: só as notas já tocadas entram em
     * [ResultadoModoEspera.notas], e a sincronia, só dos passos concluídos. `null` se nenhuma nota foi
     * tocada. Depois de [terminou], é o mesmo que [resultado].
     */
    fun resultadoAteAgora(): ResultadoModoEspera? {
        val avaliadas = notas.indices.filter { toques[it] != null }.map { i ->
            val toque = checkNotNull(toques[i])
            NotaAvaliada(notas[i], !perdeuAPrimeira[i], toque.tecla, toque.forca, toque.instanteNs, reposicionada[i])
        }
        if (avaliadas.isEmpty()) return null
        return ResultadoModoEspera(
            notas = avaliadas,
            notasErradas = notasErradas,
            teclasAntesDeComecar = teclasAntesDeComecar,
            repeticoesIgnoradas = repeticoesIgnoradas,
            mudancasDeOitava = mudancasDeOitava.toList(),
            diferencasEntreAsMaosNs = diferencaDoPasso.filterNotNull(),
        )
    }

    /**
     * Uma tecla da classe das duas notas [pendentes] de um par. A primeira espera; com a segunda, a
     * mais grave vai para a nota mais grave (a da esquerda), e só então se sabe de que mão eram as
     * teclas erradas entre as duas.
     */
    private fun tocarNoPar(pendentes: List<Int>, toque: Toque): RespostaDoAlinhador {
        val primeira = espera
        if (primeira == null) {
            espera = Espera(toque)
            comecou = true
            parConcluido = null
            return RespostaDoAlinhador.NotaCerta(passoConcluido = false, terminou = false)
        }
        if (toque.tecla == primeira.toque.tecla) {
            repeticoesIgnoradas++
            return RespostaDoAlinhador.Ignorado
        }
        espera = null
        val (grave, aguda) = pendentes.sortedBy { notas[it].alturaMidi }
        val (toqueGrave, toqueAgudo) = listOf(primeira.toque, toque).sortedBy { it.tecla }
        val mudouAGrave = registrar(grave, toqueGrave)
        val mudouAAguda = registrar(aguda, toqueAgudo)

        val maoDaPrimeira = notas[if (primeira.toque === toqueGrave) grave else aguda].mao
        val notaDaSegunda = if (toque === toqueGrave) grave else aguda
        for (erro in primeira.erros) {
            // A mão da primeira tecla já tinha tocado quando errou; a da segunda ainda devia a nota.
            val dona = donaDaTecla(erro)
            val estado = estados.getValue(dona)
            if (dona == maoDaPrimeira) {
                estado.perdeAProxima = true
                estado.ultimaTeclaTocada = erro
            } else {
                perdeuAPrimeira[notaDaSegunda] = true
            }
        }
        val passo = passoAtual
        val resposta = concluirSePuder(mudouAGrave || mudouAAguda)
        parConcluido = ParConcluido(passo, ultimaTecla = toque.tecla)
        return resposta
    }

    /** Guarda o [toque] como o da [nota] e devolve se a mão mudou de oitava. */
    private fun registrar(nota: Int, toque: Toque): Boolean {
        val estado = estados.getValue(notas[nota].mao)
        toques[nota] = toque
        if (estado.perdeAProxima) {
            perdeuAPrimeira[nota] = true
            estado.perdeAProxima = false
        }
        estado.ultimaNota = nota
        estado.ultimaTeclaAceita = toque.tecla
        estado.ultimaTeclaTocada = toque.tecla
        comecou = true
        parConcluido = null
        return mudarDeslocamento(nota, toque.tecla)
    }

    /** A mão da [nota] passa a estar na oitava da [tecla]; devolve se a oitava mudou (e registra a mudança). */
    private fun mudarDeslocamento(nota: Int, tecla: Int): Boolean {
        val esperada = notas[nota]
        val estado = estados.getValue(esperada.mao)
        val novo = tecla - esperada.alturaMidi
        val antigo = estado.deslocamento
        estado.deslocamento = novo
        if (antigo == null || antigo == novo) return false
        mudancasDeOitava += MudancaDeOitava(esperada.mao, esperada.grupo, (novo - antigo) / 12)
        return true
    }

    /** Regra C: a última tecla aceita de uma mão. Depois de um par, também lembra a última tecla da classe dele. */
    private fun eRepeticao(tecla: Int): Boolean {
        if (estados.values.none { it.ultimaTeclaAceita == tecla }) return false
        parConcluido?.let { par -> if (mesmaClasse(tecla, classeDoPasso(par.passo))) par.ultimaTecla = tecla }
        return true
    }

    /**
     * A mão se reposiciona: depois de um par, uma tecla da classe dele refaz o par com a última tecla
     * dessa classe (a mais grave fica com a esquerda); senão, a tecla é a última nota aceita de uma
     * mão em outra oitava, e a esquerda continua abaixo da direita. Devolve se reposicionou.
     */
    private fun reposicionar(tecla: Int): Boolean {
        val par = parConcluido
        if (par != null && mesmaClasse(tecla, classeDoPasso(par.passo))) {
            val (grave, aguda) = passos[par.passo].sortedBy { notas[it].alturaMidi }
            val (teclaGrave, teclaAguda) = listOf(tecla, par.ultimaTecla).sorted()
            trocarTecla(grave, teclaGrave)
            trocarTecla(aguda, teclaAguda)
            par.ultimaTecla = tecla
            return true
        }
        val candidatas = estados.filterValues { estado -> estado.ultimaTeclaAceita?.let { mesmaClasse(tecla, it) } == true }
        val mao = when (candidatas.size) {
            0 -> return false
            1 -> candidatas.keys.single()
            else -> maisPerto(tecla, candidatas.mapValues { checkNotNull(it.value.ultimaTeclaAceita) })
        }
        if (!respeitaAsMaos(mao, tecla)) return false
        trocarTecla(checkNotNull(estados.getValue(mao).ultimaNota), tecla)
        return true
    }

    /**
     * A [nota], já tocada, passa a ter a [tecla] (a força e o instante continuam os do toque): sai da
     * força e o passo dela sai da sincronia, assim como o passo atual.
     */
    private fun trocarTecla(nota: Int, tecla: Int) {
        val antigo = checkNotNull(toques[nota])
        if (antigo.tecla == tecla) return
        toques[nota] = Toque(tecla, antigo.forca, antigo.instanteNs)
        reposicionada[nota] = true
        diferencaDoPasso[passoDaNota[nota]] = null
        passoSujo = true
        val estado = estados.getValue(notas[nota].mao)
        estado.ultimaTeclaAceita = tecla
        estado.ultimaTeclaTocada = tecla
        mudarDeslocamento(nota, tecla)
    }

    /**
     * Tecla errada entre a primeira e a segunda tecla de um par. Conta já no total, mas quem perde o
     * acerto só se decide com a segunda tecla. A resposta leva um palpite: a primeira tecla é da mão
     * cuja nota está mais perto dela, e a mão sem oitava conhecida está no mesmo deslocamento.
     */
    private fun erroNaEspera(tecla: Int, pendentes: List<Int>, primeira: Espera): RespostaDoAlinhador.NotaErrada {
        notasErradas++
        passoSujo = true
        primeira.erros += tecla
        val maoDaPrimeira = maoDaPrimeiraDoPar(primeira, pendentes)
        val notaDaPrimeira = pendentes.first { notas[it].mao == maoDaPrimeira }
        val palpite = primeira.toque.tecla - notas[notaDaPrimeira].alturaMidi
        fun deslocamentoDe(nota: Int): Int =
            if (nota == notaDaPrimeira) palpite else estados.getValue(notas[nota].mao).deslocamento ?: palpite
        val dona = maisPerto(tecla, pendentes.associate { notas[it].mao to notas[it].alturaMidi + deslocamentoDe(it) })
        val notaDaDona = pendentes.first { notas[it].mao == dona }
        return RespostaDoAlinhador.NotaErrada(tecla, dona, eAProximaNota(dona, tecla, deslocamentoDe(notaDaDona)))
    }

    /** O palpite de a que mão pertence a primeira tecla do par: a da nota [pendente][pendentes] mais perto dela. */
    private fun maoDaPrimeiraDoPar(primeira: Espera, pendentes: List<Int>): Mao =
        maisPerto(primeira.toque.tecla, pendentes.associate { notas[it].mao to referenciaPendente(it) })

    private fun notaErrada(tecla: Int, pendentes: List<Int>): RespostaDoAlinhador.NotaErrada {
        notasErradas++
        passoSujo = true
        val dona = donaDaTecla(tecla)
        val estado = estados.getValue(dona)
        val adiantada = eAProximaNota(dona, tecla, estado.deslocamento)
        val pendenteDaDona = pendentes.firstOrNull { notas[it].mao == dona }
        if (pendenteDaDona != null) perdeuAPrimeira[pendenteDaDona] = true else estado.perdeAProxima = true
        estado.ultimaTeclaTocada = tecla
        return RespostaDoAlinhador.NotaErrada(tecla, dona, adiantada)
    }

    /** Regra A: a mão cuja nota do passo atual (já tocada ou pendente, na oitava da mão) está mais perto da [tecla]. */
    private fun donaDaTecla(tecla: Int): Mao =
        maisPerto(tecla, passos[passoAtual].associate { notas[it].mao to (toques[it]?.tecla ?: referenciaPendente(it)) })

    /** A mão cuja referência está mais perto da [tecla]; empate (regra D): a última tecla da mão mais perto; depois, a direita. */
    private fun maisPerto(tecla: Int, referencias: Map<Mao, Int>): Mao = referencias.keys.minWith(
        compareBy<Mao>(
            { abs(tecla - referencias.getValue(it)) },
            { mao -> estados.getValue(mao).ultimaTeclaTocada?.let { abs(tecla - it) } ?: Int.MAX_VALUE },
            { if (it == Mao.DIREITA) 0 else 1 },
        ),
    )

    /** A tecla esperada para a [nota] pendente: na oitava da mão, ou na escrita se a mão ainda não tocou. */
    private fun referenciaPendente(nota: Int): Int = notas[nota].alturaMidi + (estados.getValue(notas[nota].mao).deslocamento ?: 0)

    private fun teclaNaOitavaDaMao(nota: Int): Int? = estados.getValue(notas[nota].mao).deslocamento?.let { notas[nota].alturaMidi + it }

    private fun classeDoPasso(passo: Int): Int = notas[passos[passo].first()].alturaMidi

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
            ?: estados.getValue(outra).ultimaTeclaAceita
            ?: return true
        return if (mao == Mao.ESQUERDA) tecla < referencia else tecla > referencia
    }

    /** Conclui o passo se todas as notas dele foram tocadas; o passo limpo das duas mãos entra na sincronia. */
    private fun concluirSePuder(mudouDeOitava: Boolean): RespostaDoAlinhador.NotaCerta {
        val passo = passos[passoAtual]
        if (passo.any { toques[it] == null }) {
            return RespostaDoAlinhador.NotaCerta(passoConcluido = false, terminou = false, mudouDeOitava = mudouDeOitava)
        }
        if (passo.size == 2 && !passoSujo && passo.none { perdeuAPrimeira[it] }) {
            val (a, b) = passo.map { checkNotNull(toques[it]).instanteNs }
            diferencaDoPasso[passoAtual] = abs(a - b)
        }
        passoSujo = false
        passoAtual++
        return RespostaDoAlinhador.NotaCerta(passoConcluido = true, terminou = terminou, mudouDeOitava = mudouDeOitava)
    }

    private fun mesmaClasse(tecla: Int, altura: Int): Boolean = (tecla - altura) % 12 == 0

    /** Uma tecla abaixada: a nota MIDI, a força (velocidade) e o instante. */
    private class Toque(val tecla: Int, val forca: Int, val instanteNs: Long)

    /** O que o alinhador sabe de uma mão. */
    private class EstadoDaMao {
        /** Onde a mão está: tecla tocada menos nota escrita (múltiplo de 12); `null` até a primeira nota dela. */
        var deslocamento: Int? = null

        /** A última nota aceita da mão (índice em [notas]) e a tecla dela. */
        var ultimaNota: Int? = null
        var ultimaTeclaAceita: Int? = null

        /** A última tecla atribuída à mão, certa ou errada: onde ela está, para o desempate (regra D). */
        var ultimaTeclaTocada: Int? = null

        /** A mão errou depois de tocar a nota do passo: a próxima nota dela perde o acerto na primeira. */
        var perdeAProxima = false
    }

    /** A primeira tecla de um par, esperando a segunda, e as teclas erradas que vieram entre as duas. */
    private class Espera(val toque: Toque) {
        val erros = mutableListOf<Int>()
    }

    /** Um par concluído no [passo], que ainda pode ser refeito, e a última tecla da classe dele tocada desde então. */
    private class ParConcluido(val passo: Int, var ultimaTecla: Int)

    companion object {
        /**
         * A versão das regras deste alinhador, guardada com cada execução salva
         * (docs/decisoes/0005-execucoes-salvas.md). **Suba o número** sempre que uma mudança fizer os
         * mesmos eventos darem outro [ResultadoModoEspera]: as execuções gravadas com uma versão
         * menor podem ser recalculadas a partir dos eventos brutos.
         *
         * 1: as regras do ADR 0004 (par das mãos juntas, nota certa, B, C, reposicionar, antes de
         * começar, A e D; força pela regra E; sincronia só dos passos limpos).
         */
        const val VERSAO_DAS_REGRAS = 1
    }
}
