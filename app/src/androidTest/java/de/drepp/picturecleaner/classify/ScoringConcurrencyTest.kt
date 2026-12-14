package de.drepp.picturecleaner.classify

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.drepp.picturecleaner.data.AppDatabase
import de.drepp.picturecleaner.data.ImageEntry
import de.drepp.picturecleaner.data.ImageState
import de.drepp.picturecleaner.data.Label
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScoringConcurrencyTest {
    @Test
    fun decisionWaitsForScanBeforeTrainingAndRescoring() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val scoring = Scoring.get(context)
        val path = "concurrency-test-${UUID.randomUUID()}"
        val embedding = FloatArray(512) { if (it == 0) 1f else 0f }.toBytes()
        val holding = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        var id = 0L
        try {
            val scan = async(Dispatchers.IO) {
                scoring.exclusive {
                    id = db.images().insert(ImageEntry(
                        originalPath = path, currentPath = path, sizeBytes = 1,
                        score = -1f, state = ImageState.SCORED,
                    ))
                    holding.complete(Unit)
                    release.await()
                    val pending = checkNotNull(db.images().findByPath(path))
                    db.images().update(pending.copy(embedding = embedding))
                }
            }
            withTimeout(10_000) { holding.await() }
            val decision = async(Dispatchers.IO) {
                started.complete(Unit)
                scoring.exclusive {
                    entered.complete(Unit)
                    val current = checkNotNull(db.images().findByPath(path))
                    val currentEmbedding = checkNotNull(current.embedding)
                    db.labels().upsert(listOf(Label.userDecision(path, currentEmbedding, junk = true)))
                    scoring.rescoreAllLocked()
                }
            }
            withTimeout(10_000) { started.await() }
            assertNull(withTimeoutOrNull(200) { entered.await() })
            release.complete(Unit)
            withTimeout(30_000) { scan.await(); decision.await() }
            val row = checkNotNull(db.images().findByPath(path))
            check(row.score in 0f..1f)
            assertEquals(1, db.labels().all().count { it.originalPath == path && it.embedding.contentEquals(embedding) })
        } finally {
            release.complete(Unit)
            if (id != 0L) db.images().delete(id)
            db.labels().delete(path)
        }
    }
}
