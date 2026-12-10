package io.github.onofrematheus.piano.midi

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import io.github.onofrematheus.piano.R
import io.github.onofrematheus.piano.core.midi.AparelhoMidi
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.EventoDeConexao
import io.github.onofrematheus.piano.core.midi.LeitorMidi
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.escolherDispositivo
import io.github.onofrematheus.piano.core.midi.nomeExibido
import io.github.onofrematheus.piano.core.midi.proximoEstado
import java.io.Closeable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Ouve o piano pelo cabo USB com o `MidiManager` do Android. Use uma única instância por processo
 * (criada em `PianoCoachApp`) e chame [iniciar] uma vez.
 *
 * - Escolhe o aparelho com [escolherDispositivo] (`:core`): o primeiro com porta de saída,
 *   preferindo os USB.
 * - Abre o aparelho e liga um receptor à porta de saída dele; quando o aparelho é removido, fecha a
 *   porta e o aparelho; quando ele (ou outro) volta, abre de novo sozinho.
 * - Avisos de aparelhos e aberturas rodam todos numa thread própria, em ordem; o estado mutável
 *   desta classe ([idAbrindo] e [conexao]) só é usado nela.
 * - Os bytes chegam na thread de recepção do Android, onde só são lidos ([LeitorMidi]) e
 *   publicados em [eventos], sem bloquear.
 */
class UsbMidiSource(contexto: Context) : FonteComConexao {

    private val _eventos = MutableSharedFlow<MidiEvent>(
        extraBufferCapacity = CAPACIDADE_DOS_EVENTOS,
        // Nunca bloquear a thread do MIDI. Com um buffer deste tamanho, perder eventos exigiria
        // um coletor parado por muitos segundos; se acontecer, perdem-se os mais antigos.
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val eventos: SharedFlow<MidiEvent> = _eventos.asSharedFlow()

    private val _estado = MutableStateFlow<EstadoDoPiano>(EstadoDoPiano.NenhumPiano)
    override val estado: StateFlow<EstadoDoPiano> = _estado.asStateFlow()

    private val semNome: String = contexto.getString(R.string.aparelho_sem_nome)

    private val gerenciador: MidiManager? =
        if (contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) {
            contexto.getSystemService(MidiManager::class.java)
        } else {
            null
        }

    private val handler = Handler(HandlerThread("PianoCoach-conexao-midi").apply { start() }.looper)

    /** Id do aparelho sendo aberto agora, se houver (só na thread do [handler]). */
    private var idAbrindo: Int? = null

    /** Aparelho aberto, de onde o app está ouvindo (só na thread do [handler]). */
    private var conexao: Conexao? = null

    /** Começa a procurar o piano e a acompanhar quando ele é conectado ou removido. */
    fun iniciar() {
        val midi = gerenciador
        if (midi == null) {
            aplicar(EventoDeConexao.MidiIndisponivel)
            return
        }
        val avisos = object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) = reconciliar()
            override fun onDeviceRemoved(device: MidiDeviceInfo) = aoRemover(device.id)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            midi.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, { handler.post(it) }, avisos)
        } else {
            registrarAvisosAteApi32(midi, avisos)
        }
        // O piano pode já estar plugado quando o app abre.
        handler.post { reconciliar() }
    }

    /**
     * Garante que o app está ouvindo o aparelho escolhido entre os disponíveis (sem [removido]).
     * Se ele já está aberto, ou sendo aberto, não faz nada. Se há outro aberto (por exemplo, um
     * aparelho virtual, e um piano USB acabou de chegar), o outro só é fechado quando o escolhido
     * abrir: se a abertura falhar, o app continua ouvindo o que já tinha.
     */
    private fun reconciliar(removido: Int? = null) {
        val midi = gerenciador ?: return
        val disponiveis = listarAparelhos(midi).filter { it.id != removido }
        val escolhido = escolherDispositivo(disponiveis.map(::descrever)) ?: return
        if (escolhido.id == conexao?.id || escolhido.id == idAbrindo) return
        val info = disponiveis.first { it.id == escolhido.id }
        idAbrindo = info.id
        midi.openDevice(info, { aparelho: MidiDevice? -> aoAbrir(info, aparelho) }, handler)
    }

    private fun aoAbrir(info: MidiDeviceInfo, aparelho: MidiDevice?) {
        if (info.id != idAbrindo) {
            // Removido (ou trocado por outro) enquanto abria.
            aparelho?.let { fecharSemErro(it) }
            return
        }
        idAbrindo = null
        if (aparelho == null) {
            // Tenta de novo no próximo aviso de aparelho conectado.
            Log.w(TAG, "Não foi possível abrir o aparelho MIDI ${info.id}")
            return
        }
        val porta = aparelho.openOutputPort(PORTA)
        if (porta == null) {
            Log.w(TAG, "Não foi possível abrir a porta $PORTA do aparelho MIDI ${info.id}")
            fecharSemErro(aparelho)
            return
        }
        val receptor = ReceptorDoPiano()
        porta.connect(receptor)
        val anterior = conexao
        conexao = Conexao(info.id, aparelho, porta, receptor)
        anterior?.fechar()
        aplicar(EventoDeConexao.PianoAberto(descrever(info).nomeExibido(semNome)))
    }

    private fun aoRemover(id: Int) {
        when (id) {
            idAbrindo -> idAbrindo = null
            conexao?.id -> {
                conexao?.fechar()
                conexao = null
                aplicar(EventoDeConexao.PianoRemovido)
            }
            else -> return
        }
        // Se houver outro aparelho que sirva, passa a ouvi-lo.
        reconciliar(removido = id)
    }

    private fun aplicar(evento: EventoDeConexao) = _estado.update { proximoEstado(it, evento) }

    private fun listarAparelhos(midi: MidiManager): List<MidiDeviceInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            midi.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
        } else {
            listarAparelhosAteApi32(midi)
        }

    // API 26–32: só existem as versões sem transporte, depreciadas a partir da API 33.
    @Suppress("DEPRECATION")
    private fun registrarAvisosAteApi32(midi: MidiManager, avisos: MidiManager.DeviceCallback) =
        midi.registerDeviceCallback(avisos, handler)

    @Suppress("DEPRECATION")
    private fun listarAparelhosAteApi32(midi: MidiManager): List<MidiDeviceInfo> = midi.devices.toList()

    /**
     * Recebe os bytes da porta de saída, na thread de recepção do Android. Aqui só se lê e
     * publica: nada de UI, disco ou espera.
     */
    private inner class ReceptorDoPiano : MidiReceiver() {
        // Um leitor por porta: ele guarda o running status e as mensagens incompletas.
        private val leitor = LeitorMidi { evento -> _eventos.tryEmit(evento) }

        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            // O timestamp já vem no domínio de System.nanoTime(); 0 quer dizer "sem instante".
            val instante = if (timestamp != 0L) timestamp else System.nanoTime()
            leitor.ler(msg, offset, count, instante)
        }
    }

    private class Conexao(
        val id: Int,
        private val aparelho: MidiDevice,
        private val porta: MidiOutputPort,
        private val receptor: MidiReceiver,
    ) {
        fun fechar() {
            runCatching { porta.disconnect(receptor) }.onFailure { Log.w(TAG, "Erro ao desligar o receptor", it) }
            fecharSemErro(porta)
            fecharSemErro(aparelho)
        }
    }

    private companion object {
        const val TAG = "PianoCoach.midi"

        /** Porta de saída aberta: a primeira, por onde os pianos mandam as notas. */
        const val PORTA = 0

        const val CAPACIDADE_DOS_EVENTOS = 1024

        fun descrever(info: MidiDeviceInfo): AparelhoMidi {
            val propriedades = info.properties
            return AparelhoMidi(
                id = info.id,
                nome = propriedades.getString(MidiDeviceInfo.PROPERTY_NAME),
                fabricante = propriedades.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER),
                produto = propriedades.getString(MidiDeviceInfo.PROPERTY_PRODUCT),
                portasDeSaida = info.outputPortCount,
                usb = info.type == MidiDeviceInfo.TYPE_USB,
            )
        }

        fun fecharSemErro(recurso: Closeable) {
            runCatching { recurso.close() }.onFailure { Log.w(TAG, "Erro ao fechar $recurso", it) }
        }
    }
}
