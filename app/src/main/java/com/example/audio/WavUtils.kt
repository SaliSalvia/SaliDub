package com.example.audio

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

object AudioFormatSpec {
    const val SAMPLE_RATE = 44100
    const val CHANNELS = 1
    const val BITS_PER_SAMPLE = 16
    const val BYTES_PER_SAMPLE = 2
    const val BYTES_PER_SECOND = SAMPLE_RATE * CHANNELS * BYTES_PER_SAMPLE
    const val WAV_HEADER_SIZE = 44
    const val CHECKPOINT_INTERVAL_MS = 2500L
    const val RECOVERY_TRIM_MS = 2500L
    const val RECOVERY_TRIM_BYTES = ((SAMPLE_RATE * RECOVERY_TRIM_MS) / 1000L) * BYTES_PER_SAMPLE
}

object WavUtils {
    fun writeWavHeader(outputFile: File, pcmDataLengthBytes: Long, sampleRate: Int = AudioFormatSpec.SAMPLE_RATE) {
        val totalDataLen = pcmDataLengthBytes + 36L
        val byteRate = sampleRate * AudioFormatSpec.CHANNELS * AudioFormatSpec.BYTES_PER_SAMPLE
        val header = ByteBuffer.allocate(AudioFormatSpec.WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        header.put('R'.code.toByte())
        header.put('I'.code.toByte())
        header.put('F'.code.toByte())
        header.put('F'.code.toByte())
        header.putInt(totalDataLen.toInt())
        header.put('W'.code.toByte())
        header.put('A'.code.toByte())
        header.put('V'.code.toByte())
        header.put('E'.code.toByte())
        header.put('f'.code.toByte())
        header.put('m'.code.toByte())
        header.put('t'.code.toByte())
        header.put(' '.code.toByte())
        header.putInt(16) // PCM chunk size
        header.putShort(1.toShort()) // Audio format = PCM
        header.putShort(AudioFormatSpec.CHANNELS.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((AudioFormatSpec.CHANNELS * AudioFormatSpec.BYTES_PER_SAMPLE).toShort())
        header.putShort(AudioFormatSpec.BITS_PER_SAMPLE.toShort())
        header.put('d'.code.toByte())
        header.put('a'.code.toByte())
        header.put('t'.code.toByte())
        header.put('a'.code.toByte())
        header.putInt(pcmDataLengthBytes.toInt())

        RandomAccessFile(outputFile, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header.array())
        }
    }

    fun pcmBytesToDurationMs(bytes: Long, sampleRate: Int = AudioFormatSpec.SAMPLE_RATE): Long {
        if (bytes <= 0L) return 0L
        val samples = bytes / AudioFormatSpec.BYTES_PER_SAMPLE
        return (samples * 1000L) / sampleRate
    }

    fun wrapRawPcmAsWav(rawPcmFile: File, wavOutFile: File, sampleRate: Int = AudioFormatSpec.SAMPLE_RATE) {
        val pcmLen = rawPcmFile.length()
        FileOutputStream(wavOutFile).use { out ->
            out.write(ByteArray(AudioFormatSpec.WAV_HEADER_SIZE))
            FileInputStream(rawPcmFile).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
        }
        writeWavHeader(wavOutFile, pcmLen, sampleRate)
    }

    fun wavDataOffsetAndLength(file: File): Pair<Long, Long> {
        if (!file.exists() || file.length() < AudioFormatSpec.WAV_HEADER_SIZE) return 0L to file.length()
        FileInputStream(file).use { input ->
            val h = ByteArray(4)
            if (input.read(h) == 4 && String(h) == "RIFF") {
                return AudioFormatSpec.WAV_HEADER_SIZE.toLong() to (file.length() - AudioFormatSpec.WAV_HEADER_SIZE)
            }
        }
        return 0L to file.length()
    }

    fun computeWaveformFromPcmOrWav(file: File, targetBars: Int = 260): FloatArray {
        if (!file.exists() || file.length() <= 0L) return FloatArray(0)
        val (offset, dataBytes) = wavDataOffsetAndLength(file)
        val totalSamples = dataBytes / AudioFormatSpec.BYTES_PER_SAMPLE
        if (totalSamples <= 0L) return FloatArray(0)

        val bars = targetBars.coerceAtLeast(16)
        val samplesPerBar = max(1L, totalSamples / bars)
        val peaks = FloatArray(bars)
        val byteBuf = ByteArray(8192)

        FileInputStream(file).use { input ->
            if (offset > 0L) input.skip(offset)
            var currentBar = 0
            var samplesInBar = 0L
            var peak = 0f
            while (currentBar < bars) {
                val read = input.read(byteBuf)
                if (read <= 1) break
                val usable = read - (read % 2)
                var i = 0
                while (i < usable && currentBar < bars) {
                    val low = byteBuf[i].toInt() and 0xFF
                    val high = byteBuf[i + 1].toInt()
                    val sample = (high shl 8) or low
                    val norm = abs(sample.toShort().toInt()) / 32768f
                    if (norm > peak) peak = norm
                    samplesInBar++
                    if (samplesInBar >= samplesPerBar) {
                        peaks[currentBar] = peak.coerceIn(0f, 1f)
                        currentBar++
                        samplesInBar = 0L
                        peak = 0f
                    }
                    i += 2
                }
            }
            if (currentBar < bars && samplesInBar > 0L) {
                peaks[currentBar] = peak.coerceIn(0f, 1f)
            }
        }

        val maxPeak = peaks.maxOrNull() ?: 1f
        if (maxPeak > 0.01f && maxPeak < 0.75f) {
            val scale = (0.92f / maxPeak).coerceAtMost(4f)
            for (i in peaks.indices) {
                peaks[i] = (peaks[i] * scale).coerceIn(0f, 1f)
            }
        }
        return peaks
    }

    fun saveWaveform(peaks: FloatArray, outFile: File) {
        outFile.parentFile?.mkdirs()
        DataOutputStream(FileOutputStream(outFile)).use { dos ->
            dos.writeInt(peaks.size)
            for (p in peaks) dos.writeFloat(p)
        }
    }

    fun loadWaveform(path: String?): FloatArray {
        if (path.isNullOrBlank()) return FloatArray(0)
        val file = File(path)
        if (!file.exists() || file.length() < 4L) return FloatArray(0)
        return runCatching {
            DataInputStream(FileInputStream(file)).use { dis ->
                val count = dis.readInt().coerceIn(0, 4096)
                FloatArray(count) { dis.readFloat().coerceIn(0f, 1f) }
            }
        }.getOrDefault(FloatArray(0))
    }

    fun formatDurationMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (safe % 1000L) / 100L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatDurationCompact(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
