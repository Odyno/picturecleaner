package de.drepp.picturecleaner

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import de.drepp.picturecleaner.classify.ClipClassifier
import de.drepp.picturecleaner.classify.Scoring
import de.drepp.picturecleaner.classify.toBytes
import de.drepp.picturecleaner.data.AppDatabase
import de.drepp.picturecleaner.data.ImageEntry
import de.drepp.picturecleaner.data.ImageState
import de.drepp.picturecleaner.data.Label
import de.drepp.picturecleaner.files.Quarantine
import de.drepp.picturecleaner.files.SourceScope
import de.drepp.picturecleaner.files.Sources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * «Поделиться → В мусор» из Галереи: картинка уходит в карантин и сразу
 * становится примером «мусор» для персональной модели.
 */
class ShareActivity : ComponentActivity() {
    private val status = mutableStateOf("")
    private val fraction = mutableStateOf(0f)
    private val candidates = mutableStateOf<List<ShareCandidate>?>(null)
    private val excludedCount = mutableStateOf(0)
    private val invalidCount = mutableStateOf(0)
    private val processing = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.filterTouchesWhenObscured = true
        status.value = getString(R.string.progress_preparing)
        setContent {
            MaterialTheme(colorScheme = de.drepp.picturecleaner.ui.appColorScheme()) {
                Card {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.share_title), style = MaterialTheme.typography.titleMedium)
                        if (processing.value) {
                            Text(status.value)
                            LinearProgressIndicator(progress = { fraction.value })
                        } else {
                            val files = candidates.value
                            if (files == null) {
                                Text(stringResource(R.string.progress_preparing))
                                LinearProgressIndicator()
                            } else {
                                Text(stringResource(R.string.share_confirm_text, files.size))
                                files.take(PREVIEW_LIMIT).forEach { Text(it.file.path, style = MaterialTheme.typography.bodySmall) }
                                if (files.size > PREVIEW_LIMIT) {
                                    Text(stringResource(R.string.share_more_files, files.size - PREVIEW_LIMIT))
                                }
                                if (excludedCount.value > 0) {
                                    Text(stringResource(R.string.share_excluded, excludedCount.value))
                                }
                                if (invalidCount.value > 0) {
                                    Text(stringResource(R.string.share_invalid, invalidCount.value))
                                }
                                Button(onClick = { startProcessing(files) }) {
                                    Text(stringResource(R.string.share_confirm))
                                }
                                OutlinedButton(onClick = { finish() }) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!Environment.isExternalStorageManager()) {
            finishWith(getString(R.string.share_no_access))
            return
        }
        val uris = sharedUris(intent)
        if (uris.isEmpty()) {
            finishWith(getString(R.string.share_nothing))
            return
        }
        if (uris.size > MAX_SHARED_FILES) {
            finishWith(getString(R.string.share_too_many, MAX_SHARED_FILES))
            return
        }
        lifecycleScope.launch {
            val prepared = withContext(Dispatchers.IO) { prepare(uris) }
            candidates.value = prepared.files
            excludedCount.value = prepared.excluded
            invalidCount.value = prepared.invalid
            if (prepared.files.isEmpty()) {
                finishWith(resultMessage(0, prepared.excluded, prepared.invalid))
            }
        }
    }

    private fun prepare(uris: List<Uri>): PreparedShare {
        val scope = SourceScope.load(this)
        val files = mutableListOf<ShareCandidate>()
        var excluded = 0
        var invalid = 0
        uris.distinctBy(Uri::toString).forEach { uri ->
            val file = runCatching { resolveFile(uri)?.canonicalFile }.getOrNull()
            when {
                file == null || !Sources.isSafeSharedFile(file) -> invalid++
                Sources.isExcluded(file.path, scope) -> excluded++
                else -> files += ShareCandidate(file)
            }
        }
        return PreparedShare(files.distinctBy { it.file.path }, excluded, invalid)
    }

    private fun startProcessing(files: List<ShareCandidate>) {
        if (processing.value) return
        processing.value = true
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                process(files, excludedCount.value, invalidCount.value)
            }
            finishWith(result)
        }
    }

    private suspend fun process(files: List<ShareCandidate>, excludedAtPreflight: Int, invalidAtPreflight: Int): String =
        Scoring.get(this).exclusive { processLocked(files, excludedAtPreflight, invalidAtPreflight) }

    private suspend fun processLocked(files: List<ShareCandidate>, excludedAtPreflight: Int, invalidAtPreflight: Int): String {
        val db = AppDatabase.get(this)
        val dao = db.images()
        val quarantine = Quarantine(this)
        val scope = SourceScope.load(this)
        var moved = 0
        var excluded = excludedAtPreflight
        var failed = invalidAtPreflight
        val labels = mutableListOf<Label>()

        ClipClassifier(this).use { classifier ->
            files.forEachIndexed { i, candidate ->
                status.value = getString(R.string.share_processing, i + 1, files.size)
                fraction.value = i.toFloat() / files.size
                val file = candidate.file
                when {
                    !Sources.isSafeSharedFile(file) -> failed++
                    Sources.isExcluded(file.path, scope) -> excluded++
                    else -> {
                        val existing = dao.findByPath(file.path)
                        val embedding = existing?.embedding
                            ?: runCatching { classifier.embed(file) }.getOrNull()?.toBytes()
                        if (embedding == null) {
                            failed++
                        } else {
                            val inQuarantine = existing?.state == ImageState.QUARANTINED
                            val sizeBytes = file.length()
                            val target = if (inQuarantine) file else quarantine.moveIn(file)
                            if (target == null) {
                                failed++
                            } else {
                                val originalPath = existing?.originalPath ?: file.path
                                val entry = (existing ?: ImageEntry(
                                    originalPath = originalPath,
                                    currentPath = file.path,
                                    sizeBytes = sizeBytes,
                                    score = 1f,
                                    state = ImageState.SCORED,
                                )).copy(
                                    currentPath = target.path,
                                    state = ImageState.QUARANTINED,
                                    embedding = embedding,
                                    pendingKeepDecision = false,
                                )
                                if (existing == null) dao.insert(entry) else dao.update(entry)
                                labels += Label.userDecision(originalPath, embedding, junk = true)
                                moved++
                            }
                        }
                    }
                }
            }
        }
        db.labels().upsert(labels)
        status.value = getString(R.string.share_training)
        Scoring.get(this).rescoreAllLocked()

        return resultMessage(moved, excluded, failed)
    }

    private fun resolveFile(uri: Uri): File? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return runCatching {
            contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.let { File(it).canonicalFile } else null
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun sharedUris(intent: Intent): List<Uri> {
        val type = intent.type?.lowercase()?.substringBefore(';') ?: return emptyList()
        if (type != "*/*" && !type.startsWith("image/") && !type.startsWith("video/")) return emptyList()
        return runCatching {
            when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(
                    if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_STREAM),
                )
                Intent.ACTION_SEND_MULTIPLE ->
                    (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun resultMessage(moved: Int, excluded: Int, failed: Int): String = buildString {
        append(getString(R.string.msg_quarantined, moved))
        if (excluded > 0) append(", ").append(getString(R.string.share_excluded, excluded))
        if (failed > 0) append(", ").append(getString(R.string.msg_failed, failed))
    }

    private fun finishWith(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    private data class ShareCandidate(val file: File)

    private data class PreparedShare(val files: List<ShareCandidate>, val excluded: Int, val invalid: Int)

    companion object {
        private const val MAX_SHARED_FILES = 50
        private const val PREVIEW_LIMIT = 5
    }
}
