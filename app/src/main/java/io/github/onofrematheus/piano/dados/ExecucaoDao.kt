package io.github.onofrematheus.piano.dados

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/** Consultas da tabela `execucao`. "Em ordem" é a ordem do id: a ordem em que as execuções foram salvas. */
@Dao
interface ExecucaoDao {

    @Insert
    suspend fun inserir(execucao: ExecucaoEntidade): Long

    @Query(
        "SELECT id, exercicio, fase, inicio_epoch_ms, situacao, concluiu_a_fase, resumo_json, " +
            "versao_do_app, aparelho_midi, versao_do_formato, versao_das_regras, blocos_perdidos " +
            "FROM execucao WHERE exercicio = :exercicio AND fase = :fase ORDER BY id",
    )
    suspend fun historico(exercicio: String, fase: Int): List<ExecucaoSemEventos>

    @Query("SELECT fase, situacao, concluiu_a_fase FROM execucao WHERE exercicio = :exercicio ORDER BY id")
    suspend fun registros(exercicio: String): List<RegistroDaExecucao>

    @Query("SELECT eventos_brutos FROM execucao WHERE id = :id")
    suspend fun eventosBrutos(id: Long): ByteArray?
}
