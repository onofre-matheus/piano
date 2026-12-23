package io.github.onofrematheus.piano.audio

import android.media.AudioDeviceInfo
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import org.junit.Assert.assertEquals
import org.junit.Test

/** Por onde o som sai, pelo tipo do aparelho que o Android informa: é o que a calibração guarda. */
class SaidaDoTipoTest {

    @Test
    fun `cada tipo de aparelho vira a saida certa`() {
        assertEquals(SaidaDeAudio.DESCONHECIDA, saidaDoTipo(null))
        assertEquals(SaidaDeAudio.ALTO_FALANTE, saidaDoTipo(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals(SaidaDeAudio.ALTO_FALANTE, saidaDoTipo(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE))
        assertEquals(SaidaDeAudio.FONE_COM_FIO, saidaDoTipo(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertEquals(SaidaDeAudio.FONE_COM_FIO, saidaDoTipo(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertEquals(SaidaDeAudio.BLUETOOTH, saidaDoTipo(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(SaidaDeAudio.BLUETOOTH, saidaDoTipo(AudioDeviceInfo.TYPE_BLE_HEADSET))
        assertEquals(SaidaDeAudio.BLUETOOTH, saidaDoTipo(AudioDeviceInfo.TYPE_HEARING_AID))
        // O próprio piano pelo cabo USB pode virar a saída do som.
        assertEquals(SaidaDeAudio.USB, saidaDoTipo(AudioDeviceInfo.TYPE_USB_DEVICE))
        assertEquals(SaidaDeAudio.USB, saidaDoTipo(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(SaidaDeAudio.OUTRA, saidaDoTipo(AudioDeviceInfo.TYPE_HDMI))
    }
}
