package io.github.onofrematheus.piano.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * O banco local do app (Room), no armazenamento privado do app: o PianoCoach normal, o (PR) e o
 * (teste) têm cada um o seu (ADR 0003).
 *
 * **Mudar o esquema:** suba [version], escreva a `Migration` da versão anterior (em [MIGRACOES]) e um
 * teste dela. O esquema de cada versão fica em `app/schemas/` (versionado; o CI confere). Nunca use
 * `fallbackToDestructiveMigration`: apagaria as execuções do aluno.
 *
 * - Versão 1: a tabela `execucao` (docs/decisoes/0005-execucoes-salvas.md).
 * - Versão 2: a tabela `calibracao` (docs/decisoes/0008-metronomo-e-calibracao.md).
 */
@Database(entities = [ExecucaoEntidade::class, CalibracaoEntidade::class], version = 2, exportSchema = true)
abstract class BancoDoPianoCoach : RoomDatabase() {

    abstract fun execucoes(): ExecucaoDao

    abstract fun calibracoes(): CalibracaoDao

    companion object {
        const val NOME_DO_ARQUIVO = "pianocoach.db"

        /** Da versão 1 para a 2: cria a tabela `calibracao`, vazia. As execuções não mudam. */
        val MIGRACAO_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // O mesmo SQL que o Room gera para a CalibracaoEntidade (app/schemas/.../2.json).
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `calibracao` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`inicio_epoch_ms` INTEGER NOT NULL, " +
                        "`atraso_ns` INTEGER NOT NULL, " +
                        "`dispersao_ns` INTEGER NOT NULL, " +
                        "`cliques_casados` INTEGER NOT NULL, " +
                        "`cliques` INTEGER NOT NULL, " +
                        "`saida_de_audio` TEXT NOT NULL, " +
                        "`versao_do_app` TEXT NOT NULL, " +
                        "`versao_das_regras` INTEGER NOT NULL, " +
                        "`medicao_json` TEXT NOT NULL)",
                )
            }
        }

        /** Todas as migrações, em ordem. */
        val MIGRACOES: Array<Migration> = arrayOf(MIGRACAO_1_2)

        /** Monta o banco; ele só é aberto (IO) na primeira consulta, fora da main thread. */
        fun criar(contexto: Context): BancoDoPianoCoach =
            Room.databaseBuilder(contexto.applicationContext, BancoDoPianoCoach::class.java, NOME_DO_ARQUIVO)
                .addMigrations(*MIGRACOES)
                .build()
    }
}
