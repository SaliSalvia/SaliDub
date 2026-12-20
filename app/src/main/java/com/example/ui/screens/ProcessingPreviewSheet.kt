package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AudioPreviewState
import com.example.audio.WavUtils
import com.example.data.AudioTrackEntity
import com.example.ui.ProcessingStatus
import com.example.ui.components.StaticMiniWaveform
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaveOriginalTeal
import com.example.ui.theme.WaveRecordCoral
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessingPreviewSheet(
    track: AudioTrackEntity,
    processingStatus: ProcessingStatus,
    previewState: AudioPreviewState,
    enhancedNoiseActive: Boolean,
    onTogglePreviewAudio: (String, Int) -> Unit,
    onSelectVersion: (useProcessed: Boolean) -> Unit,
    onToggleDsp: (noiseGate: Boolean, vocalChain: Boolean) -> Unit,
    onReprocess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val rawPeaks = remember(track.waveformRawPath) { WavUtils.loadWaveform(track.waveformRawPath) }
    val procPeaks = remember(track.waveformProcessedPath) { WavUtils.loadWaveform(track.waveformProcessedPath) }
    val isPlayingRaw = previewState.isPlaying && previewState.playingPath == track.rawAudioPath
    val isPlayingProc = previewState.isPlaying && previewState.playingPath == track.processedAudioPath
    val isBusy = processingStatus.isActive && processingStatus.trackId == track.id

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پیش‌نمایش قبل / بعد",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${track.name} • کف نویز: ${String.format(Locale.US, "%.1f dB", track.noiseFloorDb)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(StudioSuccess.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (enhancedNoiseActive) "نویزگیری پیشرفته فعال" else "DSP استودیویی",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioSuccess,
                    )
                }
            }

            if (isBusy) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioSurfaceElevated)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, null, tint = WaveOriginalTeal, modifier = Modifier.size(18.dp))
                        Text(processingStatus.stageLabel, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                    LinearProgressIndicator(
                        progress = { processingStatus.progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = WaveOriginalTeal,
                        trackColor = StudioOutline,
                    )
                }
            }

            // BEFORE (Raw) comparison card
            AbPreviewCard(
                title = "قبل (ضبط خام میکروفون)",
                accent = WaveRecordCoral,
                peaks = rawPeaks,
                isPlaying = isPlayingRaw,
                playProgress = if (isPlayingRaw) previewState.progress else 0f,
                isSelectedForMix = !track.useProcessedAudio || !track.isProcessed,
                enabled = true,
                onPlayToggle = { onTogglePreviewAudio(track.rawAudioPath, track.volumePercent) },
                onSelect = { onSelectVersion(false) },
                testTagSuffix = "before",
            )

            // AFTER (Studio Processed) comparison card
            AbPreviewCard(
                title = "بعد (نویزگیر + زنجیرهٔ ووکال استودیویی)",
                accent = WaveOriginalTeal,
                peaks = procPeaks,
                isPlaying = isPlayingProc,
                playProgress = if (isPlayingProc) previewState.progress else 0f,
                isSelectedForMix = track.isProcessed && track.useProcessedAudio,
                enabled = track.isProcessed && !track.processedAudioPath.isNullOrBlank(),
                onPlayToggle = { track.processedAudioPath?.let { onTogglePreviewAudio(it, track.volumePercent) } },
                onSelect = { onSelectVersion(true) },
                testTagSuffix = "after",
            )

            // DSP stage toggles
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("حذف نویز (Spectral Noise-Gate)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("پروفایل نویز از سکوت ابتدای ضبط", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = track.isNoiseGateEnabled,
                        onCheckedChange = { onToggleDsp(it, track.isVocalChainEnabled) },
                        colors = SwitchDefaults.colors(checkedTrackColor = WaveOriginalTeal, checkedThumbColor = StudioObsidian),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("زنجیرهٔ ووکال استودیویی", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("High-pass 85Hz • De-esser • کمپرسور ۳.۵:۱ • EQ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = track.isVocalChainEnabled,
                        onCheckedChange = { onToggleDsp(track.isNoiseGateEnabled, it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = WaveOriginalTeal, checkedThumbColor = StudioObsidian),
                    )
                }
            }

            Button(
                onClick = onReprocess,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reprocess_track_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WaveOriginalTeal,
                    contentColor = StudioObsidian,
                ),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (track.isProcessed) "پردازش مجدد با تنظیمات فعلی" else "اعمال پردازش استودیویی",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun AbPreviewCard(
    title: String,
    accent: Color,
    peaks: FloatArray,
    isPlaying: Boolean,
    playProgress: Float,
    isSelectedForMix: Boolean,
    enabled: Boolean,
    onPlayToggle: () -> Unit,
    onSelect: () -> Unit,
    testTagSuffix: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioObsidian)
            .border(
                width = if (isSelectedForMix) 1.5.dp else 1.dp,
                color = if (isSelectedForMix) accent else StudioOutline,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isSelectedForMix) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (enabled) TextPrimary else TextSecondary,
                )
            }
        }

        StaticMiniWaveform(
            peaks = peaks,
            color = if (enabled) accent else StudioOutline,
            progress = playProgress,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onPlayToggle,
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("ab_play_$testTagSuffix"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.copy(alpha = 0.2f),
                    contentColor = accent,
                ),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isPlaying) "توقف" else "پخش", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onSelect,
                enabled = enabled && !isSelectedForMix,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("ab_select_$testTagSuffix"),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelectedForMix) accent else StudioOutline),
            ) {
                Text(
                    text = if (isSelectedForMix) "انتخاب‌شده" else "استفاده در میکس",
                    color = if (isSelectedForMix) accent else TextSecondary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
