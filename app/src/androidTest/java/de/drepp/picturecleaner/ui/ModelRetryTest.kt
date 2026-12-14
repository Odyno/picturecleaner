package de.drepp.picturecleaner.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.drepp.picturecleaner.data.AppDatabase
import de.drepp.picturecleaner.data.ImageEntry
import de.drepp.picturecleaner.data.ImageState
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelRetryTest {
    @Test
    fun unavailableMediaCanBeRetriedWithoutLosingReviewStateOrOldDecisions() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dao = AppDatabase.get(context).images()
        val labels = AppDatabase.get(context).labels()
        val kept = File.createTempFile("retry-kept-", ".png", context.cacheDir)
        val missing = File.createTempFile("retry-quarantine-", ".png", context.cacheDir)
        check(missing.delete())
        val missingId = dao.insert(ImageEntry(
            originalPath = missing.path, currentPath = missing.path, sizeBytes = 1,
            score = -1f, state = ImageState.QUARANTINED,
        ))
        val additional = List(15) { index ->
            val file = File.createTempFile("retry-missing-", ".png", context.cacheDir)
            check(file.delete())
            dao.insert(ImageEntry(
                originalPath = file.path, currentPath = file.path, sizeBytes = 1,
                score = -1f, state = if (index == 0) ImageState.SCORED else ImageState.KEPT,
            ))
        }
        val keptId = dao.insert(ImageEntry(
            originalPath = kept.path, currentPath = kept.path, sizeBytes = 1,
            score = -1f, state = ImageState.KEPT,
        ))
        val vm = MainViewModel(context.applicationContext as Application)
        val interrupted = MainViewModel(context.applicationContext as Application)
        try {
            writeImage(kept)
            interrupted.scan()
            withTimeout(300_000) {
                while (interrupted.progress.value?.done != 16) {
                    checkNotNull(interrupted.progress.value)
                    delay(50)
                }
            }
            interrupted.viewModelScope.cancel()
            waitUntilFinished(interrupted)
            assertNull(checkNotNull(dao.findByPath(kept.path)).embedding)
            assertEquals(ImageState.QUARANTINED, checkNotNull(dao.findByPath(missing.path)).state)
            assertTrue(dao.candidates(0f).none { it.id == keptId || it.id == missingId || it.id in additional })
            vm.scan()
            waitUntilFinished(vm)
            val first = checkNotNull(dao.findByPath(kept.path))
            val failed = checkNotNull(dao.findByPath(missing.path))
            assertEquals(ImageState.KEPT, first.state)
            assertNotNull(first.embedding)
            assertEquals(ImageState.QUARANTINED, failed.state)
            assertEquals(MainViewModel.UNREADABLE, failed.score, 0f)
            assertNull(failed.embedding)

            writeImage(missing)
            vm.scan()
            waitUntilFinished(vm)
            val retried = checkNotNull(dao.findByPath(missing.path))
            assertEquals(ImageState.QUARANTINED, retried.state)
            assertNotNull(retried.embedding)
            assertEquals(0, labels.all().count { it.originalPath == kept.path || it.originalPath == missing.path })
        } finally {
            vm.viewModelScope.cancel()
            interrupted.viewModelScope.cancel()
            dao.delete(keptId)
            dao.delete(missingId)
            additional.forEach { dao.delete(it) }
            labels.delete(kept.path)
            labels.delete(missing.path)
            kept.delete()
            missing.delete()
        }
    }

    private suspend fun waitUntilFinished(vm: MainViewModel) = withTimeout(300_000) {
        while (vm.progress.value != null) delay(100)
    }

    private fun writeImage(file: File) {
        val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.BLUE)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }
}
