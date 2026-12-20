package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream

data class AudioPreviewState(
    val isPlaying: Boolean = false,
    val playingPath: String? = null,
    val progress: Float = 0f,
)

class AudioPreviewPlayer(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(AudioPreviewState())
    val state: StateFlow<AudioPreviewState> = _state.asStateFlow()

    private var playJob: Job? = null
    @Volatile
    private var stopFlag = false

    fun togglePlay(wavPath: String, gainPercent: Int = 100) {
        if (_state.value.isPlaying && _state.value.playingPath == wavPath) {
            stop()
            return
        }
        play(wavPath, gainPercent)
    }

    fun play(wavPath: String, gainPercent: Int = 100) {
        stop()
        val file = File(wavPath)
        if (!file.exists() || file.length() <= AudioFormatSpec.WAV_HEADER_SIZE) return

        stopFlag = false
        val gain = (gainPercent.coerceIn(0, 150) / 100f)
        _state.value = AudioPreviewState(isPlaying = true, playingPath = wavPath, progress = 0f)

        playJob = scope.launch(Dispatchers.IO) {
            val (offset, dataLen) = WavUtils.wavDataOffsetAndLength(file)
            val minBuf = AudioTrack.getMinBufferSize(
                AudioFormatSpec.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(AudioFormatSpec.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            try {
                audioTrack.play()
                val buf = ByteArray(4096)
                var played = 0L
                FileInputStream(file).use { input ->
                    if (offset > 0L) input.skip(offset)
                    while (isActive && !stopFlag) {
                        val read = input.read(buf)
                        if (read <= 1) break
                        val usable = read - (read % 2)
                        if (gain != 1f) {
                            var i = 0
                            while (i < usable) {
                                val lo = buf[i].toInt() and 0xFF
                                val hi = buf[i + 1].toInt()
                                val s = (((hi shl 8) or lo).toShort().toFloat() * gain).toInt().coerceIn(-32768, 32767)
                                buf[i] = (s and 0xFF).toByte()
                                buf[i + 1] = ((s shr 8) and 0xFF).toByte()
                                i += 2
                            }
                        }
                        audioTrack.write(buf, 0, usable)
                        played += usable
                        _state.value = AudioPreviewState(
                            isPlaying = true,
                            playingPath = wavPath,
                            progress = (played.toFloat() / dataLen.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                        )
                    }
                }
            } finally {
                runCatching { audioTrack.stop() }
                runCatching { audioTrack.release() }
                if (_state.value.playingPath == wavPath) {
                    _state.value = AudioPreviewState()
                }
            }
        }
    }

    fun stop() {
        stopFlag = true
        playJob?.cancel()
        playJob = null
        _state.value = AudioPreviewState()
    }
}
