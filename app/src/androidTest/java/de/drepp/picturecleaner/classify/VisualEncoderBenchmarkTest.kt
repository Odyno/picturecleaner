package de.drepp.picturecleaner.classify

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.os.Bundle
import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.FloatBuffer

@RunWith(AndroidJUnit4::class)
class VisualEncoderBenchmarkTest {
    @Test
    fun benchmarkExplicitlyRequestedEncoder() {
        val name = InstrumentationRegistry.getArguments().getString("benchmarkModel")
        assumeTrue("Set benchmarkModel to run the local benchmark", name != null)
        val (size, dimensions) = when (name) {
            "baseline" -> 256 to 512
            "siglip2" -> 224 to 768
            "datacomp" -> 224 to 512
            "tinyclip8", "tinyclip40-int8" -> 224 to 512
            "pecore-t", "pecore-s-int8" -> 384 to 512
            else -> error("Unknown benchmark model: $name")
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val modelFile = instrumentation.targetContext.filesDir.resolve("benchmark-$name.onnx")
        check(modelFile.isFile) { "Benchmark model is missing: $name" }
        val env = OrtEnvironment.getEnvironment()
        val options = ai.onnxruntime.OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
        options.use {
            env.createSession(modelFile.absolutePath, options).use { session ->
                val values = FloatArray(3 * size * size) { 0.1f }
                OnnxTensor.createTensor(
                    env, FloatBuffer.wrap(values), longArrayOf(1, 3, size.toLong(), size.toLong())
                ).use { tensor ->
                    fun infer() {
                        session.run(mapOf("image" to tensor)).use { result ->
                            @Suppress("UNCHECKED_CAST")
                            val output = result[0].value as Array<FloatArray>
                            assertEquals(1, output.size)
                            assertEquals(dimensions, output[0].size)
                            assertTrue(output[0].all { it.isFinite() })
                        }
                    }
                    repeat(2) { infer() }
                    val timings = List(5) {
                        val start = SystemClock.elapsedRealtimeNanos()
                        infer()
                        (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
                    }
                    instrumentation.sendStatus(0, Bundle().apply {
                        putString("benchmark_model", name)
                        putString("benchmark_ms", timings.joinToString(","))
                    })
                }
            }
        }
    }
}
