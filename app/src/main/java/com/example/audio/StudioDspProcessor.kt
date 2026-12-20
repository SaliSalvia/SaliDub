package com.example.audio

import com.example.data.StudioSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class DspProcessResult(
    val noiseFloorDb: Float,
    val peakBeforeDb: Float,
    val peakAfterDb: Float,
    val usedEnhancedNoiseSuppression: Boolean,
)

/**
 * 100% offline studio vocal DSP processor (chunk-based for low RAM on Redmi Note 9S).
 * Pipeline applied to MICROPHONE tracks:
 *   1. Noise profile estimation from leading silence + smooth spectral noise gate
 *      (enhanced multi-band suppression when enhancedNoiseSuppression is enabled)
 *   2. Butterworth High-Pass Filter (~80-100 Hz)
 *   3. Dynamic De-Esser (~5-8 kHz sidechain detector)
 *   4. Vocal Compressor (3:1 - 4:1 ratio, soft knee, smooth attack/release)
 *   5. Presence EQ (+2..4 dB peaking filter at 3.2 kHz + subtle warm low shelf)
 */
object StudioDspProcessor {

    private class Biquad {
        var b0 = 1.0; var b1 = 0.0; var b2 = 0.0
        var a1 = 0.0; var a2 = 0.0
        private var z1 = 0.0; private var z2 = 0.0

        fun reset() { z1 = 0.0; z2 = 0.0 }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun setHighPass(freq: Double, sr: Double, q: Double = 0.7071) {
            val w0 = 2.0 * PI * freq / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 + cosW) / 2.0) / a0
            b1 = (-(1.0 + cosW)) / a0
            b2 = ((1.0 + cosW) / 2.0) / a0
            a1 = (-2.0 * cosW) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setBandPass(freq: Double, sr: Double, q: Double = 1.6) {
            val w0 = 2.0 * PI * freq / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = alpha / a0
            b1 = 0.0
            b2 = (-alpha) / a0
            a1 = (-2.0 * cosW) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setPeaking(freq: Double, sr: Double, q: Double, gainDb: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * cosW) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * cosW) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun setLowShelf(freq: Double, sr: Double, gainDb: Double, slope: Double = 0.9) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW = cos(w0)
            val sinW = sin(w0)
            val alpha = sinW / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        }
    }

    suspend fun processMicrophoneWav(
        rawWavFile: File,
        outProcessedWavFile: File,
        outProcessedWaveformFile: File,
        settings: StudioSettings,
        enableNoiseGate: Boolean,
        enableVocalChain: Boolean,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): DspProcessResult = withContext(Dispatchers.Default) {
        val sr = AudioFormatSpec.SAMPLE_RATE.toDouble()
        val (offset, dataLen) = WavUtils.wavDataOffsetAndLength(rawWavFile)
        if (dataLen <= 0L) {
            outProcessedWavFile.parentFile?.mkdirs()
            rawWavFile.copyTo(outProcessedWavFile, overwrite = true)
            WavUtils.saveWaveform(FloatArray(0), outProcessedWaveformFile)
            return@withContext DspProcessResult(-60f, -60f, -60f, false)
        }

        // Step 1: Estimate noise floor from the quietest windows in the first 600ms (or whole clip if short)
        onProgress(0.12f, "تحلیل پروفایل نویز سکوت…")
        val noiseFloorRms = estimateNoiseFloorRms(rawWavFile, offset, dataLen)
        val noiseFloorDb = (20.0 * log10(max(noiseFloorRms, 1e-6))).toFloat().coerceIn(-90f, -15f)
        val gateMarginLinear = 10.0.pow(settings.noiseGateMarginDb / 20.0)
        val enhancedMode = settings.enhancedNoiseSuppression
        val gateThreshold = (noiseFloorRms * gateMarginLinear * if (enhancedMode) 1.25 else 1.0).coerceIn(0.0025, 0.08)
        val gateAttenuationFloor = if (enhancedMode) 0.06 else 0.14

        // Filters
        val hpf = Biquad().apply { setHighPass(settings.highPassHz.toDouble().coerceIn(70.0, 120.0), sr) }
        val deEsserDetector = Biquad().apply { setBandPass(6200.0, sr, q = 1.8) }
        val deEsserNotch = Biquad().apply { setPeaking(6200.0, sr, q = 2.0, gainDb = -6.0 * settings.deEsserStrength.coerceIn(0.1f, 1.0f)) }
        val presenceEq = Biquad().apply { setPeaking(3200.0, sr, q = 1.0, gainDb = settings.presenceBoostDb.toDouble().coerceIn(0.0, 6.0)) }
        val warmthEq = Biquad().apply { setLowShelf(180.0, sr, gainDb = 1.4) }
        val lowBandSplit = Biquad().apply { setHighPass(220.0, sr) } // used only in enhanced noise mode

        // Envelope coefficients
        val gateAttack = exp(-1.0 / (0.004 * sr))
        val gateRelease = exp(-1.0 / (0.085 * sr))
        var gateEnv = 0.0
        var gateGain = 1.0

        val deEssAttack = exp(-1.0 / (0.0015 * sr))
        val deEssRelease = exp(-1.0 / (0.045 * sr))
        var sibEnv = 0.0

        // Vocal compressor (~3.5:1 ratio, threshold -18 dBFS, soft makeup)
        val compThresholdDb = -18.0
        val compRatio = settings.compressorRatio.toDouble().coerceIn(2.5, 5.0)
        val compAttack = exp(-1.0 / (0.008 * sr))
        val compRelease = exp(-1.0 / (0.110 * sr))
        val makeupGainLinear = 10.0.pow(2.8 / 20.0)
        var compEnv = 0.0

        var peakBefore = 0.0
        var peakAfter = 0.0
        val chunkBytes = 16 * 1024
        val buf = ByteArray(chunkBytes)
        val outBuf = ByteArray(chunkBytes)
        var processedBytes = 0L

        onProgress(0.32f, if (enhancedMode) "نویزگیری پیشرفتهٔ چندباندی…" else "حذف نویز و زنجیرهٔ ووکال استودیویی…")
        outProcessedWavFile.parentFile?.mkdirs()

        try {
        FileInputStream(rawWavFile).use { input ->
            if (offset > 0L) input.skip(offset)
            FileOutputStream(outProcessedWavFile).use { out ->
                out.write(ByteArray(AudioFormatSpec.WAV_HEADER_SIZE))
                while (true) {
                    val read = input.read(buf)
                    if (read <= 1) break
                    val usable = read - (read % 2)
                    var i = 0
                    while (i < usable) {
                        val lo = buf[i].toInt() and 0xFF
                        val hi = buf[i + 1].toInt()
                        var x = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
                        if (abs(x) > peakBefore) peakBefore = abs(x)

                        // Stage 1: Noise Gate / Spectral Suppression
                        if (enableNoiseGate) {
                            val absX = abs(x)
                            gateEnv = if (absX > gateEnv) {
                                gateAttack * gateEnv + (1.0 - gateAttack) * absX
                            } else {
                                gateRelease * gateEnv + (1.0 - gateRelease) * absX
                            }
                            val targetGate = when {
                                gateEnv >= gateThreshold -> 1.0
                                gateEnv <= gateThreshold * 0.4 -> gateAttenuationFloor
                                else -> {
                                    val t = (gateEnv - gateThreshold * 0.4) / (gateThreshold * 0.6)
                                    gateAttenuationFloor + (1.0 - gateAttenuationFloor) * t * t
                                }
                            }
                            gateGain = 0.992 * gateGain + 0.008 * targetGate
                            if (enhancedMode && targetGate < 0.7) {
                                // Mild high-mid suppression when speech is absent
                                val speechBand = lowBandSplit.process(x)
                                x = speechBand * gateGain + (x - speechBand) * (gateGain * 0.72)
                            } else {
                                x *= gateGain
                            }
                        }

                        // Stage 2: Studio Vocal Chain
                        if (enableVocalChain) {
                            // High-pass ~85 Hz
                            x = hpf.process(x)

                            // Dynamic De-Esser (~6.2 kHz)
                            val sib = abs(deEsserDetector.process(x))
                            sibEnv = if (sib > sibEnv) {
                                deEssAttack * sibEnv + (1.0 - deEssAttack) * sib
                            } else {
                                deEssRelease * sibEnv + (1.0 - deEssRelease) * sib
                            }
                            if (sibEnv > 0.045) {
                                val notched = deEsserNotch.process(x)
                                val blend = ((sibEnv - 0.045) * 7.5 * settings.deEsserStrength).coerceIn(0.0, 0.85)
                                x = x * (1.0 - blend) + notched * blend
                            } else {
                                deEsserNotch.process(x) // keep filter state warm
                            }

                            // Vocal Compressor (3:1 - 4:1)
                            val level = abs(x)
                            compEnv = if (level > compEnv) {
                                compAttack * compEnv + (1.0 - compAttack) * level
                            } else {
                                compRelease * compEnv + (1.0 - compRelease) * level
                            }
                            val envDb = 20.0 * log10(max(compEnv, 1e-6))
                            if (envDb > compThresholdDb) {
                                val over = envDb - compThresholdDb
                                val gainReductionDb = over * (1.0 - 1.0 / compRatio)
                                val grLinear = 10.0.pow(-gainReductionDb / 20.0)
                                x *= grLinear
                            }
                            x *= makeupGainLinear

                            // Presence EQ & warmth
                            x = presenceEq.process(x)
                            x = warmthEq.process(x)
                        }

                        // Soft safety clipper (-0.5 dBFS)
                        if (abs(x) > 0.90) {
                            val sign = if (x >= 0) 1.0 else -1.0
                            val excess = abs(x) - 0.90
                            x = sign * (0.90 + 0.09 * (excess / (excess + 0.12)))
                        }
                        if (abs(x) > peakAfter) peakAfter = abs(x)

                        val outSample = (x * 32767.0).toInt().coerceIn(-32768, 32767)
                        outBuf[i] = (outSample and 0xFF).toByte()
                        outBuf[i + 1] = ((outSample shr 8) and 0xFF).toByte()
                        i += 2
                    }
                    out.write(outBuf, 0, usable)
                    processedBytes += usable
                    val prog = 0.32f + 0.56f * (processedBytes.toFloat() / dataLen.coerceAtLeast(1L).toFloat())
                    onProgress(prog.coerceIn(0.32f, 0.88f), "اعمال فیلتر و اکولایزر استودیویی…")
                }
            }
        }

        } catch (t: Throwable) {
            // Never leave a half-written processed WAV behind if processing is interrupted.
            runCatching { outProcessedWavFile.delete() }
            runCatching { outProcessedWaveformFile.delete() }
            throw t
        }

        WavUtils.writeWavHeader(outProcessedWavFile, processedBytes)
        onProgress(0.92f, "ساخت نوار موج صوتی…")
        val peaks = WavUtils.computeWaveformFromPcmOrWav(outProcessedWavFile, 260)
        WavUtils.saveWaveform(peaks, outProcessedWaveformFile)
        onProgress(1f, "پردازش با موفقیت انجام شد")

        DspProcessResult(
            noiseFloorDb = noiseFloorDb,
            peakBeforeDb = (20.0 * log10(max(peakBefore, 1e-6))).toFloat(),
            peakAfterDb = (20.0 * log10(max(peakAfter, 1e-6))).toFloat(),
            usedEnhancedNoiseSuppression = enhancedMode,
        )
    }

    private fun estimateNoiseFloorRms(file: File, offset: Long, dataLen: Long): Double {
        val windowSamples = AudioFormatSpec.SAMPLE_RATE / 20 // 50ms windows
        val maxInspectBytes = min(dataLen, (AudioFormatSpec.BYTES_PER_SECOND * 1.2).toLong())
        val bytesPerWindow = windowSamples * 2
        val buffer = ByteArray(bytesPerWindow)
        val windowRmsList = mutableListOf<Double>()

        FileInputStream(file).use { input ->
            if (offset > 0L) input.skip(offset)
            var readTotal = 0L
            while (readTotal < maxInspectBytes) {
                val read = input.read(buffer)
                if (read < bytesPerWindow / 2) break
                var sumSq = 0.0
                val count = read / 2
                var i = 0
                while (i + 1 < read) {
                    val lo = buffer[i].toInt() and 0xFF
                    val hi = buffer[i + 1].toInt()
                    val s = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
                    sumSq += s * s
                    i += 2
                }
                val rms = sqrt(sumSq / count.coerceAtLeast(1))
                if (rms > 0.0001) windowRmsList.add(rms)
                readTotal += read
            }
        }
        if (windowRmsList.isEmpty()) return 0.006
        windowRmsList.sort()
        // Take 25th percentile to capture room tone even if speaker starts slightly early
        val idx = (windowRmsList.size * 0.25).toInt().coerceIn(0, windowRmsList.lastIndex)
        return windowRmsList[idx].coerceIn(0.001, 0.05)
    }
}
