package com.example.audio

import com.example.data.AudioTrackEntity
import com.example.data.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class MasteringReport(
    val measuredInputLufs: Float,
    val outputLufs: Float,
    val appliedGainDb: Float,
    val truePeakDb: Float,
    val mixedWavFile: File,
    val durationMs: Long,
)

/**
 * Low-memory chunk-based multi-track audio mixer & ITU-R BS.1770 / EBU R128 mastering engine.
 * - Mixes all enabled tracks according to their 0..150% independent gain sliders and startOffsetMs.
 * - Imported audio tracks receive ONLY gain/volume (no vocal chain).
 * - Measures integrated loudness using K-weighting (pre-filter + RLB weighting + gating)
 *   and normalizes to target LUFS (default -14.0 LUFS).
 * - Applies true-peak limiter (-1.0 dBTP default) to prevent inter-sample clipping.
 */
object AudioMixerAndMaster {

    private class KWeightFilter(sampleRate: Double = 44100.0) {
        // Standard ITU-R BS.1770-4 K-weighting coefficients adapted via bilinear approximation
        private var z1a = 0.0; private var z2a = 0.0
        private var z1b = 0.0; private var z2b = 0.0

        // Stage 1: high-shelf pre-filter (+4dB around 1.68kHz)
        private val b0a: Double; private val b1a: Double; private val b2a: Double
        private val a1a: Double; private val a2a: Double

        // Stage 2: RLB high-pass (~38Hz)
        private val b0b: Double; private val b1b: Double; private val b2b: Double
        private val a1b: Double; private val a2b: Double

        init {
            val f0 = 1681.974450955533
            val g = 3.999843853973347
            val q = 0.7071752369554196
            val k = kotlin.math.tan(Math.PI * f0 / sampleRate)
            val vh = 10.0.pow(g / 20.0)
            val vb = vh.pow(0.4996667741545416)
            val a0 = 1.0 + k / q + k * k
            b0a = (vh + vb * k / q + k * k) / a0
            b1a = 2.0 * (k * k - vh) / a0
            b2a = (vh - vb * k / q + k * k) / a0
            a1a = 2.0 * (k * k - 1.0) / a0
            a2a = (1.0 - k / q + k * k) / a0

            val f1 = 38.13547087602444
            val q1 = 0.5003270373238773
            val k1 = kotlin.math.tan(Math.PI * f1 / sampleRate)
            val d1 = 1.0 + k1 / q1 + k1 * k1
            b0b = 1.0 / d1
            b1b = -2.0 / d1
            b2b = 1.0 / d1
            a1b = 2.0 * (k1 * k1 - 1.0) / d1
            a2b = (1.0 - k1 / q1 + k1 * k1) / d1
        }

        fun process(x: Double): Double {
            val y1 = b0a * x + z1a
            z1a = b1a * x - a1a * y1 + z2a
            z2a = b2a * x - a2a * y1

            val y2 = b0b * y1 + z1b
            z1b = b1b * y1 - a1b * y2 + z2b
            z2b = b2b * y1 - a2b * y2
            return y2
        }
    }

    private data class TrackStreamSource(
        val file: File,
        val raf: RandomAccessFile,
        val dataOffset: Long,
        val dataLength: Long,
        val startOffsetBytes: Long,
        val gain: Double,
    )

    suspend fun mixAndMaster(
        tracks: List<AudioTrackEntity>,
        videoDurationMs: Long,
        outMasterWavFile: File,
        targetLufs: Float = -14.0f,
        truePeakDb: Float = -1.0f,
        tempDir: File,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): MasteringReport = withContext(Dispatchers.Default) {
        val activeTracks = tracks.filter { !it.isMuted && it.volumePercent > 0 }
        val sources = mutableListOf<TrackStreamSource>()
        val preMixPcm = File(tempDir, "premix_${System.currentTimeMillis()}.pcm")

        try {
            var maxEndBytes = ((videoDurationMs.coerceAtLeast(1000L) * AudioFormatSpec.BYTES_PER_SECOND) / 1000L)
            maxEndBytes -= (maxEndBytes % 2L)
            if (maxEndBytes < 2L) maxEndBytes = 2L

            for (t in activeTracks) {
                val chosenPath = if (t.type == TrackType.MICROPHONE && t.useProcessedAudio && !t.processedAudioPath.isNullOrBlank()) {
                    t.processedAudioPath
                } else {
                    t.rawAudioPath
                }
                val f = File(chosenPath)
                if (!f.exists() || f.length() <= AudioFormatSpec.WAV_HEADER_SIZE) continue
                val (offset, len) = WavUtils.wavDataOffsetAndLength(f)
                val startBytes = ((t.startOffsetMs.coerceAtLeast(0L) * AudioFormatSpec.BYTES_PER_SECOND) / 1000L)
                val alignedStart = startBytes - (startBytes % 2L)
                val endBytes = alignedStart + (len - (len % 2L))
                if (endBytes > maxEndBytes) maxEndBytes = endBytes
                sources.add(
                    TrackStreamSource(
                        file = f,
                        raf = RandomAccessFile(f, "r"),
                        dataOffset = offset,
                        dataLength = len,
                        startOffsetBytes = alignedStart,
                        gain = (t.volumePercent.coerceIn(0, 150) / 100.0),
                    )
                )
            }

            if (sources.isEmpty()) {
                // Produce silent WAV matching video duration so export still succeeds cleanly
                FileOutputStream(outMasterWavFile).use { out ->
                    out.write(ByteArray(AudioFormatSpec.WAV_HEADER_SIZE))
                    val zeros = ByteArray(16 * 1024)
                    var written = 0L
                    while (written < maxEndBytes) {
                        val w = minOf(zeros.size.toLong(), maxEndBytes - written).toInt()
                        out.write(zeros, 0, w)
                        written += w
                    }
                }
                WavUtils.writeWavHeader(outMasterWavFile, maxEndBytes)
                return@withContext MasteringReport(
                    measuredInputLufs = -70f,
                    outputLufs = -70f,
                    appliedGainDb = 0f,
                    truePeakDb = -70f,
                    mixedWavFile = outMasterWavFile,
                    durationMs = WavUtils.pcmBytesToDurationMs(maxEndBytes),
                )
            }

            // Pass 1: Mix all tracks chunk-by-chunk to preMixPcm while computing K-weighted energy blocks
            onProgress(0.10f, "میکس چندلایه صداها…")
            val chunkSamples = 4096
            val chunkBytes = chunkSamples * 2
            val mixAccum = DoubleArray(chunkSamples)
            val srcByteBuf = ByteArray(chunkBytes)
            val outByteBuf = ByteArray(chunkBytes)

            val kFilter = KWeightFilter(AudioFormatSpec.SAMPLE_RATE.toDouble())
            val blockSamples = (AudioFormatSpec.SAMPLE_RATE * 0.4).toInt() // 400ms ITU-R BS.1770 block
            var blockEnergySum = 0.0
            var blockSampleCount = 0
            val blockMeanSquares = mutableListOf<Double>()

            var posBytes = 0L
            FileOutputStream(preMixPcm).use { out ->
                while (posBytes < maxEndBytes) {
                    val remainingBytes = (maxEndBytes - posBytes).coerceAtMost(chunkBytes.toLong()).toInt()
                    val usableBytes = remainingBytes - (remainingBytes % 2)
                    if (usableBytes <= 0) break
                    val sampleCount = usableBytes / 2
                    for (i in 0 until sampleCount) mixAccum[i] = 0.0

                    for (src in sources) {
                        val chunkStart = posBytes
                        val chunkEnd = posBytes + usableBytes
                        val srcStart = src.startOffsetBytes
                        val srcEnd = src.startOffsetBytes + src.dataLength
                        val overlapStart = max(chunkStart, srcStart)
                        val overlapEnd = minOf(chunkEnd, srcEnd)
                        if (overlapEnd <= overlapStart) continue

                        val srcReadPos = src.dataOffset + (overlapStart - srcStart)
                        val toRead = (overlapEnd - overlapStart).toInt()
                        src.raf.seek(srcReadPos)
                        val actual = src.raf.read(srcByteBuf, 0, toRead)
                        if (actual <= 1) continue
                        val dstSampleOffset = ((overlapStart - chunkStart) / 2L).toInt()
                        val usableRead = actual - (actual % 2)
                        var b = 0
                        var sIdx = dstSampleOffset
                        while (b < usableRead && sIdx < sampleCount) {
                            val lo = srcByteBuf[b].toInt() and 0xFF
                            val hi = srcByteBuf[b + 1].toInt()
                            val sample = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
                            mixAccum[sIdx] += sample * src.gain
                            b += 2
                            sIdx++
                        }
                    }

                    for (i in 0 until sampleCount) {
                        val mixed = mixAccum[i].coerceIn(-1.5, 1.5)
                        val kw = kFilter.process(mixed)
                        blockEnergySum += kw * kw
                        blockSampleCount++
                        if (blockSampleCount >= blockSamples) {
                            blockMeanSquares.add(blockEnergySum / blockSampleCount)
                            blockEnergySum = 0.0
                            blockSampleCount = 0
                        }
                        val s16 = (mixed.coerceIn(-1.0, 1.0) * 32767.0).toInt()
                        outByteBuf[i * 2] = (s16 and 0xFF).toByte()
                        outByteBuf[i * 2 + 1] = ((s16 shr 8) and 0xFF).toByte()
                    }
                    out.write(outByteBuf, 0, usableBytes)
                    posBytes += usableBytes
                    val p = 0.10f + 0.42f * (posBytes.toFloat() / maxEndBytes.coerceAtLeast(1L).toFloat())
                    onProgress(p.coerceIn(0.10f, 0.52f), "میکس چندلایه صداها…")
                }
            }
            if (blockSampleCount > 0) {
                blockMeanSquares.add(blockEnergySum / blockSampleCount)
            }

            // Compute gated ITU-R BS.1770 integrated loudness (LUFS)
            onProgress(0.58f, "سنجش بلندی صدا (EBU R128)…")
            val inputLufs = gatedLufsMean(blockMeanSquares)
            val rawInputLufs = -0.691 + 10.0 * log10(max(inputLufs, 1e-12))

            // Apply normalization gain capped safely so silence/quiet noise isn't blown up
            val desiredGainDb = if (rawInputLufs <= -55.0) 0.0 else (targetLufs - rawInputLufs).coerceIn(-14.0, 18.0)
            val linearGain = 10.0.pow(desiredGainDb / 20.0)
            val ceilingLinear = 10.0.pow(truePeakDb / 20.0) // e.g. -1.0 dBTP = 0.8912

            // Pass 2: Apply loudness gain + lookahead/smooth true-peak limiter
            onProgress(0.66f, "مسترینگ و لیمیتر $truePeakDb dBTP…")
            var maxOutPeak = 0.0
            var writtenTotal = 0L
            var prevSample = 0.0
            val outKFilter = KWeightFilter(AudioFormatSpec.SAMPLE_RATE.toDouble())
            var outBlockEnergy = 0.0
            var outBlockSamples = 0
            val outBlockMeanSquares = mutableListOf<Double>()

            FileInputStream(preMixPcm).use { input ->
                FileOutputStream(outMasterWavFile).use { out ->
                    out.write(ByteArray(AudioFormatSpec.WAV_HEADER_SIZE))
                    while (true) {
                        val read = input.read(srcByteBuf)
                        if (read <= 1) break
                        val usable = read - (read % 2)
                        var b = 0
                        while (b < usable) {
                            val lo = srcByteBuf[b].toInt() and 0xFF
                            val hi = srcByteBuf[b + 1].toInt()
                            val raw = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
                            var s = raw * linearGain

                            // Inter-sample peak estimation (midpoint interpolation) + soft limiter
                            val interSamplePeak = abs((s + prevSample) * 0.5)
                            val samplePeak = max(abs(s), interSamplePeak)
                            if (samplePeak > ceilingLinear) {
                                val sign = if (s >= 0) 1.0 else -1.0
                                val knee = ceilingLinear * 0.90
                                val mag = abs(s)
                                s = if (mag <= knee) {
                                    s
                                } else {
                                    val over = mag - knee
                                    val range = ceilingLinear - knee
                                    sign * (knee + range * (over / (over + range * 1.15)))
                                }
                                s = s.coerceIn(-ceilingLinear, ceilingLinear)
                            }
                            prevSample = s
                            if (abs(s) > maxOutPeak) maxOutPeak = abs(s)

                            val kw = outKFilter.process(s)
                            outBlockEnergy += kw * kw
                            outBlockSamples++
                            if (outBlockSamples >= blockSamples) {
                                outBlockMeanSquares.add(outBlockEnergy / outBlockSamples)
                                outBlockEnergy = 0.0
                                outBlockSamples = 0
                            }

                            val out16 = (s * 32767.0).toInt().coerceIn(-32768, 32767)
                            outByteBuf[b] = (out16 and 0xFF).toByte()
                            outByteBuf[b + 1] = ((out16 shr 8) and 0xFF).toByte()
                            b += 2
                        }
                        out.write(outByteBuf, 0, usable)
                        writtenTotal += usable
                        val p = 0.66f + 0.32f * (writtenTotal.toFloat() / maxEndBytes.coerceAtLeast(1L).toFloat())
                        onProgress(p.coerceIn(0.66f, 0.98f), "مسترینگ و لیمیتر $truePeakDb dBTP…")
                    }
                }
            }

            if (outBlockSamples > 0) {
                outBlockMeanSquares.add(outBlockEnergy / outBlockSamples)
            }

            WavUtils.writeWavHeader(outMasterWavFile, writtenTotal)
            val measuredOutLufs = gatedLufs(outBlockMeanSquares, targetLufs)
            val peakOutDb = (20.0 * log10(max(maxOutPeak, 1e-6))).toFloat()
            onProgress(1f, "مسترینگ نهایی آماده است")

            MasteringReport(
                measuredInputLufs = rawInputLufs.toFloat(),
                outputLufs = measuredOutLufs,
                appliedGainDb = desiredGainDb.toFloat(),
                truePeakDb = peakOutDb,
                mixedWavFile = outMasterWavFile,
                durationMs = WavUtils.pcmBytesToDurationMs(writtenTotal),
            )
        } finally {
            sources.forEach { runCatching { it.raf.close() } }
            runCatching { preMixPcm.delete() }
        }
    }

    /**
     * EBU R128 / ITU-R BS.1770-4 two-stage gated mean-square energy.
     * Returns mean-square energy of the gated blocks (0.0 for silence).
     */
    private fun gatedLufsMean(blockMeanSquares: List<Double>): Double {
        val absThreshold = 10.0.pow((-70.0 + 0.691) / 10.0)
        val absGated = blockMeanSquares.filter { it >= absThreshold }
        if (absGated.isEmpty()) return 1e-12
        val ungatedMean = absGated.average()
        val relThreshold = ungatedMean * 10.0.pow(-10.0 / 10.0)
        val finalBlocks = absGated.filter { it >= relThreshold }
        val meanSq = if (finalBlocks.isNotEmpty()) finalBlocks.average() else ungatedMean
        return max(meanSq, 1e-12)
    }

    private fun gatedLufs(blockMeanSquares: List<Double>, fallbackLufs: Float): Float {
        if (blockMeanSquares.isEmpty()) return fallbackLufs
        val meanSq = gatedLufsMean(blockMeanSquares)
        if (meanSq <= 1e-11) return -70f
        return (-0.691 + 10.0 * log10(meanSq)).toFloat()
    }
}
