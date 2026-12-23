package io.github.onofrematheus.piano.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import io.github.onofrematheus.piano.core.metronomo.EstadoDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.FaseDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.GradeDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.MotorDoMetronomo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * O metrônomo de verdade: um `AudioTrack` de baixa latência, em streaming, alimentado por uma thread
 * própria de prioridade de áudio (docs/decisoes/0008-metronomo-e-calibracao.md). O `MotorDoMetronomo`
 * do `:core` diz o que escrever em cada bloco e, pelos pares do `getTimestamp`, quando cada clique
 * soou. Nenhuma permissão é necessária para tocar som. O [som] do celular é a reserva para a saída,
 * se o `AudioTrack` não disser por onde tocou.
 */
class MetronomoAudioTrack(contexto: Context, private val som: SomDoCelular) : Metronomo {

    private val audioManager: AudioManager? = contexto.applicationContext.getSystemService(AudioManager::class.java)

    override fun tocar(grade: GradeDoMetronomo): SessaoDoMetronomo =
        SessaoAudioTrack(grade, audioManager, som).also { it.iniciar() }
}

/**
 * Uma sessão: cria o `AudioTrack` na thread de áudio, toca a grade e o libera no fim, no [parar] ou
 * numa falha. No laço, nada aloca: o bloco de amostras e o `AudioTimestamp` são criados antes, e o
 * motor não aloca. O estado muda só duas vezes no caminho (o último clique da contagem, e o fim).
 *
 * A saída do som é lida duas vezes: quando o primeiro clique ganha instante e no fim. Se mudou (o
 * fone ou a caixa conectou ou desconectou no meio), o `:core` recusa a calibração. A primeira leitura
 * aloca um pouco, uma vez só.
 */
private class SessaoAudioTrack(
    private val grade: GradeDoMetronomo,
    private val audioManager: AudioManager?,
    private val som: SomDoCelular,
) : SessaoDoMetronomo {

    private val _estado = MutableStateFlow<EstadoDoMetronomo>(EstadoDoMetronomo.Contagem)
    override val estado: StateFlow<EstadoDoMetronomo> = _estado.asStateFlow()

    /** Guarda [parado] e as mudanças de [estado]: depois de [parar], o estado não muda mais. */
    private val trava = Any()

    @Volatile
    private var parado = false

    private val thread = Thread(::tocar, NOME_DA_THREAD)

    fun iniciar() {
        thread.start()
    }

    override fun parar() {
        synchronized(trava) { parado = true }
    }

    private fun publicar(novo: EstadoDoMetronomo) {
        synchronized(trava) { if (!parado) _estado.value = novo }
    }

    private fun tocar() {
        var trilha: AudioTrack? = null
        try {
            // Se o Android recusar a prioridade, o metrônomo toca assim mesmo: o instante de cada clique é medido.
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
                .onFailure { Log.w(TAG, "Sem prioridade de áudio para a thread do metrônomo", it) }
            val taxa = propriedade(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE, TAXA_PADRAO)
                .takeIf { it in GradeDoMetronomo.TAXA_MINIMA..GradeDoMetronomo.TAXA_MAXIMA } ?: TAXA_PADRAO
            val bloco = propriedade(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER, BLOCO_PADRAO)
                .takeIf { it in BLOCO_MINIMO..BLOCO_MAXIMO } ?: BLOCO_PADRAO
            val motor = MotorDoMetronomo(grade, taxa)
            val amostras = ShortArray(bloco)
            val timestamp = AudioTimestamp()
            trilha = criarTrilha(taxa, bloco)
            var tocando = false
            var avaliados = false
            var saidaNoInicio: SaidaDeAudio? = null
            while (!parado && !motor.terminou) {
                motor.preencher(amostras, bloco)
                escrever(trilha, amostras, bloco)
                if (!tocando) {
                    // O primeiro bloco (silêncio) já está no buffer: o frame 0 que o getTimestamp
                    // conta é o primeiro frame do motor.
                    trilha.play()
                    tocando = true
                }
                if (motor.querTimestamp() && trilha.getTimestamp(timestamp)) {
                    motor.registrarTimestamp(timestamp.framePosition, timestamp.nanoTime)
                }
                if (saidaNoInicio == null && motor.cliquesComInstante > 0) saidaNoInicio = saidaDaTrilha(trilha)
                if (!avaliados && motor.fase != FaseDoMetronomo.CONTAGEM) {
                    avaliados = true
                    publicar(EstadoDoMetronomo.Avaliados)
                }
            }
            if (!parado) {
                val noFim = SaidaDeAudio.conhecida(saidaDaTrilha(trilha), saidaNoInicio, som.saida.value)
                publicar(motor.terminou(noFim, saidaNoInicio))
            }
        } catch (e: Exception) {
            Log.w(TAG, "O metrônomo falhou", e)
            publicar(EstadoDoMetronomo.Falhou)
        } finally {
            trilha?.let(::liberar)
        }
    }

    /** Por onde o `AudioTrack` está tocando agora; [SaidaDeAudio.DESCONHECIDA] se o Android não disser. */
    private fun saidaDaTrilha(trilha: AudioTrack): SaidaDeAudio =
        runCatching { saidaDoTipo(trilha.routedDevice?.type) }.getOrDefault(SaidaDeAudio.DESCONHECIDA)

    /** O valor inteiro de uma propriedade do `AudioManager`, ou [padrao] se ela não vier. */
    private fun propriedade(nome: String, padrao: Int): Int =
        audioManager?.getProperty(nome)?.toIntOrNull()?.takeIf { it > 0 } ?: padrao

    private fun criarTrilha(taxa: Int, bloco: Int): AudioTrack {
        val minimo = AudioTrack.getMinBufferSize(taxa, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimo > 0) { "O Android não informou o buffer mínimo do áudio ($minimo) para $taxa Hz" }
        val trilha = AudioTrack.Builder()
            .setAudioAttributes(ATRIBUTOS_DO_METRONOMO)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(taxa)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            // Poucos blocos de folga: o suficiente para a thread não deixar faltar som, e pouco atraso.
            .setBufferSizeInBytes(maxOf(minimo, bloco * BYTES_POR_FRAME * BLOCOS_NO_BUFFER))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        if (trilha.state != AudioTrack.STATE_INITIALIZED) {
            trilha.release()
            error("O AudioTrack não foi inicializado")
        }
        return trilha
    }

    /** Escreve o bloco inteiro, esperando o espaço no buffer. Um erro do `write` é falha do som. */
    private fun escrever(trilha: AudioTrack, amostras: ShortArray, quantos: Int) {
        var feitos = 0
        while (feitos < quantos) {
            val escritos = trilha.write(amostras, feitos, quantos - feitos, AudioTrack.WRITE_BLOCKING)
            check(escritos > 0) { "AudioTrack.write devolveu $escritos" }
            feitos += escritos
        }
    }

    private fun liberar(trilha: AudioTrack) {
        runCatching {
            trilha.pause()
            trilha.flush()
        }.onFailure { Log.w(TAG, "Erro ao parar o AudioTrack", it) }
        trilha.release()
    }

    companion object {
        private const val TAG = "PianoCoach"
        private const val NOME_DA_THREAD = "PianoCoach-metronomo"
        private const val TAXA_PADRAO = 48_000
        private const val BLOCO_PADRAO = 256
        private const val BLOCO_MINIMO = 16
        private const val BLOCO_MAXIMO = 8_192
        private const val BYTES_POR_FRAME = 2
        private const val BLOCOS_NO_BUFFER = 4
    }
}

/** A saída do som pelo tipo do aparelho em que o `AudioTrack` está tocando (`AudioDeviceInfo.TYPE_*`). */
internal fun saidaDoTipo(tipo: Int?): SaidaDeAudio = when (tipo) {
    null -> SaidaDeAudio.DESCONHECIDA
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
    -> SaidaDeAudio.ALTO_FALANTE
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    -> SaidaDeAudio.FONE_COM_FIO
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    AudioDeviceInfo.TYPE_HEARING_AID,
    -> SaidaDeAudio.BLUETOOTH
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    -> SaidaDeAudio.USB
    else -> SaidaDeAudio.OUTRA
}
