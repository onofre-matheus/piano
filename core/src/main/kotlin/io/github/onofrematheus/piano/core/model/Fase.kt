package io.github.onofrematheus.piano.core.model

/**
 * Uma fase de um mundo (PLANO §5), lida do `progression.json` por `lerProgressao` (pacote
 * `progressao`). As mesmas fases valem para todos os exercícios.
 *
 * Por enquanto existem só as fases do modo espera (1 a 3). As do metrônomo (4 a 6) vão trazer a
 * figura rítmica, o BPM e outra regra de aprovação, na Iteração 3.
 */
data class Fase(
    val numero: Int,
    val nome: String,
    val trecho: Trecho,
    val maos: Maos,
    val modo: Modo,
    /** O que conta para a aprovação. */
    val avalia: List<Metrica>,
    /** O que o relatório mostra só como informação, sem contar para a aprovação. */
    val informa: List<Metrica>,
    val aprovacao: RegraDeAprovacao,
    /**
     * Limites da sincronia mostrada no relatório; só existe se [Metrica.SINCRONIA] estiver em
     * [informa]. Só informam: nunca contam para a aprovação, que é só [aprovacao].
     */
    val limitesDeSincronia: LimitesDeSincronia? = null,
) {
    init {
        require(numero >= 1) { "numero deve ser pelo menos 1: $numero" }
        require(nome.isNotBlank()) { "nome vazio" }
        when (modo) {
            // A regra de aprovação do modo espera só olha o acerto das notas.
            Modo.ESPERA -> require(avalia == listOf(Metrica.NOTAS)) {
                "no modo espera, só \"notas\" conta para a aprovação; o resto vai em informa: $avalia"
            }
        }
        require(informa.toSet().size == informa.size) { "informa repete métricas: $informa" }
        require(avalia.none { it in informa }) { "a mesma métrica está em avalia e em informa: $avalia, $informa" }
        if (Metrica.SINCRONIA in informa) {
            require(maos == Maos.JUNTAS) { "sincronia só existe com as mãos juntas: $maos" }
            requireNotNull(limitesDeSincronia) {
                "a fase informa a sincronia, mas não tem limites_informativos.sincronia"
            }
        } else {
            require(limitesDeSincronia == null) {
                "limites_informativos.sincronia só vale se \"sincronia\" estiver em informa"
            }
        }
    }
}

/**
 * Como o relatório descreve a sincronia das mãos (PLANO §7) nas fases de mãos juntas. **Não conta
 * para a aprovação**: só informa (docs/decisoes/0004-alinhamento-modo-espera.md).
 *
 * A diferença de um passo é o tempo entre a tecla da mão direita e a da esquerda, nos passos
 * limpos que têm as duas. Um passo está "junto" se a diferença for de até [juntosAteMs]
 * milissegundos; o relatório alerta se a mediana das diferenças passar de
 * [alertaSeMedianaAcimaDeMs], mas só com pelo menos [minimoDePassos] passos medidos (com poucos
 * passos, a mediana diz pouco).
 */
data class LimitesDeSincronia(
    val juntosAteMs: Int,
    val alertaSeMedianaAcimaDeMs: Int,
    val minimoDePassos: Int,
) {
    init {
        require(juntosAteMs in 1..LIMITE_MAXIMO_MS) {
            "juntos_ate_ms deve estar entre 1 e $LIMITE_MAXIMO_MS (milissegundos): $juntosAteMs"
        }
        require(alertaSeMedianaAcimaDeMs in juntosAteMs..LIMITE_MAXIMO_MS) {
            "alerta_se_mediana_acima_de_ms deve estar entre juntos_ate_ms ($juntosAteMs) e " +
                "$LIMITE_MAXIMO_MS (milissegundos): $alertaSeMedianaAcimaDeMs"
        }
        require(minimoDePassos >= 1) { "minimo_de_passos deve ser pelo menos 1: $minimoDePassos" }
    }

    private companion object {
        /** Mais de um segundo entre as mãos já não é sincronia; pega um valor escrito em outra unidade. */
        const val LIMITE_MAXIMO_MS = 1000
    }
}

/** Como o app acompanha a execução (PLANO §4). */
enum class Modo {
    /** Sem metrônomo: o app espera a nota certa antes de seguir. */
    ESPERA,
}

/** O que uma fase avalia ou informa (PLANO §7). As das fases 4 a 6 entram com elas. */
enum class Metrica {
    /** Notas certas (no modo espera, acerto na primeira tentativa). */
    NOTAS,

    /** Início da mão direita e da esquerda juntos nas notas simultâneas. */
    SINCRONIA,

    /** Força (velocidade) igual entre os dedos de cada mão. */
    IGUALDADE_DE_FORCA,
}

/**
 * Quando uma fase do modo espera é concluída: [execucoesSeguidas] execuções aprovadas seguidas, e
 * uma execução é aprovada com acerto na primeira tentativa de pelo menos [acertoPrimeiraMinimo]
 * (fração de 0 a 1; 0,95 = 95%).
 */
data class RegraDeAprovacao(
    val execucoesSeguidas: Int,
    val acertoPrimeiraMinimo: Double,
) {
    init {
        require(execucoesSeguidas >= 1) { "execucoes_seguidas deve ser pelo menos 1: $execucoesSeguidas" }
        require(acertoPrimeiraMinimo > 0.0 && acertoPrimeiraMinimo <= 1.0) {
            "acerto_primeira_minimo deve ser uma fração entre 0 e 1 (0.95 = 95%): $acertoPrimeiraMinimo"
        }
    }
}
