package io.github.onofrematheus.piano.audio

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import com.google.common.collect.ImmutableList
import io.github.onofrematheus.piano.core.calibracao.VolumeDeMidia
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.AudioDeviceInfoBuilder

/**
 * O [SomDoCelularAndroid] contra o `AudioManager` do Robolectric (Android 15, o `sdk` do
 * `robolectric.properties`): a saída é o aparelho que o Android escolhe para os atributos do
 * metrônomo, acompanha o aviso de troca (e relê um pouco depois) e o volume de mídia vem do
 * `STREAM_MUSIC`. O caminho de antes do Android 13 é a `SaidaDeAudio.provavel`, testada no `:core`.
 */
@RunWith(RobolectricTestRunner::class)
class SomDoCelularAndroidTest {

    private val contexto = RuntimeEnvironment.getApplication()
    private val audioManager: AudioManager = contexto.getSystemService(AudioManager::class.java)
    private val sombra = shadowOf(audioManager)

    private fun aparelho(tipo: Int): AudioDeviceInfo = AudioDeviceInfoBuilder.newBuilder().setType(tipo).build()

    private fun oAndroidTocariaPor(aparelho: AudioDeviceInfo) {
        sombra.setAudioDevicesForAttributes(ATRIBUTOS_DO_METRONOMO, ImmutableList.of(aparelho))
    }

    @Test
    fun `a saida e a que o Android escolhe para o metronomo, e acompanha um fone que conecta`() {
        oAndroidTocariaPor(aparelho(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        val som = SomDoCelularAndroid(contexto)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, som.saida.value)

        // Um fone Bluetooth conecta, e o Android passa a tocar por ele.
        val fone = aparelho(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        oAndroidTocariaPor(fone)
        sombra.addOutputDevice(fone, true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SaidaDeAudio.BLUETOOTH, som.saida.value)
    }

    @Test
    fun `se o aviso chega antes de o som mudar de caminho, a releitura de depois acerta`() {
        oAndroidTocariaPor(aparelho(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        val som = SomDoCelularAndroid(contexto)
        val fone = aparelho(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        // O aviso chega, mas o Android ainda toca pelo alto-falante.
        sombra.addOutputDevice(fone, true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SaidaDeAudio.ALTO_FALANTE, som.saida.value)
        // Um instante depois, o som passa ao fone: a releitura, 700 ms depois do aviso, vê.
        oAndroidTocariaPor(fone)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
        assertEquals(SaidaDeAudio.FONE_COM_FIO, som.saida.value)
    }

    @Test
    fun `sem aparelho escolhido para o metronomo, a saida e desconhecida, sem palpite`() {
        oAndroidTocariaPor(aparelho(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        val som = SomDoCelularAndroid(contexto)
        assertEquals(SaidaDeAudio.ALTO_FALANTE, som.saida.value)
        // O Android deixa de dizer por onde tocaria, e um fone com fio está conectado: o palpite de antes
        // do Android 13 diria fone com fio; no Android 13 em diante, fica desconhecida.
        sombra.setAudioDevicesForAttributes(ATRIBUTOS_DO_METRONOMO, ImmutableList.of())
        sombra.addOutputDevice(aparelho(AudioDeviceInfo.TYPE_WIRED_HEADPHONES), true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SaidaDeAudio.DESCONHECIDA, som.saida.value)
    }

    @Test
    fun `o volume de midia vem do STREAM_MUSIC`() {
        sombra.setStreamMaxVolume(15)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 4, 0)
        val som = SomDoCelularAndroid(contexto)
        assertEquals(VolumeDeMidia(4, 15), som.volumeDeMidia())
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 12, 0)
        assertEquals(VolumeDeMidia(12, 15), som.volumeDeMidia())
    }
}
