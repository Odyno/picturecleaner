package de.drepp.picturecleaner.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LabelProvenanceMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun marksOnlyLegacyCameraReferenceRowsAsReferences() {
        val database = helper.createDatabase(TEST_DATABASE, 2)
        database.execSQL(
            "INSERT INTO labels (originalPath, embedding, junk, decidedAt) VALUES " +
                "('/storage/emulated/0/DCIM/Camera/reference.jpg', X'00', 0, 1), " +
                "('/storage/emulated/0/DCIM/Camera/shared-junk.jpg', X'00', 1, 1), " +
                "('/storage/emulated/0/DCIM/Camera/shared-keep.jpg', X'00', 0, 1), " +
                "('/storage/emulated/0/Android/media/com.whatsapp/keep.jpg', X'00', 0, 1)",
        )
        database.execSQL(
            "INSERT INTO images (originalPath, currentPath, sizeBytes, score, state, embedding) " +
                "VALUES ('/storage/emulated/0/DCIM/Camera/shared-keep.jpg', " +
                "'/storage/emulated/0/Pictures/PictureCleaner/shared-keep.jpg', 10, 0.1, 'KEPT', X'00')",
        )
        database.close()

        val migrated = helper.runMigrationsAndValidate(
            TEST_DATABASE,
            3,
            true,
            AppDatabase.MIGRATION_2_3,
        )
        migrated.query("SELECT originalPath, isReference FROM labels ORDER BY originalPath").use { cursor ->
            val references = buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getInt(1) != 0)
                }
            }
            assertEquals(
                mapOf(
                    "/storage/emulated/0/Android/media/com.whatsapp/keep.jpg" to false,
                    "/storage/emulated/0/DCIM/Camera/reference.jpg" to true,
                    "/storage/emulated/0/DCIM/Camera/shared-junk.jpg" to false,
                    "/storage/emulated/0/DCIM/Camera/shared-keep.jpg" to false,
                ),
                references,
            )
        }
        migrated.close()
    }

    private companion object {
        const val TEST_DATABASE = "label-provenance-migration"
    }
}
