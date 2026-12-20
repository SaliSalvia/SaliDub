package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Editable constant referencing the MIT-licensed Rikorose/DeepFilterNet release.
 * Users can override this URL in Settings to point to any compatible ONNX model bundle.
 */
object DeepFilterNetConfig {
    const val DEFAULT_MODEL_URL =
        "https://github.com/Rikorose/DeepFilterNet/releases/download/v0.5.6/DeepFilterNet3_onnx.tar.gz"
    const val MODEL_FILE_NAME = "deepfilternet3_onnx_pack.tar.gz"
    const val REPO_LABEL = "Rikorose/DeepFilterNet (MIT)"
}

data class StudioSettings(
    val targetLufs: Float = -14.0f,
    val truePeakDb: Float = -1.0f,
    val highPassHz: Float = 85.0f,
    val deEsserStrength: Float = 0.55f,
    val compressorRatio: Float = 3.5f,
    val presenceBoostDb: Float = 3.0f,
    val noiseGateMarginDb: Float = 6.0f,
    val lowMemoryChunkMode: Boolean = true,
    val keepScreenOn: Boolean = true,
    val deepFilterEnabled: Boolean = false,
    val deepFilterInstalled: Boolean = false,
    val deepFilterSizeBytes: Long = 0L,
    val deepFilterModelUrl: String = DeepFilterNetConfig.DEFAULT_MODEL_URL,
)

class StudioPreferences(private val context: Context) {
    private val prefs = context.getSharedPreferences("salviadub_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<StudioSettings> = _settings.asStateFlow()

    val modelFile: File
        get() = File(File(context.filesDir, "models").apply { mkdirs() }, DeepFilterNetConfig.MODEL_FILE_NAME)

    private fun load(): StudioSettings {
        val model = modelFile
        val installed = model.exists() && model.length() > 1024L
        return StudioSettings(
            targetLufs = prefs.getFloat("target_lufs", -14.0f),
            truePeakDb = prefs.getFloat("true_peak_db", -1.0f),
            highPassHz = prefs.getFloat("high_pass_hz", 85.0f),
            deEsserStrength = prefs.getFloat("de_esser", 0.55f),
            compressorRatio = prefs.getFloat("comp_ratio", 3.5f),
            presenceBoostDb = prefs.getFloat("presence_db", 3.0f),
            noiseGateMarginDb = prefs.getFloat("gate_margin_db", 6.0f),
            lowMemoryChunkMode = prefs.getBoolean("low_mem_chunk", true),
            keepScreenOn = prefs.getBoolean("keep_screen_on", true),
            deepFilterEnabled = installed && prefs.getBoolean("df_enabled", false),
            deepFilterInstalled = installed,
            deepFilterSizeBytes = if (installed) model.length() else 0L,
            deepFilterModelUrl = prefs.getString("df_url", DeepFilterNetConfig.DEFAULT_MODEL_URL)
                ?: DeepFilterNetConfig.DEFAULT_MODEL_URL,
        )
    }

    fun update(transform: (StudioSettings) -> StudioSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putFloat("target_lufs", next.targetLufs)
            .putFloat("true_peak_db", next.truePeakDb)
            .putFloat("high_pass_hz", next.highPassHz)
            .putFloat("de_esser", next.deEsserStrength)
            .putFloat("comp_ratio", next.compressorRatio)
            .putFloat("presence_db", next.presenceBoostDb)
            .putFloat("gate_margin_db", next.noiseGateMarginDb)
            .putBoolean("low_mem_chunk", next.lowMemoryChunkMode)
            .putBoolean("keep_screen_on", next.keepScreenOn)
            .putBoolean("df_enabled", next.deepFilterEnabled)
            .putString("df_url", next.deepFilterModelUrl)
            .apply()
        _settings.value = next
    }

    fun refreshModelState() {
        val model = modelFile
        val installed = model.exists() && model.length() > 1024L
        update {
            it.copy(
                deepFilterInstalled = installed,
                deepFilterSizeBytes = if (installed) model.length() else 0L,
                deepFilterEnabled = if (installed) it.deepFilterEnabled else false,
            )
        }
    }
}
