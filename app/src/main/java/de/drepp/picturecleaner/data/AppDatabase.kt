package de.drepp.picturecleaner.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ImageEntry::class, Label::class, ModelGeneration::class], version = 5)
abstract class AppDatabase : RoomDatabase() {
    abstract fun images(): ImageDao
    abstract fun labels(): LabelDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE images ADD COLUMN embedding BLOB")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS labels (originalPath TEXT NOT NULL, embedding BLOB NOT NULL, " +
                        "junk INTEGER NOT NULL, decidedAt INTEGER NOT NULL, PRIMARY KEY(originalPath))",
                )
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE labels ADD COLUMN isReference INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE labels SET isReference = 1 " +
                        "WHERE junk = 0 " +
                        "AND originalPath LIKE '%/DCIM/Camera/%' " +
                        "AND NOT EXISTS (SELECT 1 FROM images WHERE images.originalPath = labels.originalPath)",
                )
            }
        }

        internal const val MODEL_GENERATION = 2
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS model_generation " +
                        "(id INTEGER NOT NULL, generation INTEGER NOT NULL, PRIMARY KEY(id))",
                )
                db.execSQL("INSERT INTO model_generation (id, generation) VALUES (1, $MODEL_GENERATION)")
                db.execSQL("DELETE FROM labels")
                db.execSQL("UPDATE images SET embedding = NULL, score = -1")
            }
        }
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE images ADD COLUMN pendingKeepDecision INTEGER NOT NULL DEFAULT 0")
            }
        }
        internal val MODEL_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("INSERT INTO model_generation (id, generation) VALUES (1, $MODEL_GENERATION)")
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "picturecleaner.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .addCallback(MODEL_CALLBACK)
                .build().also { instance = it }
        }
    }
}
