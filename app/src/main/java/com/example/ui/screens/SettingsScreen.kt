package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudioSettings
import com.example.ui.theme.StudioMonoStyle
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackMusicAmber
import com.example.ui.theme.WaveOriginalTeal
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    onBack: () -> Unit,
    onUpdateSettings: ((StudioSettings) -> StudioSettings) -> Unit,
    onClearCache: () -> Unit,
) {
    BackHandler { onBack() }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(StudioObsidian),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت", tint = TextPrimary)
                        }
                        Text("تنظیمات استودیو", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    }
                }

                // Noise reduction profile (fully offline, no download required)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = StudioSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, WaveOriginalTeal.copy(alpha = 0.35f)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.AutoFixHigh, null, tint = WaveOriginalTeal, modifier = Modifier.size(20.dp))
                                    Text("نویزگیری و زنجیرهٔ ووکال", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                }
                                Text(
                                    text = if (settings.enhancedNoiseSuppression) "حالت پیشرفته" else "حالت استاندارد",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (settings.enhancedNoiseSuppression) StudioSuccess else TextSecondary,
                                )
                            }

                            Text(
                                text = "پروفایل نویز از سکوت ابتدای هر ضبط ساخته می‌شود. حالت پیشرفته گیت سخت‌گیرانه‌تر و سرکوب چندباندی را برای محیط‌های پرنویز فعال می‌کند؛ همه‌چیز روی گوشی و بدون اینترنت اجرا می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("نویزگیری پیشرفته (چندباندی)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("مناسب اتاق پرسروصدا • کمی محافظه‌کارتر روی صدای تنفس", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                Switch(
                                    checked = settings.enhancedNoiseSuppression,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(enhancedNoiseSuppression = v) } },
                                    modifier = Modifier.testTag("enhanced_noise_switch"),
                                    colors = SwitchDefaults.colors(checkedTrackColor = WaveOriginalTeal, checkedThumbColor = StudioObsidian),
                                )
                            }

                            SettingSlider(
                                label = "حساسیت گیت نویز (بالاتر = سخت‌گیرتر)",
                                valueLabel = String.format(Locale.US, "%.1f dB", settings.noiseGateMarginDb),
                                value = settings.noiseGateMarginDb,
                                range = 3f..12f,
                                onChange = { v -> onUpdateSettings { it.copy(noiseGateMarginDb = v) } },
                            )
                        }
                    }
                }

                // Studio Mastering & Vocal DSP parameters
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = StudioSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Tune, null, tint = TrackMusicAmber, modifier = Modifier.size(20.dp))
                                Text("پارامترهای مسترینگ و ووکال", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }

                            SettingSlider(
                                label = "بلندی هدف (EBU R128)",
                                valueLabel = String.format(Locale.US, "%.1f LUFS", settings.targetLufs),
                                value = settings.targetLufs,
                                range = -18f..-10f,
                                onChange = { v -> onUpdateSettings { it.copy(targetLufs = v) } },
                            )
                            SettingSlider(
                                label = "لیمیتر پیک واقعی",
                                valueLabel = String.format(Locale.US, "%.1f dBTP", settings.truePeakDb),
                                value = settings.truePeakDb,
                                range = -3.0f..-0.5f,
                                onChange = { v -> onUpdateSettings { it.copy(truePeakDb = v) } },
                            )
                            SettingSlider(
                                label = "فیلتر High-Pass",
                                valueLabel = "${settings.highPassHz.toInt()} Hz",
                                value = settings.highPassHz,
                                range = 75f..110f,
                                onChange = { v -> onUpdateSettings { it.copy(highPassHz = v) } },
                            )
                            SettingSlider(
                                label = "نسبت کمپرسور ووکال",
                                valueLabel = String.format(Locale.US, "%.1f:1", settings.compressorRatio),
                                value = settings.compressorRatio,
                                range = 3.0f..4.0f,
                                onChange = { v -> onUpdateSettings { it.copy(compressorRatio = v) } },
                            )
                            SettingSlider(
                                label = "قدرت De-Esser (5-8 kHz)",
                                valueLabel = "${(settings.deEsserStrength * 100).toInt()}%",
                                value = settings.deEsserStrength,
                                range = 0.2f..1.0f,
                                onChange = { v -> onUpdateSettings { it.copy(deEsserStrength = v) } },
                            )
                            SettingSlider(
                                label = "تقویت حضور صدا (Presence EQ)",
                                valueLabel = String.format(Locale.US, "+%.1f dB", settings.presenceBoostDb),
                                value = settings.presenceBoostDb,
                                range = 0f..5f,
                                onChange = { v -> onUpdateSettings { it.copy(presenceBoostDb = v) } },
                            )
                        }
                    }
                }

                // Performance profile tailored for mid-range 4-6GB RAM devices
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = StudioSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Memory, null, tint = StudioSuccess, modifier = Modifier.size(20.dp))
                                Text("بهینه‌سازی عملکرد (رم محدود)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = StudioSuccess, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("پردازش قطعه‌ای کم‌مصرف (Chunk-Based) همیشه فعال است", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("تمام مراحل ضبط، نویزگیری، میکس و کپی تصویر جریانی هستند؛ مناسب گوشی‌های ۴ تا ۶ گیگ رم مثل Redmi Note 9S", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("روشن نگه‌داشتن صفحه حین ضبط", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("جلوگیری از خاموش شدن صفحه وسط گویندگی", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                Switch(
                                    checked = settings.keepScreenOn,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(keepScreenOn = v) } },
                                    colors = SwitchDefaults.colors(checkedTrackColor = StudioSuccess, checkedThumbColor = StudioObsidian),
                                )
                            }
                            OutlinedButton(
                                onClick = onClearCache,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clear_cache_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.CleaningServices, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("پاک‌سازی فایل‌های موقت پردازش", color = TextPrimary)
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "SalviaDub • پردازش بومی اندروید (MediaCodec / MediaMuxer) بدون افت کیفیت تصویر و بدون دسترسی به اینترنت",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Text(valueLabel, style = StudioMonoStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize), color = WaveOriginalTeal)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = WaveOriginalTeal,
                activeTrackColor = WaveOriginalTeal,
                inactiveTrackColor = StudioOutline,
            ),
        )
    }
}
