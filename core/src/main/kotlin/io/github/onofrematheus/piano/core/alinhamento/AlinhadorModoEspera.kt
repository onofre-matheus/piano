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
     * Depois de uma tecla errada, o aluno seguiu tocando o trecho mais adiante, e esta tecla pode ser
     * de uma ressincronia: a resposta a ela fica para depois, e o aviso não muda. A sequência termina
     * numa [NotaCerta] com `ressincronizou` (o alinhador passou a acompanhar o aluno) ou, se quebrar,
     * as respostas guardadas saem em [Reavaliadas].
     */
    data object Pendente : RespostaDoAlinhador

    /**
     * Nota certa. Com [passoConcluido], todas as notas do passo foram tocadas e o alinhador passou
     * ao seguinte; com [terminou], aquele era o último passo. Com [mudouDeOitava], uma mão passou a
     * tocar em outra oitava: não é erro, só informação. Com [ressincronizou], a tecla completou uma
     * sequência [Pendente]: o alinhador pulou os passos perdidos e está no passo seguinte ao último da
     * sequência.
     *
     * Num passo das duas mãos com a mesma nota (em oitavas diferentes), a primeira tecla espera a
     * segunda: a resposta a ela é só "certa", e a mudança de oitava, se houver, vem na segunda.
     */
    data class NotaCerta(
        val passoConcluido: Boolean,
        val terminou: Boolean,
        val mudouDeOitava: Boolean = false,
        val ressincronizou: Boolean = false,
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

    /**
     * Respostas que estavam [pendentes][Pendente] e já se decidiram (a sequência quebrou, ou elas vieram
     * antes da sequência que ressincronizou), em ordem, com a resposta a esta tecla no fim
     * ([avaliadas]). São as da espera estrita, dadas como se cada tecla acabasse de chegar: as teclas
     * de uma sequência que quebrou contam como erradas, como antes. Nenhuma delas é [Reavaliadas].
     */
    data class Reavaliadas(val avaliadas: List<Reavaliada>) : RespostaDoAlinhador
}

/**
 * Uma tecla [reavaliada][RespostaDoAlinhador.Reavaliadas]: as notas que cada mão devia antes dela
 * ([AlinhadorModoEspera.devidas], para o aviso) e a [resposta] a ela.
 */
data class Reavaliada(val devidasAntes: List<NotaEsperada>, val resposta: RespostaDoAlinhador)

/**
 * Quando o modo espera ressincroniza (decisão do professor, docs/decisoes/0004-alinhamento-modo-espera.md):
 * depois de uma tecla errada no passo devido, o aluno que toca, em ordem e sem tecla errada,
 * [aposPassos] passos seguidos do trecho, começando de 1 a [atePassosPerdidos] passos adiante, passa
 * a ser acompanhado. Os números vêm do `progression.json` (`ressincronizar_apos_passos` e
 * `ressincronizar_ate_passos_perdidos`).
 */
data class RegraDeRessincronia(val aposPassos: Int, val atePassosPerdidos: Int) {
    init {
        require(aposPassos >= 1) { "ressincronizar_apos_passos deve ser pelo menos 1: $aposPassos" }
        require(atePassosPerdidos >= 1) { "ressincronizar_ate_passos_perdidos deve ser pelo menos 1: $atePassosPerdidos" }
    }
}

/**
 * Onde o alinhador está dentro do grupo (no trecho "primeiro grupo × N", a repetição): o [passo], de 1
 * a [passos]. Nas mãos juntas, cada passo tem as notas das duas mãos.
 */
data class PosicaoNoGrupo(val passo: Int, val passos: Int)

/**
 * Alinhamento em modo espera (fases 1 a 3; PLANO §4, §6 e §7): o app espera a nota certa antes de
 * seguir, mas acompanha o aluno que erra e segue em frente (a ressincronia). As regras e o porquê de
 * cada uma estão em docs/decisoes/0004-alinhamento-modo-espera.md.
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
 * **Ressincronia ([RegraDeRessincronia]):** a espera estrita acima recebe toda tecla. Depois de uma
 * tecla errada no passo devido (que não seja o último), uma tecla que é a nota de um dos próximos
 * passos começa uma sequência [pendente][RespostaDoAlinhador.Pendente], conferida pelas mesmas regras
 * numa cópia em que o aluno pulou até lá. Se ela completar os passos pedidos sem tecla errada, e a
 * espera estrita tiver errado nesse meio, os passos pulados ficam perdidos (as notas ainda devidas
 * neles perdem o acerto) e o alinhador segue dali; se quebrar, as respostas da espera estrita às
 * teclas dela saem, em ordem ([RespostaDoAlinhador.Reavaliadas]).
 *
 * Por enquanto, cada passo tem no máximo uma nota de cada mão (acordes numa mão ficam para as
 * músicas). Não há relógio: o instante de cada nota é o `instanteNs` do evento.
 *
 * Tem estado: use uma instância por execução, chamada sempre pela mesma thread.
 */
class AlinhadorModoEspera(notas: List<NotaEsperada>, private val ressincronia: RegraDeRessincronia) {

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

    /** A espera estrita: recebe todas as teclas, na hora. É o que vale enquanto nenhuma candidata ressincroniza. */
    private var principal = Estado()

    /** As hipóteses de que o aluno seguiu adiante depois de errar, enquanto alguma está viva. */
    private val candidatas = mutableListOf<Candidata>()

    /** As respostas da espera estrita que ainda não foram dadas (as de teclas a partir do começo de uma candidata viva). */
    private val adiadas = ArrayDeque<Adiada>()

    /** Quantas teclas (notas ligadas) já chegaram: o índice da próxima. */
    private var teclasRecebidas = 0L

    /** Se o último passo já foi concluído. */
    val terminou: Boolean get() = principal.terminou

    /** A execução começou: já houve uma nota certa (as teclas antes disso não contam). */
    val comecou: Boolean get() = principal.comecou

    /** O grupo (no trecho "primeiro grupo × N", a repetição) do passo atual; `null` depois de terminar. */
    val grupoAtual: Int? get() = passos.getOrNull(principal.passoAtual)?.let { notas[it.first()].grupo }

    /** O passo atual dentro do grupo dele ("Nota 3 de 8" na tela Tocando); `null` depois de terminar. Só leitura. */
    val posicaoNoGrupo: PosicaoNoGrupo? get() = posicaoDoPasso.getOrNull(principal.passoAtual)

    /**
     * As notas do passo atual que cada mão ainda deve, para o aviso da tela Tocando (vazia depois de
     * terminar): as que ainda não foram tocadas, menos, num par esperando a segunda tecla, a nota da
     * mão a que a primeira tecla provavelmente pertence (o mesmo palpite de
     * [RespostaDoAlinhador.NotaErrada.mao]; as duas notas do par continuam sem tecla). Só leitura.
     */
    val devidas: List<NotaEsperada> get() = principal.devidas()

    /**
     * Recebe o próximo evento do piano e diz, na hora, o que ele foi.
     *
     * A espera estrita recebe toda tecla. No passo devido (que não seja o último), uma tecla que ela
     * acha errada, ou, depois de uma errada no passo, uma que ela ignora (no Hanon, a nota seguinte
     * pode repetir a última tecla aceita), abre uma candidata se for a nota de um dos próximos passos
     * (até [RegraDeRessincronia.atePassosPerdidos] adiante): uma cópia em que o aluno pulou até lá. A
     * candidata sai na primeira tecla errada; a que completa [RegraDeRessincronia.aposPassos] passos
     * (ou chega ao fim) ressincroniza se a espera estrita errou desde que ela começou; senão, sai, e a
     * espera estrita, que não perdeu nada, continua.
     *
     * A primeira tecla errada no passo tem a resposta na hora, e conta como errada mesmo que comece a
     * sequência (a adiantada: "Pulou o mi."). Enquanto há candidata viva, as respostas da espera
     * estrita às teclas seguintes ficam [pendentes][RespostaDoAlinhador.Pendente] e saem, em ordem,
     * quando já não há candidata que as tire ([RespostaDoAlinhador.Reavaliadas]).
     */
    fun receber(evento: MidiEvent): RespostaDoAlinhador {
        if (evento !is MidiEvent.NotaLigada || terminou) return RespostaDoAlinhador.Ignorado
        val toque = Toque(evento.nota, evento.velocidade, evento.instanteNs)
        val indice = teclasRecebidas++
        val devidasAntes = devidas

        val antes = principal
        principal = antes.copiar()
        val resposta = principal.receber(toque)
        val errou = resposta is RespostaDoAlinhador.NotaErrada
        candidatas.retainAll { it.receber(toque) }
        // Abre candidatas a tecla errada no passo devido e, depois de um erro nele, também a que a espera
        // estrita ignora (no Hanon, a nota seguinte ao passo errado pode repetir a última tecla aceita).
        val podeAbrir = errou || (antes.errouNoPasso && resposta !is RespostaDoAlinhador.NotaCerta)
        if (podeAbrir && antes.podeRessincronizar()) {
            // A tecla errada que abre a espera (a primeira no passo) aparece na hora e conta como errada,
            // mesmo que comece a sequência; as seguintes ficam pendentes.
            val abriu = errou && !antes.errouNoPasso
            candidatas += inicios(antes.passoAtual).map { Candidata(indice, antes.ramo(it, contarUmErro = abriu), adiaDesde = if (abriu) indice + 1 else indice) }
                .filter { it.comecar(toque) }
        }
        if (errou) candidatas.forEach { it.principalErrou = true }

        candidatas.removeAll { it.completou && !it.principalErrou }
        val vencedora = candidatas.filter { it.completou }.minWithOrNull(compareBy({ it.estado.notasPerdidas }, { it.adiaDesde }))
        if (principal.terminou && vencedora == null) candidatas.clear()

        val atual = Adiada(indice, Reavaliada(devidasAntes, resposta))
        if (vencedora != null) {
            // As teclas antes da vencedora estão nela (a espera estrita já as tinha recebido); as dela, não.
            val reveladas = adiadas.filter { it.indice < vencedora.adiaDesde }
            adiadas.clear()
            candidatas.clear()
            principal = vencedora.estado
            val certa = RespostaDoAlinhador.NotaCerta(
                passoConcluido = true,
                terminou = principal.terminou,
                mudouDeOitava = vencedora.mudouDeOitava,
                ressincronizou = true,
            )
            return emOrdem(reveladas, Reavaliada(devidasAntes, certa))
        }
        val primeiraViva = candidatas.minOfOrNull { it.adiaDesde } ?: Long.MAX_VALUE
        if (indice >= primeiraViva) {
            adiadas.addLast(atual)
            return emOrdem(revelar(primeiraViva), Reavaliada(devidasAntes, RespostaDoAlinhador.Pendente))
        }
        return emOrdem(revelar(primeiraViva), atual.reavaliada)
    }

    /** As respostas adiadas das teclas antes da [primeiraViva] candidata: já não há hipótese que as tire. */
    private fun revelar(primeiraViva: Long): List<Adiada> = buildList {
        while (adiadas.isNotEmpty() && adiadas.first().indice < primeiraViva) add(adiadas.removeFirst())
    }

    /** A resposta a uma tecla: as [reveladas] (de teclas anteriores), em ordem, e no fim a [daTecla]. */
    private fun emOrdem(reveladas: List<Adiada>, daTecla: Reavaliada): RespostaDoAlinhador =
        if (reveladas.isEmpty()) daTecla.resposta else RespostaDoAlinhador.Reavaliadas(reveladas.map { it.reavaliada } + daTecla)

    /** Os passos em que uma sequência pode começar, depois de um erro no passo [passo]. */
    private fun inicios(passo: Int): IntRange = passo + 1..minOf(passo + ressincronia.atePassosPerdidos, passos.lastIndex)

    /** O resultado da execução; só depois que ela [terminou]. */
    fun resultado(): ResultadoModoEspera {
        check(terminou) { "A execução ainda não terminou: faltam ${passos.size - principal.passoAtual} passos" }
        return checkNotNull(resultadoAteAgora())
    }

    /**
     * O resultado das notas tocadas até agora, para guardar uma execução interrompida (o piano
     * desconectou, blocos se perderam), que não conta: só as notas já tocadas (e as perdidas numa
     * ressincronia) entram em [ResultadoModoEspera.notas], e a sincronia, só dos passos concluídos. A
     * primeira tecla de um par que esperava a segunda entra como a nota da mão mais perto dela. É o da
     * espera estrita: uma ressincronia que ainda não se completou fica de fora. `null` se a execução
     * não [comecou]. Depois de [terminou], é o mesmo que [resultado].
     */
    fun resultadoAteAgora(): ResultadoModoEspera? = principal.copiar().apply { resolverEspera() }.resultado()

    /** A resposta da espera estrita a uma tecla, guardada até não haver candidata que a tire. */
    private class Adiada(val indice: Long, val reavaliada: Reavaliada)

    /**
     * A hipótese de que o aluno pulou até o passo inicial do [estado], aberta na tecla de índice
     * [indice] (a primeira da sequência). As respostas da espera estrita às teclas a partir de
     * [adiaDesde] ficam adiadas enquanto ela vive (a tecla errada que abriu a espera, não).
     */
    private inner class Candidata(val indice: Long, val estado: Estado, val adiaDesde: Long) {
        private val inicio = estado.passoAtual

        var mudouDeOitava = false
            private set

        /** A espera estrita achou tecla errada desde que esta candidata começou. */
        var principalErrou = false

        /** Ressincronizar pede os passos da regra ou, perto do fim, até o último. */
        val completou: Boolean get() = estado.passoAtual >= minOf(inicio + ressincronia.aposPassos, passos.size)

        /** A primeira tecla da sequência tem de ser uma nota do passo inicial. */
        fun comecar(toque: Toque): Boolean = aceitar(estado.receber(toque), primeira = true)

        /** Recebe a próxima tecla; devolve se a candidata continua viva (sem tecla errada). */
        fun receber(toque: Toque): Boolean = aceitar(estado.receber(toque), primeira = false)

        private fun aceitar(resposta: RespostaDoAlinhador, primeira: Boolean): Boolean {
            if (resposta is RespostaDoAlinhador.NotaCerta) {
                if (resposta.mudouDeOitava) mudouDeOitava = true
                return true
            }
            return !primeira && resposta !is RespostaDoAlinhador.NotaErrada
        }
    }

    /**
     * Tudo o que o alinhador sabe de uma execução, com a espera estrita (sem ressincronia), e que pode
     * ser copiado: a ressincronia confere cada começo possível numa cópia.
     */
    private inner class Estado {
        /** A tecla aceita para cada nota esperada; `null` enquanto ela não foi tocada. */
        val toques = arrayOfNulls<Toque>(notas.size)
        val perdeuAPrimeira = BooleanArray(notas.size)
        val reposicionada = BooleanArray(notas.size)

        /** A nota ficou para trás numa ressincronia: não foi tocada e perdeu o acerto. */
        val perdida = BooleanArray(notas.size)

        /** A diferença entre as mãos de cada passo limpo das duas mãos; `null` nos outros. */
        val diferencaDoPasso = arrayOfNulls<Long>(passos.size)

        val estados = EnumMap<Mao, EstadoDaMao>(Mao::class.java).apply { for (mao in Mao.entries) put(mao, EstadoDaMao()) }

        var passoAtual = 0
        var comecou = false
        var notasErradas = 0
        var teclasAntesDeComecar = 0
        var repeticoesIgnoradas = 0
        val mudancasDeOitava = mutableListOf<MudancaDeOitava>()
        val ressincronias = mutableListOf<Ressincronia>()

        /** Houve tecla errada ou reposicionamento desde o fim do passo anterior: o passo atual fica fora da sincronia. */
        var passoSujo = false

        /** O passo atual recebeu uma tecla errada: pode haver ressincronia. */
        var errouNoPasso = false

        /** A primeira tecla de um par, esperando a segunda. */
        var espera: Espera? = null

        /** O último par concluído, que ainda pode ser refeito até o passo seguinte receber uma tecla certa. */
        var parConcluido: ParConcluido? = null

        val terminou: Boolean get() = passoAtual == passos.size

        fun copiar(): Estado {
            val copia = Estado()
            toques.copyInto(copia.toques)
            perdeuAPrimeira.copyInto(copia.perdeuAPrimeira)
            reposicionada.copyInto(copia.reposicionada)
            perdida.copyInto(copia.perdida)
            diferencaDoPasso.copyInto(copia.diferencaDoPasso)
            for ((mao, estado) in estados) copia.estados[mao] = estado.copiar()
            copia.passoAtual = passoAtual
            copia.comecou = comecou
            copia.notasErradas = notasErradas
            copia.teclasAntesDeComecar = teclasAntesDeComecar
            copia.repeticoesIgnoradas = repeticoesIgnoradas
            copia.mudancasDeOitava += mudancasDeOitava
            copia.ressincronias += ressincronias
            copia.passoSujo = passoSujo
            copia.errouNoPasso = errouNoPasso
            copia.espera = espera?.copiar()
            copia.parConcluido = parConcluido?.copiar()
            return copia
        }

        /** Quantas notas ficaram para trás nas ressincronias. */
        val notasPerdidas: Int get() = perdida.count { it }

        /** Depois de começar, uma tecla errada no passo atual, que não é o último, pode levar a uma ressincronia. */
        fun podeRessincronizar(): Boolean = comecou && passoAtual < passos.lastIndex

        /**
         * Uma cópia em que o aluno pulou até o passo [inicio]: as notas ainda devidas do passo atual
         * até antes do [inicio] ficam perdidas (a primeira tecla de um par fica com a mão mais perto
         * dela), a ressincronia fica registrada, e as teclas erradas de antes não tiram o acerto das
         * notas seguintes (só o das perdidas). O primeiro passo da sequência fica fora da sincronia.
         * Com [contarUmErro], a primeira tecla da sequência também conta como errada: foi a que abriu a
         * espera (a adiantada), e o aviso já a mostrou.
         */
        fun ramo(inicio: Int, contarUmErro: Boolean = false): Estado {
            val ramo = copiar()
            if (contarUmErro) ramo.notasErradas++
            ramo.resolverEspera()
            val perdidas = (passoAtual until inicio).flatMap { passos[it] }.filter { ramo.toques[it] == null }
            for (nota in perdidas) {
                ramo.perdida[nota] = true
                ramo.perdeuAPrimeira[nota] = true
            }
            val posicao = posicaoDoPasso[passoAtual]
            ramo.ressincronias += Ressincronia(notas[passos[passoAtual].first()].grupo, posicao.passo, inicio - passoAtual, perdidas.size)
            for (estado in ramo.estados.values) estado.perdeAProxima = false
            ramo.passoAtual = inicio
            ramo.passoSujo = true
            ramo.errouNoPasso = false
            ramo.parConcluido = null
            return ramo
        }

        /** A primeira tecla de um par esperando a segunda passa a ser a nota da mão mais perto dela. */
        fun resolverEspera() {
            val primeira = espera ?: return
            espera = null
            val pendentes = passos[passoAtual].filter { toques[it] == null }
            val mao = maoDaPrimeiraDoPar(primeira, pendentes)
            registrar(pendentes.first { notas[it].mao == mao }, primeira.toque)
        }

        /** O resultado do que foi tocado até agora; `null` se nenhuma nota foi tocada. */
        fun resultado(): ResultadoModoEspera? {
            val avaliadas = notas.indices.filter { toques[it] != null || perdida[it] }.map { i ->
                val toque = toques[i]
                if (toque == null) {
                    NotaAvaliada.perdida(notas[i])
                } else {
                    NotaAvaliada(notas[i], !perdeuAPrimeira[i], toque.tecla, toque.forca, toque.instanteNs, reposicionada[i])
                }
            }
            if (avaliadas.isEmpty()) return null
            return ResultadoModoEspera(
                notas = avaliadas,
                notasErradas = notasErradas,
                teclasAntesDeComecar = teclasAntesDeComecar,
                repeticoesIgnoradas = repeticoesIgnoradas,
                mudancasDeOitava = mudancasDeOitava.toList(),
                diferencasEntreAsMaosNs = diferencaDoPasso.filterNotNull(),
                ressincronias = ressincronias.toList(),
            )
        }

        fun devidas(): List<NotaEsperada> {
            val indices = passos.getOrNull(passoAtual).orEmpty().filter { toques[it] == null }
            val primeira = espera ?: return indices.map { notas[it] }
            val maoDaPrimeira = maoDaPrimeiraDoPar(primeira, indices)
            return indices.filter { notas[it].mao != maoDaPrimeira }.map { notas[it] }
        }

        /** Uma tecla, com a espera estrita. */
        fun receber(toque: Toque): RespostaDoAlinhador {
            if (terminou) return RespostaDoAlinhador.Ignorado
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
            errouNoPasso = true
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
            errouNoPasso = true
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
            errouNoPasso = false
            passoAtual++
            return RespostaDoAlinhador.NotaCerta(passoConcluido = true, terminou = terminou, mudouDeOitava = mudouDeOitava)
        }
    }

    private fun classeDoPasso(passo: Int): Int = notas[passos[passo].first()].alturaMidi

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

        fun copiar(): EstadoDaMao = EstadoDaMao().also {
            it.deslocamento = deslocamento
            it.ultimaNota = ultimaNota
            it.ultimaTeclaAceita = ultimaTeclaAceita
            it.ultimaTeclaTocada = ultimaTeclaTocada
            it.perdeAProxima = perdeAProxima
        }
    }

    /** A primeira tecla de um par, esperando a segunda, e as teclas erradas que vieram entre as duas. */
    private class Espera(val toque: Toque) {
        val erros = mutableListOf<Int>()

        fun copiar(): Espera = Espera(toque).also { it.erros += erros }
    }

    /** Um par concluído no [passo], que ainda pode ser refeito, e a última tecla da classe dele tocada desde então. */
    private class ParConcluido(val passo: Int, var ultimaTecla: Int) {
        fun copiar(): ParConcluido = ParConcluido(passo, ultimaTecla)
    }

    companion object {
        /**
         * A versão das regras deste alinhador, guardada com cada execução salva
         * (docs/decisoes/0005-execucoes-salvas.md). **Suba o número** sempre que uma mudança fizer os
         * mesmos eventos darem outro [ResultadoModoEspera]: as execuções gravadas com uma versão
         * menor podem ser recalculadas a partir dos eventos brutos.
         *
         * 1: as regras do ADR 0004 (par das mãos juntas, nota certa, B, C, reposicionar, antes de
         * começar, A e D; força pela regra E; sincronia só dos passos limpos).
         * 2: a ressincronia (PR #6, decisão do professor): o aluno que erra e segue é acompanhado, e as
         * notas puladas ficam perdidas ([Ressincronia]).
         */
        const val VERSAO_DAS_REGRAS = 2
    }
}
