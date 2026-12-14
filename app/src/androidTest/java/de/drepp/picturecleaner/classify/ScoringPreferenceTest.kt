package de.drepp.picturecleaner.classify

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScoringPreferenceTest {
    @Test
    fun documentClassificationDefaultsOffAndHonorsSavedValues() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("settings", 0)
        val hadValue = preferences.contains(KEY_DOCUMENTS)
        val previousValue = preferences.getBoolean(KEY_DOCUMENTS, false)
        val scoring = Scoring.get(context)

        try {
            preferences.edit().remove(KEY_DOCUMENTS).commit()
            assertFalse(scoring.includeDocuments)

            scoring.includeDocuments = true
            assertTrue(scoring.includeDocuments)

            scoring.includeDocuments = false
            assertFalse(scoring.includeDocuments)
        } finally {
            if (hadValue) preferences.edit().putBoolean(KEY_DOCUMENTS, previousValue).commit()
            else preferences.edit().remove(KEY_DOCUMENTS).commit()
        }
    }

    private companion object {
        const val KEY_DOCUMENTS = "includeDocuments"
    }
}
