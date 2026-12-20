package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Low-memory, chunk-based audio decoder and waveform peak extractor built on
 * Android MediaExtractor + MediaCodec. Designed to keep RAM usage minimal on
 * 4-6GB devices (e.g. Redmi Note 9S).
 */
object WaveformExtractor {
    suspend fun extractWaveformFromMedia(
        filePath: String,
        outWaveformFile: File,
        targetBars: Int = 280,
        durationHintMs: Long = 0L,
    ): FloatArray = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(filePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                val empty = FloatArray(0)
                WavUtils.saveWaveform(empty, outWaveformFile)
                return@withContext empty
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext FloatArray(0)
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) else 1
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000) else 44100
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                durationHintMs * 1000L
            }.coerceAtLeast(1_000_000L)

            val bars = targetBars.coerceIn(48, 420)
            val peaks = FloatArray(bars)
            val totalFramesEstimate = ((durationUs / 1_000_000.0) * sampleRate).toLong().coerceAtLeast(bars.toLong())
            val framesPerBar = max(1L, totalFramesEstimate / bars)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var frameIndex = 0L
            var emptyEosRetries = 0

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                if (outIdx >= 0) {
                    emptyEosRetries = 0
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val remaining = shortBuf.remaining()
                        var i = 0
                        while (i + channels <= remaining) {
                            var monoSum = 0
                            for (c in 0 until channels) {
                                monoSum += shortBuf.get(i + c).toInt()
                            }
                            val amp = abs(monoSum / channels) / 32768f
                            val barIdx = (frameIndex / framesPerBar).toInt().coerceIn(0, bars - 1)
                            if (amp > peaks[barIdx]) peaks[barIdx] = amp
                            frameIndex++
                            i += channels
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    emptyEosRetries++
                    if (emptyEosRetries > 150) outputDone = true
                }
            }

            val maxPeak = peaks.maxOrNull() ?: 1f
            if (maxPeak > 0.01f) {
                val scale = (0.94f / maxPeak).coerceAtMost(3.5f)
                for (i in peaks.indices) {
                    peaks[i] = (peaks[i] * scale).coerceIn(0.02f, 1f)
                }
            }

            WavUtils.saveWaveform(peaks, outWaveformFile)
            peaks
        } catch (_: Throwable) {
            val empty = FloatArray(0)
            WavUtils.saveWaveform(empty, outWaveformFile)
            empty
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes any imported audio URI (MP3, M4A, WAV, OGG, AAC) straight to a
     * mono 44.1kHz PCM 16-bit WAV file using linear resampling, streaming to disk.
     */
    suspend fun decodeAudioUriToWav(
        context: Context,
        uri: Uri,
        outWavFile: File,
        outWaveformFile: File,
    ): Long = withContext(Dispatchers.IO) {
        val tempIn = File(context.cacheDir, "import_${System.currentTimeMillis()}.tmp")
        val rawPcm = File(context.cacheDir, "import_${System.currentTimeMillis()}.pcm")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempIn).use { output -> input.copyTo(output, bufferSize = 16 * 1024) }
            } ?: error("خطا در خواندن فایل صوتی")

            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(tempIn.absolutePath)
                var trackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        trackIndex = i
                        format = f
                        break
                    }
                }
                if (trackIndex < 0 || format == null) error("فایل انتخاب‌شده جریان صوتی معتبری ندارد")
                extractor.selectTrack(trackIndex)

                val mime = format.getString(MediaFormat.KEY_MIME)!!
                var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) else 1
                var srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000) else AudioFormatSpec.SAMPLE_RATE

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var emptyEosRetries = 0
                var resamplePos = 0.0
                val outByteChunk = ByteArray(16 * 1024)
                var outPos = 0

                FileOutputStream(rawPcm).use { pcmOut ->
                    while (!outputDone) {
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(5000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)
                                if (inBuf != null) {
                                    val size = extractor.readSampleData(inBuf, 0)
                                    if (size < 0) {
                                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        inputDone = true
                                    } else {
                                        codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                                        extractor.advance()
                                    }
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val nf = codec.outputFormat
                            if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                            if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                            }
                        } else if (outIdx >= 0) {
                            emptyEosRetries = 0
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val totalShorts = shortBuf.remaining()
                                val frames = totalShorts / channels
                                if (frames > 0) {
                                    val step = srcRate.toDouble() / AudioFormatSpec.SAMPLE_RATE.toDouble()
                                    while (resamplePos < frames) {
                                        val idx = resamplePos.toInt().coerceIn(0, frames - 1)
                                        var sum = 0
                                        val base = idx * channels
                                        for (c in 0 until channels) {
                                            sum += shortBuf.get(base + c).toInt()
                                        }
                                        val sample = (sum / channels).coerceIn(-32768, 32767)
                                        outByteChunk[outPos++] = (sample and 0xFF).toByte()
                                        outByteChunk[outPos++] = ((sample shr 8) and 0xFF).toByte()
                                        if (outPos >= outByteChunk.size - 2) {
                                            pcmOut.write(outByteChunk, 0, outPos)
                                            outPos = 0
                                        }
                                        resamplePos += step
                                    }
                                    resamplePos -= frames
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                            emptyEosRetries++
                            if (emptyEosRetries > 150) outputDone = true
                        }
                    }
                    if (outPos > 0) {
                        pcmOut.write(outByteChunk, 0, outPos)
                    }
                }
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }

            WavUtils.wrapRawPcmAsWav(rawPcm, outWavFile, AudioFormatSpec.SAMPLE_RATE)
            val peaks = WavUtils.computeWaveformFromPcmOrWav(outWavFile, 260)
            WavUtils.saveWaveform(peaks, outWaveformFile)
            WavUtils.pcmBytesToDurationMs(rawPcm.length())
        } finally {
            runCatching { tempIn.delete() }
            runCatching { rawPcm.delete() }
        }
    }
}
