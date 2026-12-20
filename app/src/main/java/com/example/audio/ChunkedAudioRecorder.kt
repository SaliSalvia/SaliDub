package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.data.CrashRecoveryManifestEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID
import kotlin.math.abs

data class RecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val currentLevel: Float = 0f,
    val liveWaveform: List<Float> = emptyList(),
    val chunkCount: Int = 0,
    val lastCheckpointLabel: String = "",
    val sessionId: String = "",
    val errorMessage: String? = null,
)

/**
 * Disk-streaming AudioRecord engine tuned for Snapdragon 720G / Redmi Note 9S (MIUI):
 * - Safely checks AudioRecord.STATE_INITIALIZED and falls back from VOICE_RECOGNITION -> MIC
 * - Throttles live waveform StateFlow emissions to ~20 Hz to eliminate GC churn
 * - Flushes 2.5s checkpoints + immediate checkpoint on Pause directly to disk + Room manifest
 * - Crash recovery trims the last ~2.5s safely before appending seamlessly
 */
class ChunkedAudioRecorder(
    private val scope: CoroutineScope,
    private val onCheckpoint: suspend (CrashRecoveryManifestEntity) -> Unit,
) {
    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    @Volatile
    private var recordingFlag = false

    @Volatile
    private var pausedFlag = false

    @Volatile
    private var forceCheckpointFlag = false

    private var recordJob: Job? = null
    private var currentPcmFile: File? = null
    private val maxLiveBars = 96

    @SuppressLint("MissingPermission")
    private fun createInitializedAudioRecord(bufferBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.DEFAULT,
        )
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    AudioFormatSpec.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
            }.getOrNull() ?: continue
            if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            runCatching { candidate.release() }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    fun startNewOrResume(
        projectId: Long,
        trackId: Long,
        trackName: String,
        targetPcmFile: File,
        videoPositionMs: Long,
        startOffsetMs: Long,
        isCrashResume: Boolean = false,
        previousBytes: Long = 0L,
        previousChunks: Int = 0,
        sessionId: String = UUID.randomUUID().toString(),
        onError: ((String) -> Unit)? = null,
    ): Boolean {
        if (recordingFlag) return false
        targetPcmFile.parentFile?.mkdirs()

        var initialBytes = 0L
        var initialChunks = previousChunks
        if (isCrashResume && targetPcmFile.exists()) {
            val safeLength = (previousBytes.coerceAtMost(targetPcmFile.length()) - AudioFormatSpec.RECOVERY_TRIM_BYTES)
                .coerceAtLeast(0L)
            val alignedLength = safeLength - (safeLength % AudioFormatSpec.BYTES_PER_SAMPLE)
            RandomAccessFile(targetPcmFile, "rw").use { raf ->
                raf.setLength(alignedLength)
                raf.fd.sync()
            }
            initialBytes = alignedLength
            initialChunks = (alignedLength / (AudioFormatSpec.BYTES_PER_SECOND * AudioFormatSpec.CHECKPOINT_INTERVAL_MS / 1000L)).toInt()
        } else {
            if (targetPcmFile.exists()) targetPcmFile.delete()
        }

        val minBuf = AudioRecord.getMinBufferSize(
            AudioFormatSpec.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            val msg = "سخت‌افزار ضبط صدا روی این دستگاه در دسترس نیست."
            _state.value = RecordingState(errorMessage = msg)
            onError?.invoke(msg)
            return false
        }
        val recorder = createInitializedAudioRecord(minBuf.coerceAtLeast(4096) * 2)
        if (recorder == null) {
            val msg = "خطا در راه‌اندازی میکروفون. لطفاً برنامهٔ دیگری که از میکروفون استفاده می‌کند را ببندید."
            _state.value = RecordingState(errorMessage = msg)
            onError?.invoke(msg)
            return false
        }

        currentPcmFile = targetPcmFile
        recordingFlag = true
        pausedFlag = false
        forceCheckpointFlag = false

        val startElapsedMs = WavUtils.pcmBytesToDurationMs(initialBytes)
        val liveBars = ArrayDeque<Float>(maxLiveBars)
        if (isCrashResume && initialBytes > 0L) {
            val existingPeaks = WavUtils.computeWaveformFromPcmOrWav(targetPcmFile, maxLiveBars)
            existingPeaks.takeLast(maxLiveBars).forEach { liveBars.addLast(it) }
        }

        _state.value = RecordingState(
            isRecording = true,
            isPaused = false,
            elapsedMs = startElapsedMs,
            liveWaveform = liveBars.toList(),
            chunkCount = initialChunks,
            sessionId = sessionId,
            lastCheckpointLabel = if (isCrashResume) "بازیابی شد" else "در حال شروع…",
        )

        recordJob = scope.launch(Dispatchers.IO) {
            var totalBytes = initialBytes
            var chunkCount = initialChunks
            var bytesSinceCheckpoint = 0L
            val checkpointBytesThreshold =
                (AudioFormatSpec.BYTES_PER_SECOND * AudioFormatSpec.CHECKPOINT_INTERVAL_MS) / 1000L
            val readBuf = ByteArray(4096)
            var barSampleAccum = 0
            var barPeak = 0f
            val samplesPerLiveBar = AudioFormatSpec.SAMPLE_RATE / 18
            var lastUiEmitMs = 0L

            FileOutputStream(targetPcmFile, isCrashResume).use { out ->
                try {
                    recorder.startRecording()
                    if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                        val msg = "امکان شروع ضبط از میکروفون وجود ندارد."
                        _state.value = _state.value.copy(isRecording = false, errorMessage = msg)
                        onError?.invoke(msg)
                        recordingFlag = false
                        return@launch
                    }

                    while (isActive && recordingFlag) {
                        if (pausedFlag) {
                            if (forceCheckpointFlag && totalBytes > 0L) {
                                forceCheckpointFlag = false
                                out.flush()
                                runCatching { out.fd.sync() }
                                val elapsedMs = WavUtils.pcmBytesToDurationMs(totalBytes)
                                val manifest = CrashRecoveryManifestEntity(
                                    id = 1,
                                    sessionId = sessionId,
                                    projectId = projectId,
                                    trackId = trackId,
                                    trackName = trackName,
                                    tempPcmPath = targetPcmFile.absolutePath,
                                    chunkCount = chunkCount.coerceAtLeast(1),
                                    validBytesCommitted = totalBytes,
                                    lastCheckpointMs = System.currentTimeMillis(),
                                    videoPositionMs = videoPositionMs + (elapsedMs - startElapsedMs),
                                    startOffsetMs = startOffsetMs,
                                    isActive = true,
                                )
                                onCheckpoint(manifest)
                                _state.value = _state.value.copy(
                                    elapsedMs = elapsedMs,
                                    currentLevel = 0f,
                                    lastCheckpointLabel = "ذخیره موقت",
                                )
                            }
                            delay(45L)
                            continue
                        }

                        val read = recorder.read(readBuf, 0, readBuf.size)
                        if (read < 0) {
                            error("خطای سخت‌افزار میکروفون (کد $read)")
                        }
                        if (read > 1) {
                            val usable = read - (read % 2)
                            out.write(readBuf, 0, usable)
                            totalBytes += usable
                            bytesSinceCheckpoint += usable

                            var i = 0
                            while (i < usable) {
                                val lo = readBuf[i].toInt() and 0xFF
                                val hi = readBuf[i + 1].toInt()
                                val amp = abs(((hi shl 8) or lo).toShort().toInt()) / 32768f
                                if (amp > barPeak) barPeak = amp
                                barSampleAccum++
                                if (barSampleAccum >= samplesPerLiveBar) {
                                    if (liveBars.size >= maxLiveBars) liveBars.removeFirst()
                                    liveBars.addLast(barPeak.coerceIn(0.03f, 1f))
                                    barSampleAccum = 0
                                    barPeak = 0f
                                }
                                i += 2
                            }

                            val nowMs = System.currentTimeMillis()
                            val elapsedMs = WavUtils.pcmBytesToDurationMs(totalBytes)
                            if (bytesSinceCheckpoint >= checkpointBytesThreshold) {
                                out.flush()
                                runCatching { out.fd.sync() }
                                chunkCount++
                                bytesSinceCheckpoint = 0L
                                val manifest = CrashRecoveryManifestEntity(
                                    id = 1,
                                    sessionId = sessionId,
                                    projectId = projectId,
                                    trackId = trackId,
                                    trackName = trackName,
                                    tempPcmPath = targetPcmFile.absolutePath,
                                    chunkCount = chunkCount,
                                    validBytesCommitted = totalBytes,
                                    lastCheckpointMs = nowMs,
                                    videoPositionMs = videoPositionMs + (elapsedMs - startElapsedMs),
                                    startOffsetMs = startOffsetMs,
                                    isActive = true,
                                )
                                onCheckpoint(manifest)
                                lastUiEmitMs = nowMs
                                _state.value = _state.value.copy(
                                    elapsedMs = elapsedMs,
                                    currentLevel = liveBars.lastOrNull() ?: 0f,
                                    liveWaveform = liveBars.toList(),
                                    chunkCount = chunkCount,
                                    lastCheckpointLabel = "ذخیره #$chunkCount",
                                )
                            } else if (nowMs - lastUiEmitMs >= 50L) {
                                lastUiEmitMs = nowMs
                                _state.value = _state.value.copy(
                                    elapsedMs = elapsedMs,
                                    currentLevel = liveBars.lastOrNull() ?: 0f,
                                    liveWaveform = liveBars.toList(),
                                )
                            }
                        } else {
                            delay(15L)
                        }
                    }
                    out.flush()
                    runCatching { out.fd.sync() }
                } catch (c: kotlinx.coroutines.CancellationException) {
                    // ViewModel cleared / app closing: keep the last saved checkpoint in Room.
                    runCatching { out.flush() }
                    throw c
                } catch (t: Throwable) {
                    // Keep whatever was captured safe so crash recovery can resume it.
                    runCatching { out.flush() }
                    runCatching { out.fd.sync() }
                    val msg = t.localizedMessage ?: "خطا در ضبط صدا"
                    if (totalBytes > 0L) {
                        runCatching {
                            val elapsedMs = WavUtils.pcmBytesToDurationMs(totalBytes)
                            onCheckpoint(
                                CrashRecoveryManifestEntity(
                                    id = 1,
                                    sessionId = sessionId,
                                    projectId = projectId,
                                    trackId = trackId,
                                    trackName = trackName,
                                    tempPcmPath = targetPcmFile.absolutePath,
                                    chunkCount = chunkCount.coerceAtLeast(1),
                                    validBytesCommitted = totalBytes,
                                    lastCheckpointMs = System.currentTimeMillis(),
                                    videoPositionMs = videoPositionMs + (elapsedMs - startElapsedMs),
                                    startOffsetMs = startOffsetMs,
                                    isActive = true,
                                )
                            )
                        }
                    }
                    _state.value = _state.value.copy(
                        isRecording = false,
                        isPaused = false,
                        currentLevel = 0f,
                        errorMessage = msg,
                    )
                    onError?.invoke(msg)
                } finally {
                    recordingFlag = false
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
            }
        }
        return true
    }

    fun togglePause(): Boolean {
        if (!recordingFlag) return false
        pausedFlag = !pausedFlag
        if (pausedFlag) {
            forceCheckpointFlag = true
        }
        _state.value = _state.value.copy(
            isPaused = pausedFlag,
            currentLevel = if (pausedFlag) 0f else _state.value.currentLevel,
        )
        return pausedFlag
    }

    suspend fun stopAndFinalize(outWavFile: File): Long {
        recordingFlag = false
        pausedFlag = false
        forceCheckpointFlag = false
        recordJob?.join()
        recordJob = null
        val pcm = currentPcmFile
        val durationMs = if (pcm != null && pcm.exists() && pcm.length() > 0L) {
            WavUtils.wrapRawPcmAsWav(pcm, outWavFile, AudioFormatSpec.SAMPLE_RATE)
            val len = pcm.length()
            runCatching { pcm.delete() }
            WavUtils.pcmBytesToDurationMs(len)
        } else {
            0L
        }
        currentPcmFile = null
        _state.value = RecordingState()
        return durationMs
    }

    fun release() {
        recordingFlag = false
        pausedFlag = false
        recordJob?.cancel()
        recordJob = null
    }
}
