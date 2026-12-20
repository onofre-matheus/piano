package io.github.onofrematheus.piano.calibracao

import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.RepositorioDeCalibracoes

/** As calibrações numa lista em memória, como o Room as devolveria. Com [falhar], salvar dá erro. */
class CalibracoesDeTeste : RepositorioDeCalibracoes {

    private val salvas = mutableListOf<CalibracaoSalva>()

    var falhar = false

    /** As calibrações salvas, na ordem. */
    val todas: List<CalibracaoSalva> get() = synchronized(salvas) { salvas.toList() }

    override suspend fun salvar(calibracao: Calibracao): Long = synchronized(salvas) {
        check(!falhar) { "falha simulada ao salvar a calibração" }
        val id = salvas.size + 1L
        salvas += calibracao.salva(id)
        id
    }

    override suspend fun ultima(): CalibracaoSalva? = synchronized(salvas) { salvas.lastOrNull() }
}
