package io.github.onofrematheus.piano.core.midi

import io.github.onofrematheus.piano.core.midi.AcaoDaConexao.Abrir
import io.github.onofrematheus.piano.core.midi.AcaoDaConexao.AgendarNovaTentativa
import io.github.onofrematheus.piano.core.midi.AcaoDaConexao.Fechar
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao.Abriu
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao.AparelhosMudaram
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao.FalhouAoAbrir
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao.MidiIndisponivel
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao.NovaTentativa
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao.Removido
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.Conectado
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.Desconectado
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.FalhaAoAbrir
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.NenhumPiano
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano.SemSuporteMidi
import kotlin.test.Test
import kotlin.test.assertEquals

class MaquinaDeConexaoTest {

    private val piano = usb(id = 7, nome = "Roland Digital Piano")
    private val outroPiano = usb(id = 9, nome = "Yamaha P-125")

    private fun usb(id: Int, nome: String?) = AparelhoMidi(id, nome, null, null, portasDeSaida = 1, usb = true)

    /** Passa as entradas pela máquina, guardando o estado e as ações da última. */
    private class Roteiro {
        var maquina = MaquinaDeConexao()
        val estado get() = maquina.estado

        fun entra(entrada: EntradaDaConexao): List<AcaoDaConexao> {
            val passo = maquina.apos(entrada)
            maquina = passo.maquina
            return passo.acoes
        }
    }

    /** Roteiro com o [piano] já conectado. */
    private fun conectado(): Roteiro = Roteiro().apply {
        entra(AparelhosMudaram(listOf(piano)))
        entra(Abriu(piano.id))
    }

    @Test
    fun `comeca sem piano e, sem aparelhos, nao faz nada`() {
        val roteiro = Roteiro()

        assertEquals(NenhumPiano, roteiro.estado)
        assertEquals(emptyList(), roteiro.entra(AparelhosMudaram(emptyList())))
        assertEquals(NenhumPiano, roteiro.estado)
    }

    @Test
    fun `abre o piano USB e mostra conectado quando ele abre`() {
        val roteiro = Roteiro()

        assertEquals(listOf<AcaoDaConexao>(Abrir(7)), roteiro.entra(AparelhosMudaram(listOf(piano))))
        assertEquals(NenhumPiano, roteiro.estado) // só conectado depois de abrir de fato
        assertEquals(emptyList(), roteiro.entra(Abriu(7)))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `ignora aparelhos que nao sao USB`() {
        val deOutroApp = AparelhoMidi(3, "Sintetizador de outro app", null, null, portasDeSaida = 1, usb = false)
        val roteiro = Roteiro()

        assertEquals(emptyList(), roteiro.entra(AparelhosMudaram(listOf(deOutroApp))))
        assertEquals(NenhumPiano, roteiro.estado)
    }

    @Test
    fun `piano sem nome aparece conectado sem nome`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(usb(4, nome = null))))
        roteiro.entra(Abriu(4))

        assertEquals(Conectado(null), roteiro.estado)
    }

    @Test
    fun `dois avisos de aparelho seguidos abrem uma vez so`() {
        val roteiro = Roteiro()

        assertEquals(listOf<AcaoDaConexao>(Abrir(7)), roteiro.entra(AparelhosMudaram(listOf(piano))))
        assertEquals(emptyList(), roteiro.entra(AparelhosMudaram(listOf(piano))))
        assertEquals(emptyList(), roteiro.entra(AparelhosMudaram(listOf(piano, outroPiano))))
    }

    @Test
    fun `com um piano aberto, fica com ele quando chega outro`() {
        val roteiro = conectado()

        assertEquals(emptyList(), roteiro.entra(AparelhosMudaram(listOf(piano, outroPiano))))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `remover o piano aberto fecha e avisa a desconexao`() {
        val roteiro = conectado()

        assertEquals(listOf<AcaoDaConexao>(Fechar(7)), roteiro.entra(Removido(7, emptyList())))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `lista que ainda traz o removido nao o reabre`() {
        val roteiro = conectado()

        assertEquals(listOf<AcaoDaConexao>(Fechar(7)), roteiro.entra(Removido(7, listOf(piano))))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `remover o piano aberto passa para outro piano USB, se houver`() {
        val roteiro = conectado()

        assertEquals(listOf(Fechar(7), Abrir(9)), roteiro.entra(Removido(7, listOf(piano, outroPiano))))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
        roteiro.entra(Abriu(9))
        assertEquals(Conectado("Yamaha P-125"), roteiro.estado)
    }

    @Test
    fun `o aviso de desconectado fica ate um piano voltar, e o piano volta sozinho`() {
        val roteiro = conectado()
        roteiro.entra(Removido(7, emptyList()))

        roteiro.entra(AparelhosMudaram(emptyList()))
        roteiro.entra(Removido(42, emptyList())) // outro aparelho qualquer
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)

        val pianoDeVolta = usb(id = 12, nome = "Roland Digital Piano") // o Android dá um id novo
        assertEquals(listOf<AcaoDaConexao>(Abrir(12)), roteiro.entra(AparelhosMudaram(listOf(pianoDeVolta))))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
        roteiro.entra(Abriu(12))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `removido enquanto abria, o aviso atrasado de que abriu manda fechar`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))

        assertEquals(emptyList(), roteiro.entra(Removido(7, emptyList())))
        assertEquals(NenhumPiano, roteiro.estado) // nunca chegou a aparecer como conectado
        assertEquals(listOf<AcaoDaConexao>(Fechar(7)), roteiro.entra(Abriu(7)))
        assertEquals(NenhumPiano, roteiro.estado)
    }

    @Test
    fun `removido enquanto abria, a falha atrasada e ignorada`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(Removido(7, emptyList()))

        assertEquals(emptyList(), roteiro.entra(FalhouAoAbrir(7)))
        assertEquals(NenhumPiano, roteiro.estado)
    }

    @Test
    fun `removido enquanto abria, passa a abrir outro piano`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano, outroPiano)))

        assertEquals(listOf<AcaoDaConexao>(Abrir(9)), roteiro.entra(Removido(7, listOf(outroPiano))))
        assertEquals(listOf<AcaoDaConexao>(Fechar(7)), roteiro.entra(Abriu(7))) // atrasado
        assertEquals(emptyList(), roteiro.entra(Abriu(9)))
        assertEquals(Conectado("Yamaha P-125"), roteiro.estado)
    }

    @Test
    fun `aviso de que abriu um aparelho que ninguem pediu manda fechar`() {
        val roteiro = conectado()

        assertEquals(listOf<AcaoDaConexao>(Fechar(30)), roteiro.entra(Abriu(30)))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `aviso repetido de que abriu o piano ja aberto nao fecha a conexao viva`() {
        val roteiro = conectado()

        assertEquals(emptyList(), roteiro.entra(Abriu(piano.id)))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
        // E o piano continua sendo o aberto: removê-lo ainda manda fechar.
        assertEquals(listOf<AcaoDaConexao>(Fechar(piano.id)), roteiro.entra(Removido(piano.id, emptyList())))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `falha ao abrir mostra a falha e agenda uma nova tentativa`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))

        assertEquals(listOf<AcaoDaConexao>(AgendarNovaTentativa), roteiro.entra(FalhouAoAbrir(7)))
        assertEquals(FalhaAoAbrir("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `a nova tentativa abre de novo e, se der certo, conecta`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))

        assertEquals(listOf<AcaoDaConexao>(Abrir(7)), roteiro.entra(NovaTentativa(listOf(piano))))
        assertEquals(FalhaAoAbrir("Roland Digital Piano"), roteiro.estado) // até abrir de fato
        roteiro.entra(Abriu(7))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `a nova tentativa automatica e uma so`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))
        roteiro.entra(NovaTentativa(listOf(piano)))

        assertEquals(emptyList(), roteiro.entra(FalhouAoAbrir(7)))
        assertEquals(FalhaAoAbrir("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `um novo aviso de aparelho tenta de novo e devolve a nova tentativa automatica`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))
        roteiro.entra(NovaTentativa(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))

        assertEquals(listOf<AcaoDaConexao>(Abrir(7)), roteiro.entra(AparelhosMudaram(listOf(piano))))
        assertEquals(listOf<AcaoDaConexao>(AgendarNovaTentativa), roteiro.entra(FalhouAoAbrir(7)))
    }

    @Test
    fun `depois de conectar, uma falha futura volta a ter nova tentativa`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))
        roteiro.entra(NovaTentativa(listOf(piano)))
        roteiro.entra(Abriu(7))
        roteiro.entra(Removido(7, emptyList()))

        val pianoDeVolta = usb(id = 12, nome = "Roland Digital Piano")
        roteiro.entra(NovaTentativa(listOf(pianoDeVolta))) // abre sem novo aviso de aparelho
        assertEquals(listOf<AcaoDaConexao>(AgendarNovaTentativa), roteiro.entra(FalhouAoAbrir(12)))
    }

    @Test
    fun `nova tentativa atrasada, com o piano ja aberto, nao faz nada`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))
        roteiro.entra(AparelhosMudaram(listOf(piano))) // o aluno replugou antes do segundo
        roteiro.entra(Abriu(7))

        assertEquals(emptyList(), roteiro.entra(NovaTentativa(listOf(piano))))
        assertEquals(Conectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `nova tentativa sem piano na lista nao faz nada`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))

        assertEquals(emptyList(), roteiro.entra(NovaTentativa(emptyList())))
        assertEquals(FalhaAoAbrir("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `remover o piano que falhou mostra desconectado`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))

        assertEquals(emptyList(), roteiro.entra(Removido(7, emptyList())))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `remover o piano durante a nova tentativa mostra desconectado e ignora a resposta atrasada`() {
        val roteiro = Roteiro()
        roteiro.entra(AparelhosMudaram(listOf(piano)))
        roteiro.entra(FalhouAoAbrir(7))
        roteiro.entra(NovaTentativa(listOf(piano)))

        roteiro.entra(Removido(7, emptyList()))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
        assertEquals(listOf<AcaoDaConexao>(Fechar(7)), roteiro.entra(Abriu(7)))
        assertEquals(Desconectado("Roland Digital Piano"), roteiro.estado)
    }

    @Test
    fun `sem MIDI no celular e definitivo`() {
        val roteiro = Roteiro()

        assertEquals(emptyList(), roteiro.entra(MidiIndisponivel))
        assertEquals(SemSuporteMidi, roteiro.estado)
        assertEquals(emptyList(), roteiro.entra(AparelhosMudaram(listOf(piano))))
        assertEquals(emptyList(), roteiro.entra(Abriu(7)))
        assertEquals(SemSuporteMidi, roteiro.estado)
    }

    @Test
    fun `ciclo de uso, plugar, soltar o cabo e plugar de novo`() {
        val roteiro = Roteiro()
        val estados = mutableListOf<EstadoDoPiano>(roteiro.estado)
        val entradas = listOf(
            AparelhosMudaram(listOf(piano)), Abriu(7),
            Removido(7, emptyList()),
            AparelhosMudaram(listOf(usb(12, "Roland Digital Piano"))), Abriu(12),
            Removido(12, emptyList()),
        )
        for (entrada in entradas) {
            roteiro.entra(entrada)
            if (estados.last() != roteiro.estado) estados += roteiro.estado
        }

        assertEquals(
            listOf(
                NenhumPiano,
                Conectado("Roland Digital Piano"),
                Desconectado("Roland Digital Piano"),
                Conectado("Roland Digital Piano"),
                Desconectado("Roland Digital Piano"),
            ),
            estados,
        )
    }
}
