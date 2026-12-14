package de.drepp.picturecleaner.classify

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.FloatBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.sqrt

@RunWith(AndroidJUnit4::class)
class PackagedModelTest {
    @Test
    fun imageUsesPackagedModelWithSquashedNormalizedRgbInput() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("model-preprocessing-", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(96, 48, Bitmap.Config.ARGB_8888)
        try {
            val pixels = IntArray(96 * 48) { i ->
                if (i % 96 < 24) Color.RED else if (i / 96 < 24) Color.GREEN else Color.BLUE
            }
            bitmap.setPixels(pixels, 0, 96, 0, 0, 96, 48)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val actual = ClipClassifier(context).use { checkNotNull(it.embed(file)) }
            val plane = ClipClassifier.SIZE * ClipClassifier.SIZE
            val scaled = Bitmap.createScaledBitmap(bitmap, ClipClassifier.SIZE, ClipClassifier.SIZE, true)
            val scaledPixels = IntArray(plane)
            scaled.getPixels(scaledPixels, 0, ClipClassifier.SIZE, 0, 0, ClipClassifier.SIZE, ClipClassifier.SIZE)
            scaled.recycle()
            val input = FloatArray(3 * plane) { i ->
                val color = scaledPixels[i % plane]
                val channel = when (i / plane) {
                    0 -> Color.red(color)
                    1 -> Color.green(color)
                    else -> Color.blue(color)
                }
                channel / 127.5f - 1f
            }
            val env = OrtEnvironment.getEnvironment()
            val model = context.assets.open("clip_visual.onnx").use { it.readBytes() }
            val expected = env.createSession(model).use { session ->
                OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, 384, 384)).use { tensor ->
                    session.run(mapOf("image" to tensor)).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        (result[0].value as Array<FloatArray>)[0].copyOf()
                    }

                }
            }
            assertEquals(512, actual.size)
            assertEquals(expected.size, actual.size)
            actual.indices.forEach { assertEquals(expected[it], actual[it], 1e-4f) }
            val scores = ClipClassifier.loadScorer(context).score(actual)
            assertTrue(scores.values.all { it.isFinite() })
            assertEquals(1f, scores.values.sum(), 1e-5f)
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }

    @Test
    fun videoFramesUseThePackagedEncoder() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("model-video-", ".mp4", context.cacheDir)
        try {
            instrumentation.context.assets.open("test-red.mp4").use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            val embedding = ClipClassifier(context).use { checkNotNull(it.embed(file)) }
            assertEquals(512, embedding.size)
            assertTrue(embedding.all { it.isFinite() })
            val norm = sqrt(embedding.sumOf { (it * it).toDouble() })
            assertTrue(norm > 0.99 && norm <= 1.001)
        } finally {
            file.delete()
        }
    }
}
