package io.github.onofrematheus.piano

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import io.github.onofrematheus.piano.core.nomeDaVersao
import io.github.onofrematheus.piano.ui.PianoCoachUi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PianoCoachApp
        val versao = nomeDaVersao(BuildConfig.VERSION_CODE)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PianoCoachUi(
                        piano = app.piano,
                        extrasDeTeste = app.extrasDeTeste,
                        versao = versao,
                        execucoes = app.execucoes,
                        calibracoes = app.calibracoes,
                        metronomo = app.metronomo,
                        som = app.som,
                        carregarMundo = { app.dadosDoNucleo.mundo() },
                    )
                }
            }
        }
    }
}
