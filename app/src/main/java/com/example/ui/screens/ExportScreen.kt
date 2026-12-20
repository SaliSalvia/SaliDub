package com.example.ui.screens

import android.content.Intent
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.audio.WavUtils
import com.example.data.AudioTrackEntity
import com.example.data.DubProjectEntity
import com.example.data.StudioSettings
import com.example.ui.ExportUiState
import com.example.ui.theme.StudioDanger
import com.example.ui.theme.StudioMonoStyle
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackMusicAmber
import com.example.ui.theme.WaveOriginalTeal
import com.example.ui.theme.WaveRecordCoral
import java.io.File
import java.util.Locale

@Composable
fun ExportScreen(
    project: DubProjectEntity?,
    tracks: List<AudioTrackEntity>,
    settings: StudioSettings,
    exportState: ExportUiState,
    onBack: () -> Unit,
    onStartExport: () -> Unit,
    onSaveToDevice: () -> Unit,
    onCreateShareIntent: () -> Intent?,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val enabledTracks = tracks.filter { !it.isMuted && it.volumePercent > 0 }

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
                            enabled = !exportState.isExporting,
                            modifier = Modifier.testTag("export_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت", tint = TextPrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("خروجی نهایی و مسترینگ", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(project?.title ?: "", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }

                // Mix & Mastering spec summary card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = StudioSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.GraphicEq, null, tint = WaveOriginalTeal, modifier = Modifier.size(20.dp))
                                Text("خلاصهٔ میکس و مسترینگ", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            SpecRow("تعداد لاین‌های فعال", "${enabledTracks.size} از ${tracks.size} لاین", WaveOriginalTeal)
                            SpecRow(
                                "بلندی هدف (EBU R128 / BS.1770)",
                                String.format(Locale.US, "%.1f LUFS", settings.targetLufs),
                                WaveRecordCoral,
                            )
                            SpecRow(
                                "لیمیتر پیک واقعی (True-Peak)",
                                String.format(Locale.US, "%.1f dBTP", settings.truePeakDb),
                                TrackMusicAmber,
                            )
                            SpecRow(
                                "پردازش تصویر",
                                "کپی بی‌افت (-c:v copy)",
                                StudioSuccess,
                            )
                            SpecRow(
                                "صدای اصلی ویدیو",
                                if (project?.hasOriginalAudio == true) "تشخیص داده شد — جایگزین می‌شود" else "ویدیوی بی‌صدا — اضافه می‌شود",
                                TextSecondary,
                            )
                        }
                    }
                }

                // Progress card during export
                if (exportState.isExporting) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("export_progress_card"),
                            shape = RoundedCornerShape(18.dp),
                            color = StudioSurfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.2.dp, WaveOriginalTeal.copy(alpha = 0.6f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = exportState.stageLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "${(exportState.progress * 100).toInt()}%",
                                        style = StudioMonoStyle,
                                        color = WaveOriginalTeal,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { exportState.progress },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                                    color = WaveOriginalTeal,
                                    trackColor = StudioOutline,
                                )
                                Text(
                                    text = "ممکنه چند ثانیه تا چند دقیقه طول بکشد، لطفاً اپ را نبندید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TrackMusicAmber,
                                )
                            }
                        }
                    }
                }

                // Error state
                exportState.errorMessage?.let { err ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioDanger.copy(alpha = 0.12f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioDanger.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = StudioDanger)
                                Text(err, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                    }
                }

                // Completed output preview + Save / Share actions
                val outputPath = exportState.outputMp4Path
                if (outputPath != null && File(outputPath).exists()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("export_complete_card"),
                            shape = RoundedCornerShape(20.dp),
                            color = StudioSurface,
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, StudioSuccess.copy(alpha = 0.6f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(StudioSuccess.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = StudioSuccess, modifier = Modifier.size(18.dp))
                                    }
                                    Column {
                                        Text("ویدیوی نهایی آماده است!", style = MaterialTheme.typography.titleMedium, color = StudioSuccess)
                                        Text(
                                            text = "حجم فایل: ${WavUtils.formatBytes(File(outputPath).length())}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                        )
                                    }
                                }

                                // Measured mastering readout
                                exportState.report?.let { rep ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(StudioObsidian)
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        MetricMini("ورودی", String.format(Locale.US, "%.1f LUFS", rep.measuredInputLufs), TextSecondary)
                                        MetricMini("خروجی", String.format(Locale.US, "%.1f LUFS", rep.outputLufs), StudioSuccess)
                                        MetricMini("پیک", String.format(Locale.US, "%.1f dB", rep.truePeakDb), WaveOriginalTeal)
                                    }
                                }

                                // Inline final video preview
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Black),
                                ) {
                                    AndroidView(
                                        modifier = Modifier.fillMaxSize(),
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                setOnErrorListener { _, _, _ -> true }
                                                setVideoPath(outputPath)
                                                val controller = MediaController(ctx)
                                                controller.setAnchorView(this)
                                                setMediaController(controller)
                                                setOnPreparedListener {
                                                    seekTo(100)
                                                }
                                            }
                                        },
                                        onRelease = { videoView ->
                                            runCatching { videoView.stopPlayback() }
                                        },
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = onSaveToDevice,
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("save_export_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = WaveOriginalTeal,
                                            contentColor = StudioObsidian,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(19.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (exportState.savedUri != null) "ذخیره شد" else "ذخیره در دستگاه",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onCreateShareIntent()?.let { intent ->
                                                runCatching { context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری ویدیو")) }
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("share_export_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                                    ) {
                                        Icon(Icons.Rounded.Share, null, tint = TextPrimary, modifier = Modifier.size(19.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("اشتراک‌گذاری", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                } else if (!exportState.isExporting) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onStartExport,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("start_export_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WaveOriginalTeal,
                                    contentColor = StudioObsidian,
                                ),
                            ) {
                                Icon(Icons.Rounded.MovieCreation, null, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "ساخت و مسترینگ ویدیوی نهایی",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            Text(
                                text = "تمام پردازش‌ها به‌صورت chunk-based و بدون افت کیفیت تصویر روی گوشی انجام می‌شوند.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(value, style = StudioMonoStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize), color = valueColor)
    }
}

@Composable
private fun MetricMini(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = StudioMonoStyle, color = color)
    }
}
