package io.github.onofrematheus.piano.dados

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A tabela `execucao`: uma linha por [io.github.onofrematheus.piano.core.execucao.Execucao] salva.
 * Os nomes das colunas são fixos (`@ColumnInfo`): renomear uma propriedade não muda o esquema.
 * Mudar o esquema exige subir a versão do banco e escrever a migração (ver [BancoDoPianoCoach]).
 */
@Entity(tableName = "execucao", indices = [Index(value = ["exercicio", "fase"])])
class ExecucaoEntidade(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "exercicio") val exercicio: String,
    @ColumnInfo(name = "fase") val fase: Int,
    /** Relógio de parede no início: só para a data no histórico. */
    @ColumnInfo(name = "inicio_epoch_ms") val inicioEpochMs: Long,
    /** `SituacaoDaExecucao.codigo`: `aprovada`, `reprovada` ou `nao_conta_<motivo>`. */
    @ColumnInfo(name = "situacao") val situacao: String,
    /** A execução concluiu a fase pela regra em vigor quando foi salva (permanente). */
    @ColumnInfo(name = "concluiu_a_fase") val concluiuAFase: Boolean,
    /** `ResumoDoModoEspera.paraJson()`: JSON com o campo `versao` (o acerto na primeira sai dele). */
    @ColumnInfo(name = "resumo_json") val resumoJson: String,
    /** `FormatoMidiBruto`: os blocos MIDI como chegaram, comprimidos. */
    @ColumnInfo(name = "eventos_brutos", typeAffinity = ColumnInfo.BLOB) val eventosBrutos: ByteArray,
    @ColumnInfo(name = "versao_do_app") val versaoDoApp: String,
    @ColumnInfo(name = "aparelho_midi") val aparelhoMidi: String?,
    @ColumnInfo(name = "versao_do_formato") val versaoDoFormato: Int,
    @ColumnInfo(name = "versao_das_regras") val versaoDasRegras: Int,
    @ColumnInfo(name = "blocos_perdidos") val blocosPerdidos: Long,
)

/** Uma execução sem os eventos brutos, para o histórico (não carrega o BLOB de cada linha). */
class ExecucaoSemEventos(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "exercicio") val exercicio: String,
    @ColumnInfo(name = "fase") val fase: Int,
    @ColumnInfo(name = "inicio_epoch_ms") val inicioEpochMs: Long,
    @ColumnInfo(name = "situacao") val situacao: String,
    @ColumnInfo(name = "concluiu_a_fase") val concluiuAFase: Boolean,
    @ColumnInfo(name = "resumo_json") val resumoJson: String,
    @ColumnInfo(name = "versao_do_app") val versaoDoApp: String,
    @ColumnInfo(name = "aparelho_midi") val aparelhoMidi: String?,
    @ColumnInfo(name = "versao_do_formato") val versaoDoFormato: Int,
    @ColumnInfo(name = "versao_das_regras") val versaoDasRegras: Int,
    @ColumnInfo(name = "blocos_perdidos") val blocosPerdidos: Long,
)

/** Fase, situação e marca de fase concluída de uma execução: o que a regra de progresso precisa. */
class RegistroDaExecucao(
    @ColumnInfo(name = "fase") val fase: Int,
    @ColumnInfo(name = "situacao") val situacao: String,
    @ColumnInfo(name = "concluiu_a_fase") val concluiuAFase: Boolean,
)
