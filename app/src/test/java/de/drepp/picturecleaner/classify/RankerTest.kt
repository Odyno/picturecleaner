package de.drepp.picturecleaner.classify

import de.drepp.picturecleaner.data.Label
import org.junit.Assert.assertEquals
import org.junit.Test

class RankerTest {
    private val scorer = ClipScorer(
        mapOf(
            "photo" to listOf(floatArrayOf(1f, 0f)),
            "generated" to listOf(floatArrayOf(0f, 1f)),
            "document" to listOf(floatArrayOf(0.7f, 0.7f)),
        ),
        logitScale = 10f,
    )

    @Test
    fun referenceExamplesAloneDoNotActivatePersonalModel() {
        val ranker = Ranker.build(
            scorer,
            includeDocuments = false,
            samples = List(300) { sample(junk = false, isUserDecision = false) },
        )

        assertEquals(0f, ranker.personalWeight)
    }

    @Test
    fun referenceExamplesCannotSatisfyKeepClassThreshold() {
        val ranker = Ranker.build(
            scorer,
            includeDocuments = false,
            samples = List(10) { sample(junk = true, isUserDecision = true) } +
                listOf(sample(junk = false, isUserDecision = true)) +
                List(300) { sample(junk = false, isUserDecision = false) },
        )

        assertEquals(0f, ranker.personalWeight)
    }

    @Test
    fun referenceExamplesDoNotIncreaseDecisionWeight() {
        val decisions = List(10) { sample(junk = true, isUserDecision = true) } +
            List(10) { sample(junk = false, isUserDecision = true) }
        val withoutReferences = Ranker.build(scorer, includeDocuments = false, samples = decisions)
        val withReferences = Ranker.build(
            scorer,
            includeDocuments = false,
            samples = decisions + List(300) { sample(junk = false, isUserDecision = false) },
        )

        assertEquals(20f / 120f, withoutReferences.personalWeight, 1e-6f)
        assertEquals(withoutReferences.personalWeight, withReferences.personalWeight, 1e-6f)
    }

    @Test
    fun sharedCameraJunkIsCountedAsAUserDecision() {
        val junkEmbedding = floatArrayOf(1f, 0f).toBytes()
        val keepEmbedding = floatArrayOf(0f, 1f).toBytes()
        val labels = List(9) { Label.userDecision("junk-$it", junkEmbedding, junk = true) } +
            List(10) { Label.userDecision("keep-$it", keepEmbedding, junk = false) } +
            List(300) { Label("reference-$it", keepEmbedding, junk = false, isReference = true) }
        val shared = Label.userDecision("/storage/emulated/0/DCIM/Camera/shared.jpg", junkEmbedding, junk = true)

        assertEquals(0f, Ranker.build(scorer, false, labels.toTrainingSamples()).personalWeight)
        assertEquals(
            20f / 120f,
            Ranker.build(scorer, false, (labels + shared).toTrainingSamples()).personalWeight,
            1e-6f,
        )
    }

    private fun sample(junk: Boolean, isUserDecision: Boolean) = TrainingSample(
        embedding = if (junk) floatArrayOf(1f, 0f) else floatArrayOf(0f, 1f),
        junk = junk,
        isUserDecision = isUserDecision,
    )
}
