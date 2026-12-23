package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * As calibrações numa lista em memória, como o Room as devolveria (a última de cada saída, na ordem
 * do id). Com [falhar], salvar dá erro; com [falharAoLer], ler dá erro.
 */
class CalibracoesDeTeste : CalibracoesObservaveis {

    private val salvas = MutableStateFlow<List<CalibracaoSalva>>(emptyList())

    var falhar = false
    var falharAoLer = false

    /** As calibrações salvas, na ordem. */
    val todas: List<CalibracaoSalva> get() = salvas.value

    override suspend fun salvar(calibracao: Calibracao): Long = synchronized(salvas) {
        check(!falhar) { "falha simulada ao salvar a calibração" }
        val id = salvas.value.size + 1L
        salvas.value = salvas.value + calibracao.salva(id)
        id
    }

    override suspend fun ultimasPorSaida(): List<CalibracaoSalva> {
        check(!falharAoLer) { "falha simulada ao ler as calibrações" }
        return ultimasPorSaida(salvas.value)
    }

    override fun observarUltimasPorSaida(): Flow<List<CalibracaoSalva>> = salvas.map {
        check(!falharAoLer) { "falha simulada ao ler as calibrações" }
        ultimasPorSaida(it)
    }

    private fun ultimasPorSaida(todas: List<CalibracaoSalva>): List<CalibracaoSalva> =
        todas.groupBy { it.calibracao.saida }.values.map { daSaida -> daSaida.maxBy { it.id } }.sortedBy { it.id }
}
