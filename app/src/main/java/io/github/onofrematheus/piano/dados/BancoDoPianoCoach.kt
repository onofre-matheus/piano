package io.github.onofrematheus.piano.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * O banco local do app (Room), no armazenamento privado do app: o PianoCoach normal, o (PR) e o
 * (teste) têm cada um o seu (ADR 0003).
 *
 * **Mudar o esquema:** suba [version], escreva a `Migration` da versão anterior e um teste dela. O
 * esquema de cada versão fica em `app/schemas/` (versionado; o CI confere). Nunca use
 * `fallbackToDestructiveMigration`: apagaria as execuções do aluno.
 */
@Database(entities = [ExecucaoEntidade::class], version = 1, exportSchema = true)
abstract class BancoDoPianoCoach : RoomDatabase() {

    abstract fun execucoes(): ExecucaoDao

    companion object {
        const val NOME_DO_ARQUIVO = "pianocoach.db"

        /** Monta o banco; ele só é aberto (IO) na primeira consulta, fora da main thread. */
        fun criar(contexto: Context): BancoDoPianoCoach =
            Room.databaseBuilder(contexto.applicationContext, BancoDoPianoCoach::class.java, NOME_DO_ARQUIVO).build()
    }
}
