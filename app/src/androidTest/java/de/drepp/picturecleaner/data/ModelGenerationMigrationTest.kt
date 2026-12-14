package de.drepp.picturecleaner.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.drepp.picturecleaner.classify.toBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelGenerationMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun upgradeInvalidatesOldModelWithoutChangingMediaState() {
        val db = helper.createDatabase("model-generation-migration", 3)
        db.execSQL(
            "INSERT INTO images (id, originalPath, currentPath, sizeBytes, score, state, embedding) VALUES " +
                "(1, '/media/a', '/media/a', 10, 0.9, 'SCORED', X'0102'), " +
                "(2, '/media/b', '/quarantine/b', 20, 0.8, 'QUARANTINED', X'0304'), " +
                "(3, '/media/c', '/media/c', 30, 0.1, 'KEPT', X'0506')",
        )
        db.execSQL(
            "INSERT INTO labels (originalPath, embedding, junk, decidedAt, isReference) VALUES " +
                "('/deleted', X'01', 1, 1, 0), ('/camera/reference', X'02', 0, 1, 1)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(
            "model-generation-migration", 4, true, AppDatabase.MIGRATION_3_4,
        )
        migrated.query("SELECT originalPath, currentPath, sizeBytes, state, score, embedding FROM images ORDER BY id").use {
            val expected = listOf(
                listOf("/media/a", "/media/a", "10", "SCORED"),
                listOf("/media/b", "/quarantine/b", "20", "QUARANTINED"),
                listOf("/media/c", "/media/c", "30", "KEPT"),
            )
            for (row in expected) {
                check(it.moveToNext())
                assertEquals(row, (0..3).map(it::getString))
                assertEquals(-1f, it.getFloat(4))
                check(it.isNull(5))
            }
            check(!it.moveToNext())
        }
        migrated.query("SELECT COUNT(*) FROM labels").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        migrated.query("SELECT generation FROM model_generation WHERE id = 1").use {
            check(it.moveToFirst())
            assertEquals(AppDatabase.MODEL_GENERATION, it.getInt(0))
        }
        migrated.close()
    }

    @Test
    fun freshInstallStartsWithCurrentGeneration() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.MODEL_CALLBACK)
            .allowMainThreadQueries()
            .build()
        try {
            db.openHelper.writableDatabase.query("SELECT generation FROM model_generation WHERE id = 1").use {
                check(it.moveToFirst())
                assertEquals(AppDatabase.MODEL_GENERATION, it.getInt(0))
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun upgradePreservesExistingRowsWithoutCreatingPendingDecisions() {
        val db = helper.createDatabase("pending-decision-migration", 4)
        db.execSQL(
            "INSERT INTO images (originalPath, currentPath, sizeBytes, score, state, embedding) " +
                "VALUES ('kept-file', 'kept-file', 1, -1, 'KEPT', NULL)",
        )
        db.close()
        val migrated = helper.runMigrationsAndValidate(
            "pending-decision-migration", 5, true, AppDatabase.MIGRATION_4_5,
        )
        migrated.query("SELECT state, pendingKeepDecision FROM images").use {
            check(it.moveToFirst())
            assertEquals("KEPT", it.getString(0))
            assertEquals(0, it.getInt(1))
        }
        migrated.close()
    }

    @Test
    fun concurrentAccessWaitsForMigrationBeforeWritingNewDecisions() = runBlocking {
        val name = "model-generation-concurrent"
        val legacy = helper.createDatabase(name, 3)
        legacy.execSQL(
            "INSERT INTO images (originalPath, currentPath, sizeBytes, score, state, embedding) " +
                "VALUES ('old-file', 'old-file', 1, 0.9, 'KEPT', X'01')",
        )
        legacy.execSQL(
            "INSERT INTO labels (originalPath, embedding, junk, decidedAt, isReference) " +
                "VALUES ('old-decision', X'01', 1, 1, 0)",
        )
        legacy.close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .build()
        try {
            val scan = async(Dispatchers.IO) {
                val image = db.images().all().single()
                assertNull(image.embedding)
                assertEquals(-1f, image.score, 0f)
                assertEquals(ImageState.KEPT, image.state)
            }
            val decision = async(Dispatchers.IO) {
                assertTrue(db.labels().all().none { it.originalPath == "old-decision" })
                val embedding = FloatArray(512) { if (it == 0) 1f else 0f }.toBytes()
                db.labels().upsert(listOf(Label.userDecision("new-decision", embedding, junk = true)))
            }
            scan.await()
            decision.await()
            assertEquals(listOf("new-decision"), db.labels().all().map { it.originalPath })
        } finally {
            db.close()
        }
    }
}
