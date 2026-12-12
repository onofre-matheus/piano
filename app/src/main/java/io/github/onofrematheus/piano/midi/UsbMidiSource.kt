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
import io.github.onofrematheus.piano.core.midi.ATRASO_DA_NOVA_TENTATIVA_MS
import io.github.onofrematheus.piano.core.midi.AcaoDaConexao
import io.github.onofrematheus.piano.core.midi.AparelhoMidi
import io.github.onofrematheus.piano.core.midi.BlocoRecebido
import io.github.onofrematheus.piano.core.midi.EntradaDaConexao
import io.github.onofrematheus.piano.core.midi.EstadoDoPiano
import io.github.onofrematheus.piano.core.midi.MaquinaDeConexao
import io.github.onofrematheus.piano.core.midi.MidiEvent
import io.github.onofrematheus.piano.core.midi.ReceptorMidi
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ouve o piano pelo cabo USB com o `MidiManager` do Android. Use uma única instância por processo
 * (criada em `PianoCoachApp`) e chame [iniciar] uma vez.
 *
 * As decisões (qual aparelho abrir, quando fechar, quando tentar de novo, que estado mostrar) são
 * da [MaquinaDeConexao], no `:core`, com testes. Esta classe só traduz os avisos do Android em
 * [EntradaDaConexao] e executa as [AcaoDaConexao] que a máquina devolve.
 *
 * - Avisos de aparelhos, aberturas e a nova tentativa rodam numa thread própria, em ordem; a
 *   máquina, a lista de aparelhos e as conexões abertas só são usadas nela.
 * - Os bytes chegam na thread de recepção do Android, onde só são copiados e lidos
 *   ([ReceptorMidi]) e publicados em [blocos] e [eventos], sem bloquear.
 */
class UsbMidiSource(contexto: Context) : FonteComConexao {

    private val _eventos = MutableSharedFlow<MidiEvent>(
        extraBufferCapacity = CAPACIDADE_DOS_EVENTOS,
        // Nunca bloquear a thread do MIDI. Com um buffer deste tamanho, perder eventos exigiria
        // um coletor parado por muitos segundos; se acontecer, perdem-se os mais antigos.
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val eventos: SharedFlow<MidiEvent> = _eventos.asSharedFlow()

    private val _blocos = MutableSharedFlow<BlocoRecebido>(
        extraBufferCapacity = CAPACIDADE_DOS_BLOCOS,
        // Também nunca bloqueia. Se um coletor ficar para trás, os mais antigos se perdem, mas não
        // em silêncio: a sequência de cada bloco tem um buraco, e a gravação conta as perdas.
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val blocos: SharedFlow<BlocoRecebido> = _blocos.asSharedFlow()

    /** Próximo número de sequência dos blocos: um contador só para todas as conexões. */
    private val proximaSequencia = AtomicLong(1)

    private val _estado = MutableStateFlow<EstadoDoPiano>(EstadoDoPiano.NenhumPiano)
    override val estado: StateFlow<EstadoDoPiano> = _estado.asStateFlow()

    private val gerenciador: MidiManager? =
        if (contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) {
            contexto.getSystemService(MidiManager::class.java)
        } else {
            null
        }

    private val handler = Handler(HandlerThread("PianoCoach-conexao-midi").apply { start() }.looper)
    private val iniciado = AtomicBoolean(false)

    // Só na thread do handler:
    private var maquina = MaquinaDeConexao()

    /** Aparelhos da última listagem, por id: as ações Abrir(id) se referem a eles. */
    private var aparelhosListados: Map<Int, MidiDeviceInfo> = emptyMap()

    private val abertos = HashMap<Int, Conexao>()

    /** Começa a procurar o piano e a acompanhar quando ele é conectado ou removido. Uma vez só. */
    fun iniciar() {
        check(iniciado.compareAndSet(false, true)) { "UsbMidiSource.iniciar() deve ser chamado uma vez só." }
        val midi = gerenciador
        if (midi == null) {
            handler.post { entrar(EntradaDaConexao.MidiIndisponivel) }
            return
        }
        val avisos = object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) =
                entrar(EntradaDaConexao.AparelhosMudaram(listar(midi)))

            override fun onDeviceRemoved(device: MidiDeviceInfo) =
                entrar(EntradaDaConexao.Removido(device.id, listar(midi)))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            midi.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, { handler.post(it) }, avisos)
        } else {
            registrarAvisosAteApi32(midi, avisos)
        }
        // O piano pode já estar plugado quando o app abre.
        handler.post { entrar(EntradaDaConexao.AparelhosMudaram(listar(midi))) }
    }

    /** Passa uma entrada pela máquina, publica o estado e executa as ações (na thread do handler). */
    private fun entrar(entrada: EntradaDaConexao) {
        val passo = maquina.apos(entrada)
        maquina = passo.maquina
        _estado.value = passo.maquina.estado
        for (acao in passo.acoes) executar(acao)
    }

    private fun executar(acao: AcaoDaConexao) {
        when (acao) {
            is AcaoDaConexao.Abrir -> abrir(acao.id)
            is AcaoDaConexao.Fechar -> abertos.remove(acao.id)?.fechar()
            AcaoDaConexao.AgendarNovaTentativa -> handler.postDelayed(
                { gerenciador?.let { entrar(EntradaDaConexao.NovaTentativa(listar(it))) } },
                ATRASO_DA_NOVA_TENTATIVA_MS,
            )
        }
    }

    private fun abrir(id: Int) {
        val midi = gerenciador
        val info = aparelhosListados[id]
        if (midi == null || info == null) {
            falhou(id)
            return
        }
        try {
            midi.openDevice(info, { aparelho: MidiDevice? -> aoAbrir(id, aparelho) }, handler)
        } catch (e: RuntimeException) {
            // O openDevice chama o serviço de MIDI na hora e pode lançar: por exemplo,
            // IllegalArgumentException se o aparelho saiu da lista entre listar e abrir, ou, na
            // API 33+, recusa por outro app tê-lo aberto como MIDI 2.0. Sem este catch, a
            // exceção derrubaria o app.
            Log.w(TAG, "openDevice falhou para o aparelho MIDI $id", e)
            falhou(id)
        }
    }

    private fun aoAbrir(id: Int, aparelho: MidiDevice?) {
        if (aparelho == null) {
            Log.w(TAG, "O Android não abriu o aparelho MIDI $id")
            falhou(id)
            return
        }
        if (abertos.containsKey(id)) {
            // Já há uma conexão viva com este aparelho: ela continua, e só o objeto recém-aberto
            // é fechado. A máquina ignora o aviso repetido (ou manda fechar a antiga, se o
            // aparelho já não importa), e as duas visões continuam de acordo.
            Log.w(TAG, "O aparelho MIDI $id já estava aberto; fechando a abertura repetida")
            fecharSemErro(aparelho)
            entrar(EntradaDaConexao.Abriu(id))
            return
        }
        val porta = try {
            aparelho.openOutputPort(PORTA)
        } catch (e: RuntimeException) {
            Log.w(TAG, "openOutputPort falhou para o aparelho MIDI $id", e)
            null
        }
        if (porta == null) {
            Log.w(TAG, "Não foi possível abrir a porta $PORTA do aparelho MIDI $id")
            fecharSemErro(aparelho)
            falhou(id)
            return
        }
        val receptor = ReceptorDoPiano()
        porta.connect(receptor)
        abertos[id] = Conexao(aparelho, porta, receptor)
        entrar(EntradaDaConexao.Abriu(id))
    }

    /** Avisa a falha numa tarefa nova da thread, para cada entrada ser tratada por inteiro. */
    private fun falhou(id: Int) {
        handler.post { entrar(EntradaDaConexao.FalhouAoAbrir(id)) }
    }

    private fun listar(midi: MidiManager): List<AparelhoMidi> {
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            midi.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
        } else {
            listarAparelhosAteApi32(midi)
        }
        aparelhosListados = infos.associateBy { it.id }
        return infos.map(::descrever)
    }

    // API 26–32: só existem as versões sem transporte, depreciadas a partir da API 33.
    @Suppress("DEPRECATION")
    private fun registrarAvisosAteApi32(midi: MidiManager, avisos: MidiManager.DeviceCallback) =
        midi.registerDeviceCallback(avisos, handler)

    @Suppress("DEPRECATION")
    private fun listarAparelhosAteApi32(midi: MidiManager): List<MidiDeviceInfo> = midi.devices.toList()

    /**
     * Recebe os bytes da porta de saída, na thread de recepção do Android. Aqui só se copia, lê e
     * publica: nada de UI, disco ou espera.
     */
    private inner class ReceptorDoPiano : MidiReceiver() {
        // Um receptor por porta: o leitor dele guarda o running status e as mensagens incompletas.
        private val receptor = ReceptorMidi { evento -> _eventos.tryEmit(evento) }

        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            if (count <= 0) return
            // O timestamp já vem no domínio de System.nanoTime(); 0 quer dizer "sem instante".
            val instante = if (timestamp != 0L) timestamp else System.nanoTime()
            // A cópia do bloco (dezenas de bytes) é a única alocação a mais; tryEmit nunca espera.
            _blocos.tryEmit(receptor.receber(msg, offset, count, instante, proximaSequencia.getAndIncrement()))
        }
    }

    private class Conexao(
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

        /**
         * Um bloco por `onSend`: um piano manda de poucos a algumas centenas por segundo (notas,
         * meio-pedal, active sensing). 1024 cobrem alguns segundos de um coletor parado.
         */
        const val CAPACIDADE_DOS_BLOCOS = 1024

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
