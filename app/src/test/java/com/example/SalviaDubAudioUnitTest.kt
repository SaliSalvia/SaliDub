package com.example

import com.example.audio.AudioFormatSpec
import com.example.audio.AudioMixerAndMaster
import com.example.audio.StudioDspProcessor
import com.example.audio.WavUtils
import com.example.data.AudioTrackEntity
import com.example.data.StudioSettings
import com.example.data.TrackType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

class SalviaDubAudioUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeSyntheticWav(file: File, durationSec: Double, amplitudeAt: (Int) -> Double) {
        val totalSamples = (AudioFormatSpec.SAMPLE_RATE * durationSec).toInt()
        val rawBytes = ByteArray(totalSamples * 2)
        for (i in 0 until totalSamples) {
            val s = (amplitudeAt(i).coerceIn(-1.0, 1.0) * 32767.0).toInt()
            rawBytes[i * 2] = (s and 0xFF).toByte()
            rawBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        FileOutputStream(file).use { out ->
            out.write(ByteArray(AudioFormatSpec.WAV_HEADER_SIZE))
            out.write(rawBytes)
        }
        WavUtils.writeWavHeader(file, rawBytes.size.toLong())
    }

    @Test
    fun wavUtils_durationAndWaveformRoundTrip() {
        val wavFile = tempFolder.newFile("tone.wav")
        writeSyntheticWav(wavFile, 1.0) { i ->
            0.5 * sin(2.0 * PI * 440.0 * i / AudioFormatSpec.SAMPLE_RATE)
        }
        val (offset, len) = WavUtils.wavDataOffsetAndLength(wavFile)
        assertEquals(44L, offset)
        assertEquals(AudioFormatSpec.BYTES_PER_SECOND.toLong(), len)
        assertEquals(1000L, WavUtils.pcmBytesToDurationMs(len))

        val peaks = WavUtils.computeWaveformFromPcmOrWav(wavFile, 64)
        assertEquals(64, peaks.size)
        assertTrue(peaks.all { it in 0f..1f })

        val wfFile = tempFolder.newFile("tone.wf")
        WavUtils.saveWaveform(peaks, wfFile)
        val loaded = WavUtils.loadWaveform(wfFile.absolutePath)
        assertEquals(peaks.size, loaded.size)
        assertEquals(peaks[10], loaded[10], 0.001f)
    }

    @Test
    fun studioDsp_processesNoisyRecordingAndProducesValidWav() = runTest {
        val raw = tempFolder.newFile("mic_raw.wav")
        val proc = tempFolder.newFile("mic_proc.wav")
        val procWf = tempFolder.newFile("mic_proc.wf")

        // First 0.6s quiet room hiss, then 1.0s vocal-band sine wave
        writeSyntheticWav(raw, 1.6) { i ->
            val t = i.toDouble() / AudioFormatSpec.SAMPLE_RATE
            if (t < 0.6) {
                0.008 * sin(2.0 * PI * 3200.0 * t)
            } else {
                0.35 * sin(2.0 * PI * 240.0 * t) + 0.12 * sin(2.0 * PI * 3200.0 * t)
            }
        }

        val result = StudioDspProcessor.processMicrophoneWav(
            rawWavFile = raw,
            outProcessedWavFile = proc,
            outProcessedWaveformFile = procWf,
            settings = StudioSettings(),
            enableNoiseGate = true,
            enableVocalChain = true,
        )

        assertTrue(proc.exists() && proc.length() > AudioFormatSpec.WAV_HEADER_SIZE)
        assertTrue(procWf.exists() && procWf.length() > 4)
        assertTrue(result.noiseFloorDb < -20f)
        assertTrue(result.peakAfterDb <= 0.1f)
    }

    @Test
    fun mixerAndMaster_normalizesLoudnessAndRespectsTruePeakLimiter() = runTest {
        val micFile = tempFolder.newFile("voice.wav")
        val bgmFile = tempFolder.newFile("bgm.wav")
        val masterFile = tempFolder.newFile("master.wav")

        writeSyntheticWav(micFile, 1.5) { i ->
            0.22 * sin(2.0 * PI * 300.0 * i / AudioFormatSpec.SAMPLE_RATE)
        }
        writeSyntheticWav(bgmFile, 1.5) { i ->
            0.15 * sin(2.0 * PI * 110.0 * i / AudioFormatSpec.SAMPLE_RATE)
        }

        val tracks = listOf(
            AudioTrackEntity(
                id = 1,
                projectId = 1,
                name = "Voice",
                type = TrackType.MICROPHONE,
                rawAudioPath = micFile.absolutePath,
                volumePercent = 120,
                durationMs = 1500,
                useProcessedAudio = false,
            ),
            AudioTrackEntity(
                id = 2,
                projectId = 1,
                name = "BGM",
                type = TrackType.IMPORTED_AUDIO,
                rawAudioPath = bgmFile.absolutePath,
                volumePercent = 40,
                durationMs = 1500,
            ),
        )

        val report = AudioMixerAndMaster.mixAndMaster(
            tracks = tracks,
            videoDurationMs = 1500L,
            outMasterWavFile = masterFile,
            targetLufs = -14.0f,
            truePeakDb = -1.0f,
            tempDir = tempFolder.root,
        )

        assertTrue(masterFile.exists() && masterFile.length() > AudioFormatSpec.WAV_HEADER_SIZE)
        assertTrue("True peak exceeded ceiling: ${report.truePeakDb}", report.truePeakDb <= -0.95f)
        assertTrue("Duration mismatch: ${report.durationMs}", report.durationMs in 1400L..1600L)
    }

    @Test
    fun formatHelpers_returnExpectedStrings() {
        assertEquals("01:05.3", WavUtils.formatDurationMs(65_320L))
        assertEquals("01:05", WavUtils.formatDurationCompact(65_320L))
        assertEquals("2.0 MB", WavUtils.formatBytes(2L * 1024L * 1024L))
    }
}
