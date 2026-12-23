package io.github.onofrematheus.piano.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * O que o app precisa saber do som do celular fora do metrônomo: por onde o som de mídia sai agora
 * (para mostrar e usar a calibração dessa saída) e o volume de mídia (para avisar se está baixo
 * demais para ouvir o clique). Nos testes, um falso. Nenhuma permissão é necessária
 * (docs/decisoes/0008-metronomo-e-calibracao.md, §6).
 */
interface SomDoCelular {

    /** A saída do som de mídia agora; muda quando um fone ou caixa conecta ou desconecta. */
    val saida: StateFlow<SaidaDeAudio>

    /** Relê a saída: o aviso de aparelho conectado pode chegar um instante antes de o som trocar de caminho. */
    fun atualizar()

    /** O volume de mídia agora, ou `null` se o Android não informar. */
    fun volumeDeMidia(): VolumeDeMidia?
}

/** Os atributos do som do metrônomo: os mesmos para tocar e para perguntar por onde ele sairia. */
internal val ATRIBUTOS_DO_METRONOMO: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

/**
 * O [SomDoCelular] de verdade, pelo `AudioManager`. A saída: no Android 13 em diante, o aparelho que
 * o próprio Android escolhe para um som com os atributos do metrônomo; antes disso, a mais provável
 * entre as conectadas (`SaidaDeAudio.provavel`). Um `AudioDeviceCallback` acompanha as trocas, na
 * main thread, e relê a saída de novo um pouco depois (o Android pode avisar do aparelho antes de
 * mudar o caminho do som). Vive o processo inteiro (uma instância, no `PianoCoachApp`).
 */
class SomDoCelularAndroid(contexto: Context) : SomDoCelular {

    private val audioManager: AudioManager? = contexto.applicationContext.getSystemService(AudioManager::class.java)

    private val _saida = MutableStateFlow(lerSaida())
    override val saida: StateFlow<SaidaDeAudio> = _saida.asStateFlow()

    private val principal = Handler(Looper.getMainLooper())
    private val releitura = Runnable { atualizar() }

    init {
        runCatching {
            audioManager?.registerAudioDeviceCallback(
                object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = mudou()

                    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = mudou()
                },
                principal,
            )
        }.onFailure { Log.w(TAG, "Sem aviso de troca da saída do som", it) }
    }

    /** Um aparelho de som conectou ou desconectou: relê já e de novo um pouco depois. */
    private fun mudou() {
        atualizar()
        principal.removeCallbacks(releitura)
        principal.postDelayed(releitura, RELER_DEPOIS_MS)
    }

    override fun atualizar() {
        _saida.value = lerSaida()
    }

    override fun volumeDeMidia(): VolumeDeMidia? = runCatching {
        val gerente = audioManager ?: return null
        val maximo = gerente.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (maximo < 1) return null
        VolumeDeMidia(gerente.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maximo), maximo)
    }.onFailure { Log.w(TAG, "O Android não informou o volume de mídia", it) }.getOrNull()

    private fun lerSaida(): SaidaDeAudio = runCatching {
        val gerente = audioManager ?: return SaidaDeAudio.DESCONHECIDA
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // A lista vazia é o Android não sabendo dizer: desconhecida, e não o palpite de antes do Android 13,
            // que poderia parecer uma troca de saída no meio da calibração.
            val aparelho = gerente.getAudioDevicesForAttributes(ATRIBUTOS_DO_METRONOMO).firstOrNull()
                ?: return SaidaDeAudio.DESCONHECIDA
            return saidaDoTipo(aparelho.type)
        }
        SaidaDeAudio.provavel(
            gerente.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                // A do telefone (SCO) só serve a ligações; a música não sai por ela.
                .filter { it.type != AudioDeviceInfo.TYPE_BLUETOOTH_SCO && it.type != AudioDeviceInfo.TYPE_TELEPHONY }
                .map { saidaDoTipo(it.type) },
        )
    }.onFailure { Log.w(TAG, "O Android não informou a saída do som", it) }.getOrDefault(SaidaDeAudio.DESCONHECIDA)

    private companion object {
        const val TAG = "PianoCoach"
        const val RELER_DEPOIS_MS = 700L
    }
}
