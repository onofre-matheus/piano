package io.github.onofrematheus.piano.core.midi

/** Quanto esperar antes da nova tentativa automática, depois de uma falha ao abrir o aparelho. */
const val ATRASO_DA_NOVA_TENTATIVA_MS = 1_000L

/** O que o adaptador de MIDI do `:app` observou no Android. */
sealed interface EntradaDaConexao {

    /** O app começou a ouvir, ou um aparelho foi conectado. [aparelhos] é a lista atual. */
    data class AparelhosMudaram(val aparelhos: List<AparelhoMidi>) : EntradaDaConexao

    /**
     * O aparelho [id] foi removido. [aparelhos] é a lista atual, que às vezes ainda traz o
     * removido; a máquina o ignora.
     */
    data class Removido(val id: Int, val aparelhos: List<AparelhoMidi>) : EntradaDaConexao

    /** O aparelho [id] foi aberto e a porta de saída dele já está ligada ao app. */
    data class Abriu(val id: Int) : EntradaDaConexao

    /** O Android não deixou abrir o aparelho [id] ou a porta dele. */
    data class FalhouAoAbrir(val id: Int) : EntradaDaConexao

    /** Chegou a hora da nova tentativa agendada. [aparelhos] é a lista atual. */
    data class NovaTentativa(val aparelhos: List<AparelhoMidi>) : EntradaDaConexao

    /** O celular não oferece MIDI. */
    data object MidiIndisponivel : EntradaDaConexao
}

/** O que o adaptador deve fazer, na ordem da lista. */
sealed interface AcaoDaConexao {

    /** Abrir o aparelho [id] e ligar o app à porta de saída dele. */
    data class Abrir(val id: Int) : AcaoDaConexao

    /** Fechar a porta e o aparelho [id]. */
    data class Fechar(val id: Int) : AcaoDaConexao

    /** Mandar [EntradaDaConexao.NovaTentativa] daqui a [ATRASO_DA_NOVA_TENTATIVA_MS]. */
    data object AgendarNovaTentativa : AcaoDaConexao
}

/** Resultado de uma entrada: a máquina seguinte e as ações a executar. */
data class PassoDaConexao(val maquina: MaquinaDeConexao, val acoes: List<AcaoDaConexao>)

/**
 * Máquina de estados da conexão com o piano, pura e imutável: recebe [EntradaDaConexao] e devolve
 * a máquina seguinte e as [AcaoDaConexao] para o `:app` executar.
 *
 * Regras:
 * - Abre o aparelho de [escolherDispositivo] (só USB) quando não há nenhum aberto nem abrindo.
 *   Com um aparelho aberto, fica com ele até ele ser removido.
 * - Resposta atrasada de um aparelho que já não importa (removido enquanto abria): se ele abriu,
 *   manda fechar; se falhou, ignora. Aviso repetido de que o aparelho já aberto abriu: ignora (a
 *   conexão viva continua).
 * - Falha ao abrir: [EstadoDoPiano.FalhaAoAbrir] e **uma** nova tentativa automática. Um novo aviso
 *   de aparelho conectado ([EntradaDaConexao.AparelhosMudaram]) sempre tenta de novo e devolve a
 *   nova tentativa automática.
 * - Remover o aparelho aberto, ou o que falhou, mostra [EstadoDoPiano.Desconectado], que fica até
 *   um piano voltar.
 * - Sem MIDI no celular é definitivo.
 */
class MaquinaDeConexao private constructor(
    val estado: EstadoDoPiano,
    /** Aparelho sendo aberto agora. */
    private val abrindo: AparelhoMidi?,
    /** Aparelho aberto, de onde o app está ouvindo. */
    private val aberto: AparelhoMidi?,
    /** Aparelho cuja abertura falhou por último (enquanto o estado mostra a falha). */
    private val comFalha: AparelhoMidi?,
    /** Se ainda cabe uma nova tentativa automática depois de uma falha. */
    private val podeTentarDeNovo: Boolean,
) {
    constructor() : this(EstadoDoPiano.NenhumPiano, null, null, null, true)

    fun apos(entrada: EntradaDaConexao): PassoDaConexao {
        if (estado == EstadoDoPiano.SemSuporteMidi) return semAcoes()
        return when (entrada) {
            EntradaDaConexao.MidiIndisponivel ->
                PassoDaConexao(copia(estado = EstadoDoPiano.SemSuporteMidi), emptyList())
            is EntradaDaConexao.AparelhosMudaram -> copia(podeTentarDeNovo = true).escolher(entrada.aparelhos)
            is EntradaDaConexao.NovaTentativa -> escolher(entrada.aparelhos)
            is EntradaDaConexao.Removido -> aoRemover(entrada.id, entrada.aparelhos)
            is EntradaDaConexao.Abriu -> aoAbrir(entrada.id)
            is EntradaDaConexao.FalhouAoAbrir -> aoFalhar(entrada.id)
        }
    }

    private fun escolher(aparelhos: List<AparelhoMidi>, antes: List<AcaoDaConexao> = emptyList()): PassoDaConexao {
        if (aberto != null || abrindo != null) return PassoDaConexao(this, antes)
        val escolhido = escolherDispositivo(aparelhos) ?: return PassoDaConexao(this, antes)
        return PassoDaConexao(copia(abrindo = escolhido), antes + AcaoDaConexao.Abrir(escolhido.id))
    }

    private fun aoAbrir(id: Int): PassoDaConexao {
        // Aviso repetido do aparelho que já está aberto: a conexão viva continua, nada a fazer.
        // O adaptador fecha só o objeto recém-aberto, sem trocar o que já estava ouvindo.
        if (aberto?.id == id) return semAcoes()
        val alvo = abrindo
        if (alvo == null || alvo.id != id) {
            // Já não importa (foi removido enquanto abria): fecha.
            return PassoDaConexao(this, listOf(AcaoDaConexao.Fechar(id)))
        }
        val conectado = copia(
            estado = EstadoDoPiano.Conectado(alvo.nomeExibido()),
            abrindo = null,
            aberto = alvo,
            comFalha = null,
            podeTentarDeNovo = true,
        )
        return PassoDaConexao(conectado, emptyList())
    }

    private fun aoFalhar(id: Int): PassoDaConexao {
        val alvo = abrindo
        if (alvo == null || alvo.id != id) return semAcoes() // falha de quem já não importa
        val acoes = if (podeTentarDeNovo) listOf(AcaoDaConexao.AgendarNovaTentativa) else emptyList()
        val falhou = copia(
            estado = EstadoDoPiano.FalhaAoAbrir(alvo.nomeExibido()),
            abrindo = null,
            comFalha = alvo,
            podeTentarDeNovo = false,
        )
        return PassoDaConexao(falhou, acoes)
    }

    private fun aoRemover(id: Int, aparelhos: List<AparelhoMidi>): PassoDaConexao {
        val eraAberto = aberto?.takeIf { it.id == id }
        val eraComFalha = comFalha?.takeIf { it.id == id && estado is EstadoDoPiano.FalhaAoAbrir }
        val novoEstado = when {
            eraAberto != null -> EstadoDoPiano.Desconectado(eraAberto.nomeExibido())
            eraComFalha != null -> EstadoDoPiano.Desconectado(eraComFalha.nomeExibido())
            else -> estado
        }
        val depois = copia(
            estado = novoEstado,
            abrindo = abrindo?.takeIf { it.id != id },
            aberto = aberto?.takeIf { it.id != id },
            comFalha = comFalha?.takeIf { it.id != id },
        )
        val fechar = if (eraAberto != null) listOf<AcaoDaConexao>(AcaoDaConexao.Fechar(id)) else emptyList()
        // Se houver outro piano que sirva, passa a ouvi-lo.
        return depois.escolher(aparelhos.filter { it.id != id }, fechar)
    }

    private fun semAcoes() = PassoDaConexao(this, emptyList())

    private fun copia(
        estado: EstadoDoPiano = this.estado,
        abrindo: AparelhoMidi? = this.abrindo,
        aberto: AparelhoMidi? = this.aberto,
        comFalha: AparelhoMidi? = this.comFalha,
        podeTentarDeNovo: Boolean = this.podeTentarDeNovo,
    ) = MaquinaDeConexao(estado, abrindo, aberto, comFalha, podeTentarDeNovo)
}
