package de.drepp.picturecleaner

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.drepp.picturecleaner.data.AppDatabase
import de.drepp.picturecleaner.data.ImageState
import de.drepp.picturecleaner.files.Quarantine
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareActivityIntegrationTest {
    @Test
    fun sharingAnImageMovesItAndCreatesACurrentModelDecision() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(
            "appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow",
        )).bufferedReader().use { it.readText() }
        check(Environment.isExternalStorageManager())
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        check(pictures.isDirectory || pictures.mkdirs())
        val file = File(pictures, "picturecleaner-share-test-${UUID.randomUUID()}.png").canonicalFile
        val db = AppDatabase.get(context)
        var activity: android.app.Activity? = null
        try {
            val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.BLUE)
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
            val scanned = CompletableDeferred<Uri?>()
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf("image/png")) { _, uri ->
                scanned.complete(uri)
            }
            val uri = checkNotNull(withTimeout(30_000) { scanned.await() })
            val intent = Intent(context, ShareActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val started = instrumentation.startActivitySync(intent)
            activity = started
            val buttonText = context.getString(R.string.share_confirm)
            withTimeout(30_000) {
                while (true) {
                    val root = instrumentation.uiAutomation.rootInActiveWindow
                    fun findText(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
                        if (node.text?.toString() == buttonText) return node
                        for (index in 0 until node.childCount) {
                            node.getChild(index)?.let { child -> findText(child)?.let { return it } }
                        }
                        return null
                    }
                    val button = root?.let(::findText)?.parent
                    if (button != null) {
                        val bounds = Rect().also { button.getBoundsInScreen(it) }
                        check(!bounds.isEmpty)
                        val now = SystemClock.uptimeMillis()
                        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN,
                            bounds.exactCenterX(), bounds.exactCenterY(), 0)
                        val up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP,
                            bounds.exactCenterX(), bounds.exactCenterY(), 0)
                        try {
                            down.source = InputDevice.SOURCE_TOUCHSCREEN
                            up.source = InputDevice.SOURCE_TOUCHSCREEN
                            check(instrumentation.uiAutomation.injectInputEvent(down, true))
                            check(instrumentation.uiAutomation.injectInputEvent(up, true))
                        } finally {
                            down.recycle()
                            up.recycle()
                        }
                        break
                    }
                    delay(100)
                }
            }
            withTimeout(300_000) {
                while (!started.isFinishing) delay(100)
            }
            val row = checkNotNull(db.images().findByPath(file.path))
            val label = db.labels().all().single { it.originalPath == file.path }
            assertEquals(ImageState.QUARANTINED, row.state)
            assertTrue(File(row.currentPath).isFile)
            assertTrue(label.junk)
            assertEquals(512 * 4, label.embedding.size)
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            db.images().findByPath(file.path)?.let { entry ->
                val quarantine = Quarantine(context)
                val moved = File(entry.currentPath)
                check(moved.canonicalFile.parentFile == quarantine.dir.canonicalFile)
                check(quarantine.moveBack(moved, file.path) != null)
                db.images().delete(entry.id)
            }
            db.labels().delete(file.path)
            file.delete()
        }
    }
}
