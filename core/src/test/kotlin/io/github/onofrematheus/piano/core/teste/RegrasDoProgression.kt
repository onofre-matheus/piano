package io.github.onofrematheus.piano.core.teste

import io.github.onofrematheus.piano.core.Recursos
import io.github.onofrematheus.piano.core.alinhamento.RegraDeRessincronia
import io.github.onofrematheus.piano.core.progressao.lerProgressao

/** A ressincronia do `progression.json` de verdade, para os testes que criam o alinhador. */
val RESSINCRONIA: RegraDeRessincronia = lerProgressao(Recursos.lerTexto(Recursos.PROGRESSAO)).ressincronia
