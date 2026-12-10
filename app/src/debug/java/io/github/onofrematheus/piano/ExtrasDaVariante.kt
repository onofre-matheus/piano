package io.github.onofrematheus.piano

import android.content.Context
import io.github.onofrematheus.piano.midi.FakeNoteSource
import io.github.onofrematheus.piano.ui.TecladoVirtual

/**
 * Versão de teste (debug): o teclado virtual, que alimenta um [FakeNoteSource] cujos eventos
 * aparecem em Testar o piano junto com os do piano de verdade. A release tem a mesma função em
 * `src/release/.../ExtrasDaVariante.kt`, sem nada disso.
 */
fun criarExtrasDeTeste(contexto: Context): ExtrasDeTeste =
    TecladoVirtual(FakeNoteSource(nome = contexto.getString(R.string.teclado_virtual_nome)))
