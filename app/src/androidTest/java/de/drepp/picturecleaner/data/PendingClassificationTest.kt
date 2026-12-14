package de.drepp.picturecleaner.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingClassificationTest {
    @Test
    fun pendingAndFailedRowsRemainRetryableAndCannotBeCandidates() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.images()
            dao.insertAll(
                listOf(
                    ImageEntry(originalPath = "pending", currentPath = "pending", sizeBytes = 1, score = -1f, state = ImageState.SCORED),
                    ImageEntry(originalPath = "failed", currentPath = "failed", sizeBytes = 1, score = -2f, state = ImageState.QUARANTINED),
                    ImageEntry(originalPath = "kept", currentPath = "kept", sizeBytes = 1, score = -1f, state = ImageState.KEPT),
                    ImageEntry(originalPath = "current", currentPath = "current", sizeBytes = 1, score = 0.9f, state = ImageState.SCORED, embedding = byteArrayOf(1)),
                ),
            )
            assertEquals(listOf("current"), dao.candidates(0.8f).map { it.originalPath })
            assertEquals(2, dao.observePendingEmbeddings().first())
            assertEquals(1, dao.observeFailedEmbeddings().first())

            val first = dao.withoutEmbedding(0, 1).single()
            dao.update(first.copy(score = 0.95f, embedding = byteArrayOf(2)))
            val remaining = dao.withoutEmbedding(first.id, 10)
            assertEquals(listOf("failed", "kept"), remaining.map { it.originalPath })
            assertEquals(ImageState.QUARANTINED, remaining[0].state)
            assertEquals(ImageState.KEPT, remaining[1].state)
            assertEquals(setOf("pending", "current"), dao.candidates(0.8f).map { it.originalPath }.toSet())
            assertEquals(2, dao.countMissingEmbeddings())
        } finally {
            db.close()
        }
    }
}
