package io.github.onofrematheus.piano.dados

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * A tabela `calibracao` (versão 2 do banco): uma linha por calibração do atraso aceita
 * (docs/decisoes/0008-metronomo-e-calibracao.md). Vale a última; as anteriores ficam como histórico.
 * Os nomes das colunas são fixos (`@ColumnInfo`), como na tabela `execucao`.
 */
@Entity(tableName = "calibracao")
class CalibracaoEntidade(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    /** Relógio de parede no Começar: só para a data. */
    @ColumnInfo(name = "inicio_epoch_ms") val inicioEpochMs: Long,
    /** O atraso medido (a mediana de tecla − clique), em nanossegundos. Pode ser negativo. */
    @ColumnInfo(name = "atraso_ns") val atrasoNs: Long,
    /** A dispersão dos toques em volta do atraso (MAD), em nanossegundos. */
    @ColumnInfo(name = "dispersao_ns") val dispersaoNs: Long,
    @ColumnInfo(name = "cliques_casados") val cliquesCasados: Int,
    @ColumnInfo(name = "cliques") val cliques: Int,
    /** `SaidaDeAudio.codigo`: `alto_falante`, `fone_com_fio`, `bluetooth`, `usb`, `outra` ou `desconhecida`. */
    @ColumnInfo(name = "saida_de_audio") val saidaDeAudio: String,
    @ColumnInfo(name = "versao_do_app") val versaoDoApp: String,
    @ColumnInfo(name = "versao_das_regras") val versaoDasRegras: Int,
    /** `MedicaoDaCalibracao.paraJson()`: os instantes dos cliques e das teclas, para recalcular depois. */
    @ColumnInfo(name = "medicao_json") val medicaoJson: String,
)

/** Consultas da tabela `calibracao`. "A última" é a de maior id: a salva por último. */
@Dao
interface CalibracaoDao {

    @Insert
    suspend fun inserir(calibracao: CalibracaoEntidade): Long

    @Query("SELECT * FROM calibracao ORDER BY id DESC LIMIT 1")
    suspend fun ultima(): CalibracaoEntidade?
}
