package de.drepp.picturecleaner.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ImageState { SCORED, QUARANTINED, KEPT }

@Entity(tableName = "images", indices = [Index(value = ["originalPath"], unique = true)])
data class ImageEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalPath: String,
    val currentPath: String,
    val sizeBytes: Long,
    val score: Float,
    val state: ImageState,
    val embedding: ByteArray? = null,
    @ColumnInfo(defaultValue = "0")
    val pendingKeepDecision: Boolean = false,
)

data class ScoreRow(val score: Float, val sizeBytes: Long)

@Entity(tableName = "model_generation")
data class ModelGeneration(
    @PrimaryKey val id: Int,
    val generation: Int,
)

/** A training label, either an explicit user decision or a camera reference example. */
@Entity(tableName = "labels")
data class Label(
    @PrimaryKey val originalPath: String,
    val embedding: ByteArray,
    val junk: Boolean,
    val decidedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0")
    val isReference: Boolean = false,
) {
    companion object {
        fun userDecision(originalPath: String, embedding: ByteArray, junk: Boolean) =
            Label(originalPath, embedding, junk = junk, isReference = false)
    }
}
