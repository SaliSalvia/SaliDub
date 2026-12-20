package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StudioSettings(
    val targetLufs: Float = -14.0f,
    val truePeakDb: Float = -1.0f,
    val highPassHz: Float = 85.0f,
    val deEsserStrength: Float = 0.55f,
    val compressorRatio: Float = 3.5f,
    val presenceBoostDb: Float = 3.0f,
    val noiseGateMarginDb: Float = 6.0f,
    /** Stricter multi-band noise gate profile for noisy rooms (fully offline). */
    val enhancedNoiseSuppression: Boolean = false,
    val keepScreenOn: Boolean = true,
)

/**
 * Local-only settings storage backed by SharedPreferences.
 * SalviaDub has no network stack and stores everything on the device.
 */
class StudioPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("salviadub_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<StudioSettings> = _settings.asStateFlow()

    private fun load(): StudioSettings {
        return StudioSettings(
            targetLufs = prefs.getFloat("target_lufs", -14.0f),
            truePeakDb = prefs.getFloat("true_peak_db", -1.0f),
            highPassHz = prefs.getFloat("high_pass_hz", 85.0f),
            deEsserStrength = prefs.getFloat("de_esser", 0.55f),
            compressorRatio = prefs.getFloat("comp_ratio", 3.5f),
            presenceBoostDb = prefs.getFloat("presence_db", 3.0f),
            noiseGateMarginDb = prefs.getFloat("gate_margin_db", 6.0f),
            enhancedNoiseSuppression = prefs.getBoolean("enhanced_noise", false),
            keepScreenOn = prefs.getBoolean("keep_screen_on", true),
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
            .putBoolean("enhanced_noise", next.enhancedNoiseSuppression)
            .putBoolean("keep_screen_on", next.keepScreenOn)
            .apply()
        _settings.value = next
    }
}
