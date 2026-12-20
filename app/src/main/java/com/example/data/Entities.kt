package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TrackType {
    MICROPHONE,
    IMPORTED_AUDIO,
}

@Entity(tableName = "projects")
data class DubProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val videoUriString: String,
    val localVideoPath: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hasOriginalAudio: Boolean,
    val originalWaveformPath: String?,
    val thumbnailPath: String?,
    val lastExportPath: String? = null,
    val lastExportAt: Long? = null,
    val targetLufs: Float = -14.0f,
    val truePeakDb: Float = -1.0f,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "audio_tracks",
    foreignKeys = [
        ForeignKey(
            entity = DubProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("projectId")],
)
data class AudioTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val type: TrackType,
    val rawAudioPath: String,
    val processedAudioPath: String? = null,
    val waveformRawPath: String? = null,
    val waveformProcessedPath: String? = null,
    val volumePercent: Int = 100, // 0..150%
    val startOffsetMs: Long = 0L,
    val durationMs: Long = 0L,
    val isMuted: Boolean = false,
    val isProcessed: Boolean = false,
    val isNoiseGateEnabled: Boolean = true,
    val isVocalChainEnabled: Boolean = true,
    val useProcessedAudio: Boolean = true,
    val noiseFloorDb: Float = -60f,
    val orderIndex: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "crash_recovery_manifest")
data class CrashRecoveryManifestEntity(
    @PrimaryKey val id: Int = 1,
    val sessionId: String,
    val projectId: Long,
    val trackId: Long,
    val trackName: String,
    val tempPcmPath: String,
    val chunkCount: Int,
    val validBytesCommitted: Long,
    val lastCheckpointMs: Long,
    val videoPositionMs: Long,
    val startOffsetMs: Long,
    val isActive: Boolean,
)
