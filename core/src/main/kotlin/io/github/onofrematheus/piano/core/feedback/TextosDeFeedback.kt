package io.github.onofrematheus.piano.core.feedback

import io.github.onofrematheus.piano.core.dados.lerDados
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * Cada texto do `feedback_pt.json` que o código usa (regra 4 do CLAUDE.md: textos são dados), com a
 * [chave] (`seção.nome`) e os [marcadores] que o código preenche. O texto no arquivo tem de usar
 * exatamente esses marcadores, nem mais nem menos: um marcador a mais apareceria entre chaves na
 * tela, e um a menos esconderia uma informação que o código calcula.
 */
enum class Texto(val chave: String, vararg marcadores: String) {
    // Nomes das notas, em solfejo, e os acidentes (a grafia das teclas pretas é regra: ver nomeDaNota).
    NOTA_C("notas.c"),
    NOTA_D("notas.d"),
    NOTA_E("notas.e"),
    NOTA_F("notas.f"),
    NOTA_G("notas.g"),
    NOTA_A("notas.a"),
    NOTA_B("notas.b"),
    SUSTENIDO("notas.sustenido", "nota"),
    BEMOL("notas.bemol", "nota"),

    // As mãos: dentro de uma frase ("a mão direita") e sozinhas numa linha ("Mão direita").
    MAO_DIREITA("maos.direita"),
    MAO_ESQUERDA("maos.esquerda"),
    SO_A_DIREITA("maos.so_a_direita"),
    SO_A_ESQUERDA("maos.so_a_esquerda"),
    MAOS_JUNTAS("maos.juntas"),

    FASE_E_NOME("fase.nome", "fase", "nome"),

    MUNDO("inicio.mundo", "mundo", "titulo"),
    TODAS_CONCLUIDAS("inicio.todas_concluidas", "ultima"),
    ATRASO_CALIBRADO("inicio.atraso_calibrado", "ms", "saida"),
    ATRASO_CALIBRADO_ANTES("inicio.atraso_calibrado_antes", "ms", "saida"),
    ATRASO_CALIBRADO_SEM_SAIDA("inicio.atraso_calibrado_sem_saida", "ms"),
    ATRASO_CALIBRADO_ANTES_SEM_SAIDA("inicio.atraso_calibrado_antes_sem_saida", "ms"),
    ATRASO_NAO_CALIBRADO("inicio.atraso_nao_calibrado", "segundos"),
    ATRASO_NAO_CALIBRADO_NESTA_SAIDA("inicio.atraso_nao_calibrado_nesta_saida", "saida"),
    ATRASO_NAO_CALIBRADO_BLUETOOTH("inicio.atraso_nao_calibrado_bluetooth"),

    APROVADAS_SEGUIDAS("progresso.aprovadas_seguidas", "aprovadas", "exigidas"),
    FALTA_UMA("progresso.falta_uma", "aprovadas", "exigidas"),
    REVISAO("progresso.revisao"),
    FASE_CONCLUIDA("progresso.fase_concluida", "fase", "proxima", "nome"),

    O_QUE_TOCAR("preparacao.o_que_tocar", "notas", "repeticoes"),
    PARA_PASSAR_DE_FASE("preparacao.para_aprovar", "minimo", "total", "exigidas"),
    PARA_PASSAR_DE_FASE_MAOS_JUNTAS("preparacao.para_aprovar_maos_juntas", "minimo", "total", "exigidas"),
    SEM_METRONOMO("preparacao.sem_metronomo"),
    SE_ERRAR("preparacao.se_errar"),
    CONTRA_TENSAO("preparacao.contra_tensao"),
    QUANDO_PRONTO("preparacao.quando_pronto"),

    COMECE("tocando.comece", "nota"),
    REPETICAO("tocando.repeticao", "repeticao", "repeticoes"),
    POSICAO("tocando.posicao", "nota", "notas"),
    NOTA_ERRADA("tocando.nota_errada", "tocada"),
    MAOS_CRUZADAS("tocando.maos_cruzadas"),
    E_A_NOTA("tocando.e_a_nota", "nota", "dedo"),
    E_A_NOTA_DA_MAO("tocando.e_a_nota_da_mao", "mao", "nota", "dedo"),
    E_A_NOTA_SEM_DEDO("tocando.e_a_nota_sem_dedo", "nota"),
    PULOU("tocando.pulou", "nota"),
    NAO_ESPEROU("tocando.nao_esperou", "mao", "outra"),
    PIANO_DESCONECTOU("tocando.piano_desconectou", "repeticao"),
    DESCONECTOU_ANTES_DE_COMECAR("tocando.desconectou_antes_de_comecar"),
    EVENTOS_PERDIDOS("tocando.eventos_perdidos", "aprovadas", "exigidas"),
    EVENTOS_PERDIDOS_NA_REVISAO("tocando.eventos_perdidos_na_revisao"),
    EVENTOS_PERDIDOS_ANTES_DE_COMECAR("tocando.eventos_perdidos_antes_de_comecar"),
    TEMPO_ESGOTADO("tocando.tempo_esgotado", "minutos"),
    LONGA_DEMAIS("tocando.longa_demais"),

    APROVADA("relatorio.aprovada"),
    REPROVADA("relatorio.reprovada"),
    REPROVADA_POR_UMA("relatorio.reprovada_por_uma"),
    ACERTOS("relatorio.acertos", "acertos", "total"),
    PARA_APROVAR("relatorio.para_aprovar", "minimo", "total"),
    ONDE_ERROU("relatorio.onde_errou", "repeticoes"),
    ONDE_ERROU_EM_TODAS("relatorio.onde_errou_em_todas"),
    NA_REPETICAO("relatorio.na_repeticao", "repeticao"),
    SEPARADOR("relatorio.separador"),
    SEPARADOR_FINAL("relatorio.separador_final"),
    DICA_NOTAS("relatorio.dica_notas"),
    DICA_NOTAS_MAOS_JUNTAS("relatorio.dica_notas_maos_juntas"),
    DICA_SINCRONIA("relatorio.dica_sincronia"),
    DICA_PEDAL("relatorio.dica_pedal"),
    FORCA_DA_MAO("relatorio.forca_da_mao", "mao", "dedos"),
    FORCA_DO_DEDO("relatorio.forca_do_dedo", "dedo", "pct"),
    FORCA_SEM_COMPENSAR("relatorio.forca_sem_compensar"),
    REPETICOES("relatorio.repeticoes"),
    CONSOLIDAR_MAOS_JUNTAS("relatorio.consolidar_maos_juntas", "mao"),
    CONSOLIDAR_UMA_MAO("relatorio.consolidar_uma_mao"),

    // Calibrar o atraso (docs/decisoes/0008-metronomo-e-calibracao.md).
    CALIBRACAO_PARA_QUE("calibracao.para_que"),
    CALIBRACAO_PULSO("calibracao.pulso"),
    CALIBRACAO_COMO("calibracao.como", "contagem", "cliques", "segundos"),
    CALIBRACAO_VOLUME("calibracao.volume"),
    CALIBRACAO_VOLUME_BAIXO("calibracao.volume_baixo"),
    CALIBRACAO_BLUETOOTH("calibracao.bluetooth"),
    CALIBRACAO_CONTAGEM("calibracao.contagem"),
    CALIBRACAO_CLIQUES("calibracao.cliques"),
    CALIBRACAO_ATRASO("calibracao.atraso", "ms"),
    CALIBRACAO_ATRASO_ANTES("calibracao.atraso_antes", "ms"),
    CALIBRACAO_ATRASO_EXPLICACAO("calibracao.atraso_explicacao", "ms"),
    CALIBRACAO_ATRASO_ANTES_EXPLICACAO("calibracao.atraso_antes_explicacao", "ms"),
    CALIBRACAO_SAIDA("calibracao.saida", "saida"),
    CALIBRACAO_GUARDADO("calibracao.guardado"),
    SAIDA_ALTO_FALANTE("calibracao.saida_alto_falante"),
    SAIDA_FONE_COM_FIO("calibracao.saida_fone_com_fio"),
    SAIDA_BLUETOOTH("calibracao.saida_bluetooth"),
    SAIDA_USB("calibracao.saida_usb"),
    SAIDA_OUTRA("calibracao.saida_outra"),
    CALIBRACAO_NAO_MEDIU("calibracao.nao_mediu"),
    CALIBRACAO_SEM_HORARIO_DO_SOM("calibracao.sem_horario_do_som"),
    CALIBRACAO_POUCAS_TECLAS("calibracao.poucas_teclas", "casados", "cliques", "minimo"),
    CALIBRACAO_ESPALHADO("calibracao.espalhado", "variacao", "maxima"),
    CALIBRACAO_ATRASO_GRANDE_DEMAIS("calibracao.atraso_grande_demais", "ms"),
    CALIBRACAO_ATRASO_GRANDE_DEMAIS_BLUETOOTH("calibracao.atraso_grande_demais_bluetooth"),
    CALIBRACAO_ADIANTADO_DEMAIS("calibracao.adiantado_demais", "ms"),
    CALIBRACAO_PIANO_DESCONECTOU("calibracao.piano_desconectou"),
    CALIBRACAO_SOM_FALHOU("calibracao.som_falhou"),
    CALIBRACAO_SAIDA_MUDOU("calibracao.saida_mudou"),
    CALIBRACAO_NAO_GUARDOU("calibracao.nao_guardou"),
    CALIBRACAO_PAROU("calibracao.parou"),
    CALIBRACAO_CONTINUA_VALENDO("calibracao.continua_valendo", "saida"),
    CALIBRACAO_CONTINUA_VALENDO_SEM_SAIDA("calibracao.continua_valendo_sem_saida"),
    ;

    val marcadores: Set<String> = marcadores.toSet()
}

/**
 * Os textos do `feedback_pt.json`, lidos por [lerTextosDeFeedback]. Todo texto que o aluno vê e que
 * depende da execução (avisos da tela Tocando, relatório, progresso, Preparação) sai daqui.
 */
class TextosDeFeedback internal constructor(private val textos: Map<Texto, String>) {

    /**
     * O [texto] com cada marcador (`{nome}`) trocado pelo valor dado. Os [valores] têm de ser
     * exatamente os [Texto.marcadores] (um erro de programação, se não forem).
     */
    fun formatar(texto: Texto, vararg valores: Pair<String, Any>): String {
        val dados = valores.toMap()
        require(dados.size == valores.size && dados.keys == texto.marcadores) {
            "${texto.chave} usa os marcadores ${texto.marcadores}, mas recebeu ${valores.map { it.first }}"
        }
        return MARCADOR.replace(textos.getValue(texto)) { dados.getValue(it.groupValues[1]).toString() }
    }

    /** O texto bruto, ainda com os marcadores (para os testes e a conferência). */
    fun bruto(texto: Texto): String = textos.getValue(texto)

    internal companion object {
        val MARCADOR = Regex("""\{([a-z_]+)\}""")
    }
}

/**
 * Lê o `feedback_pt.json` a partir do texto [json]: um objeto de seções (`notas`, `maos`, `tocando`,
 * `relatorio`…), cada uma com os textos pelo nome. Recusa, com [io.github.onofrematheus.piano.core.model.DadosInvalidosException]
 * e o motivo em pt-BR: texto faltando, texto que o código não conhece (um nome trocado), texto vazio,
 * marcador que o código não preenche e marcador que o código preenche mas o texto não usa.
 */
fun lerTextosDeFeedback(json: String): TextosDeFeedback =
    lerDados(json, FORMATO, "feedback_pt.json") { secoes ->
        val lidos = secoes.flatMap { (secao, textos) -> textos.map { (nome, texto) -> "$secao.$nome" to texto } }.toMap()
        val porChave = Texto.entries.associateBy { it.chave }
        val desconhecidos = lidos.keys - porChave.keys
        require(desconhecidos.isEmpty()) { "textos que o app não usa (nome trocado?): ${desconhecidos.sorted()}" }
        val faltando = porChave.keys - lidos.keys
        require(faltando.isEmpty()) { "faltam os textos ${faltando.sorted()}" }
        val textos = Texto.entries.associateWith { texto ->
            val valor = lidos.getValue(texto.chave)
            require(valor.isNotBlank()) { "${texto.chave}: texto vazio" }
            val usados = TextosDeFeedback.MARCADOR.findAll(valor).map { it.groupValues[1] }.toSet()
            val sobrando = usados - texto.marcadores
            require(sobrando.isEmpty()) {
                "${texto.chave}: o app não preenche ${sobrando.sorted().joinToString { "{$it}" }}; " +
                    "use só ${texto.marcadores.sorted().joinToString { "{$it}" }.ifEmpty { "texto sem marcadores" }}"
            }
            val semUso = texto.marcadores - usados
            require(semUso.isEmpty()) { "${texto.chave}: o texto precisa usar ${semUso.sorted().joinToString { "{$it}" }}" }
            valor
        }
        TextosDeFeedback(textos)
    }

private val FORMATO = MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))
