package io.github.onofrematheus.piano.dados

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import io.github.onofrematheus.piano.core.calibracao.Calibracao
import io.github.onofrematheus.piano.core.calibracao.CalibracaoSalva
import io.github.onofrematheus.piano.core.calibracao.MedicaoDaCalibracao
import io.github.onofrematheus.piano.core.metronomo.SaidaDeAudio
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * A migração do banco, da versão 1 (só as execuções) para a 2 (com a tabela `calibracao`): um banco
 * criado exatamente como o esquema versionado da versão 1 (`app/schemas/.../1.json`) abre na versão 2
 * sem perder as execuções. Se o SQL da migração não bater com o que o Room espera da versão 2, o Room
 * recusa abrir o banco, e o teste falha.
 */
@RunWith(RobolectricTestRunner::class)
class MigracaoDoBancoTest {

    private val contexto = RuntimeEnvironment.getApplication()

    @Before
    @After
    fun apagar() {
        contexto.deleteDatabase(NOME)
    }

    @Test
    fun `da versão 1 para a 2, as execuções ficam e as calibrações passam a ser guardadas`() = runBlocking {
        val eventos = byteArrayOf(1, 2, 3, 4, 5)
        criarNaVersao1 { db ->
            val linha = ContentValues().apply {
                put("exercicio", "hanon-01")
                put("fase", 1)
                put("inicio_epoch_ms", 1_700_000_000_000L)
                put("situacao", "aprovada")
                put("concluiu_a_fase", 1)
                put("resumo_json", "{}")
                put("eventos_brutos", eventos)
                put("versao_do_app", "build-60")
                putNull("aparelho_midi")
                put("versao_do_formato", 1)
                put("versao_das_regras", 1)
                put("blocos_perdidos", 0L)
            }
            db.insertOrThrow("execucao", null, linha)
        }

        val banco = Room.databaseBuilder(contexto, BancoDoPianoCoach::class.java, NOME)
            .addMigrations(*BancoDoPianoCoach.MIGRACOES)
            .build()
        try {
            val registros = banco.execucoes().registros("hanon-01")
            assertEquals(1, registros.size)
            assertEquals(1, registros[0].fase)
            assertEquals("aprovada", registros[0].situacao)
            assertEquals(true, registros[0].concluiuAFase)
            assertArrayEquals(eventos, banco.execucoes().eventosBrutos(1))

            val calibracoes = RepositorioRoomDeCalibracoes(banco.calibracoes())
            assertEquals(emptyList<Any>(), calibracoes.ultimasPorSaida())
            val calibracao = calibracao(atrasoNs = 42_000_000)
            val id = calibracoes.salvar(calibracao)
            assertEquals(listOf(calibracao.salva(id)), calibracoes.ultimasPorSaida())
            assertEquals(2, banco.openHelper.readableDatabase.version)
        } finally {
            banco.close()
        }
    }

    @Test
    fun `um banco novo nasce na versão 2 e vale a última calibração de cada saída`() = runBlocking {
        val banco = Room.inMemoryDatabaseBuilder(contexto, BancoDoPianoCoach::class.java).build()
        try {
            val calibracoes = RepositorioRoomDeCalibracoes(banco.calibracoes())
            assertEquals(emptyList<Any>(), calibracoes.ultimasPorSaida())
            assertEquals(emptyList<Any>(), calibracoes.observarUltimasPorSaida().first())
            val bluetooth = calibracao(atrasoNs = 120_000_000, saida = SaidaDeAudio.BLUETOOTH)
            val altoFalante = calibracao(atrasoNs = 40_000_000, saida = SaidaDeAudio.ALTO_FALANTE)
            val desconhecida = calibracao(atrasoNs = -12_000_000, saida = SaidaDeAudio.DESCONHECIDA)
            val altoFalanteDeNovo = calibracao(atrasoNs = 38_000_000, saida = SaidaDeAudio.ALTO_FALANTE)
            val idDoBluetooth = calibracoes.salvar(bluetooth)
            calibracoes.salvar(altoFalante)
            val idDaDesconhecida = calibracoes.salvar(desconhecida)
            val idDoAltoFalante = calibracoes.salvar(altoFalanteDeNovo)
            assertEquals(idDoBluetooth + 3, idDoAltoFalante)
            // A última de cada saída, na ordem do id. Volta igual, inclusive o atraso negativo, a saída e a
            // medição (relativa ao primeiro clique, com o diagnóstico do som).
            val esperadas = listOf(
                bluetooth.salva(idDoBluetooth),
                desconhecida.salva(idDaDesconhecida),
                altoFalanteDeNovo.salva(idDoAltoFalante),
            )
            assertEquals(esperadas, calibracoes.ultimasPorSaida())
            assertEquals(esperadas, calibracoes.observarUltimasPorSaida().first())
        } finally {
            banco.close()
        }
    }

    @Test
    fun `uma linha que não pode ser lida é pulada, e a boa vale`() = runBlocking {
        val banco = Room.inMemoryDatabaseBuilder(contexto, BancoDoPianoCoach::class.java).build()
        try {
            val calibracoes = RepositorioRoomDeCalibracoes(banco.calibracoes())
            val boa = calibracao(atrasoNs = 40_000_000, saida = SaidaDeAudio.ALTO_FALANTE)
            val idDaBoa = calibracoes.salvar(boa)
            // Uma linha com a medição corrompida, de outra saída e mais nova que a boa.
            banco.calibracoes().inserir(
                CalibracaoEntidade(
                    inicioEpochMs = 1_700_000_200_000L,
                    atrasoNs = 120_000_000,
                    dispersaoNs = 3_000_000,
                    cliquesCasados = 12,
                    cliques = 12,
                    saidaDeAudio = SaidaDeAudio.BLUETOOTH.codigo,
                    versaoDoApp = "build-61",
                    versaoDasRegras = 2,
                    medicaoJson = "{\"versao\":2,\"bpm\":",
                ),
            )
            assertEquals(listOf(boa.salva(idDaBoa)), calibracoes.ultimasPorSaida())
            assertEquals(listOf(boa.salva(idDaBoa)), calibracoes.observarUltimasPorSaida().first())
        } finally {
            banco.close()
        }
    }

    @Test
    fun `o Flow das calibrações emite de novo depois de guardar uma`() = runBlocking {
        val banco = Room.inMemoryDatabaseBuilder(contexto, BancoDoPianoCoach::class.java).build()
        val recebidas = Channel<List<CalibracaoSalva>>(Channel.UNLIMITED)
        val calibracoes = RepositorioRoomDeCalibracoes(banco.calibracoes())
        val observando = launch(Dispatchers.IO) { calibracoes.observarUltimasPorSaida().collect { recebidas.send(it) } }
        try {
            assertEquals(emptyList<CalibracaoSalva>(), withTimeout(ESPERA_MS) { recebidas.receive() })
            val altoFalante = calibracao(atrasoNs = 40_000_000, saida = SaidaDeAudio.ALTO_FALANTE)
            val id = calibracoes.salvar(altoFalante)
            assertEquals(listOf(altoFalante.salva(id)), withTimeout(ESPERA_MS) { recebidas.receive() })
        } finally {
            observando.cancel()
            banco.close()
        }
    }

    /** Uma calibração aceita, com a medição já relativa (como o `:core` a guarda). */
    private fun calibracao(atrasoNs: Long, saida: SaidaDeAudio = SaidaDeAudio.ALTO_FALANTE): Calibracao {
        val intervalo = 1_000_000_000L
        val cliques = List(16) { it * intervalo }
        val toques = List(12) { (it + 4) * intervalo + atrasoNs }
        return Calibracao(
            inicioEpochMs = 1_700_000_100_000L,
            atrasoNs = atrasoNs,
            dispersaoNs = 3_000_000,
            cliquesCasados = 12,
            cliques = 12,
            saida = saida,
            versaoDoApp = "build-61",
            versaoDasRegras = 2,
            medicao = MedicaoDaCalibracao(
                bpm = 60,
                temposPorCompasso = 2,
                temposDeContagem = 4,
                cliquesNs = cliques,
                toquesNs = toques,
                saltosDoRelogio = 1,
                saidaNoInicio = saida,
                saidaNoFim = saida,
            ),
        )
    }

    /**
     * Cria o arquivo do banco na versão 1 com o SQL do esquema versionado (tabelas, índices e a tabela
     * do Room com o hash da versão 1) e deixa [preencher] inserir as linhas.
     */
    private fun criarNaVersao1(preencher: (SQLiteDatabase) -> Unit) {
        val esquema = JSONObject(esquemaDaVersao1().readText()).getJSONObject("database")
        assertEquals(1, esquema.getInt("version"))
        val arquivo = contexto.getDatabasePath(NOME)
        arquivo.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(arquivo, null)
        try {
            val entidades = esquema.getJSONArray("entities")
            for (i in 0 until entidades.length()) {
                val entidade = entidades.getJSONObject(i)
                val tabela = entidade.getString("tableName")
                db.execSQL(entidade.getString("createSql").replace(MARCADOR_DA_TABELA, tabela))
                val indices = entidade.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace(MARCADOR_DA_TABELA, tabela))
                }
            }
            val preparo = esquema.getJSONArray("setupQueries")
            for (i in 0 until preparo.length()) db.execSQL(preparo.getString(i))
            preencher(db)
            db.version = 1
        } finally {
            db.close()
        }
    }

    /** O `1.json` versionado. Os testes rodam na pasta do módulo `app`; a raiz do projeto fica de reserva. */
    private fun esquemaDaVersao1(): File =
        listOf(File(CAMINHO_DO_ESQUEMA), File("app", CAMINHO_DO_ESQUEMA)).firstOrNull { it.isFile }
            ?: error("Esquema da versão 1 não encontrado em $CAMINHO_DO_ESQUEMA (pasta atual: ${File(".").absolutePath})")

    private companion object {
        const val NOME = "migracao-teste.db"
        const val ESPERA_MS = 5_000L
        const val CAMINHO_DO_ESQUEMA = "schemas/io.github.onofrematheus.piano.dados.BancoDoPianoCoach/1.json"
        const val MARCADOR_DA_TABELA = "\${TABLE_NAME}"
    }
}
