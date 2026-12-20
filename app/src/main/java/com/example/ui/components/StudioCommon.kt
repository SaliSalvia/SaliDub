package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.WavUtils
import com.example.data.AudioTrackEntity
import com.example.data.TrackType
import com.example.ui.theme.StudioDanger
import com.example.ui.theme.StudioMonoStyle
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun OfflineBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(StudioSuccess.copy(alpha = 0.14f))
            .border(1.dp, StudioSuccess.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = StudioSuccess,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = "۱۰۰٪ آفلاین",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = StudioSuccess,
        )
    }
}

@Composable
fun VideoThumbnailImage(
    thumbnailPath: String?,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, thumbnailPath) {
        value = withContext(Dispatchers.IO) {
            if (thumbnailPath.isNullOrBlank()) null
            else runCatching {
                val f = File(thumbnailPath)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "تصویر پیش‌نمایش ویدیو",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
fun AudioTrackCard(
    track: AudioTrackEntity,
    isProcessingThis: Boolean,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onRename: (String) -> Unit,
    onOpenPreview: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMic = track.type == TrackType.MICROPHONE
    val accent = if (isMic) WaveRecordCoral else TrackMusicAmber
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var sliderVal by remember(track.id, track.volumePercent) { mutableFloatStateOf(track.volumePercent.toFloat()) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("track_card_${track.id}"),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (track.isMuted) StudioOutline.copy(alpha = 0.45f) else accent.copy(alpha = 0.28f),
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isMic) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (track.isMuted) TextMuted else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (isMic) "میکروفون" else "فایل صوتی",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                        Text(
                            text = "• ${WavUtils.formatDurationCompact(track.durationMs)}",
                            style = StudioMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = TextSecondary,
                        )
                        if (track.startOffsetMs > 0L) {
                            Text(
                                text = "شروع ${WavUtils.formatDurationCompact(track.startOffsetMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { showRenameDialog = true },
                    modifier = Modifier.testTag("rename_track_${track.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "تغییر نام لاین",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier.testTag("mute_track_${track.id}"),
                ) {
                    Icon(
                        imageVector = if (track.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (track.isMuted) "فعال کردن صدا" else "بی‌صدا کردن لاین",
                        tint = if (track.isMuted) StudioDanger else accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.testTag("delete_track_${track.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف لاین",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Independent 0-150% Volume Slider
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "ولوم",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    onValueChangeFinished = { onVolumeChange(sliderVal.toInt()) },
                    valueRange = 0f..150f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("volume_slider_${track.id}"),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = StudioOutline,
                    ),
                )
                Text(
                    text = "${sliderVal.toInt()}%",
                    style = StudioMonoStyle,
                    color = if (sliderVal > 100f) TrackMusicAmber else TextPrimary,
                    modifier = Modifier.width(44.dp),
                )
            }

            // Mic-specific studio processing & A/B preview chip row
            if (isMic) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (track.isProcessed) StudioSuccess.copy(alpha = 0.14f)
                                else WaveOriginalTeal.copy(alpha = 0.14f),
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = if (track.isProcessed) StudioSuccess else WaveOriginalTeal,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = when {
                                isProcessingThis -> "در حال پردازش…"
                                track.isProcessed && track.useProcessedAudio -> "استودیویی فعال"
                                track.isProcessed -> "نسخهٔ خام انتخاب‌شده"
                                else -> "پردازش‌نشده"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (track.isProcessed) StudioSuccess else WaveOriginalTeal,
                        )
                    }

                    TextButton(
                        onClick = onOpenPreview,
                        modifier = Modifier.testTag("preview_ab_button_${track.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = WaveOriginalTeal,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "پیش‌نمایش قبل/بعد",
                            style = MaterialTheme.typography.labelMedium,
                            color = WaveOriginalTeal,
                        )
                    }
                }
            } else {
                Text(
                    text = "بدون زنجیرهٔ ووکال — فقط تنظیم گین و ولوم اعمال می‌شود.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }

    if (showRenameDialog) {
        var text by remember(track.name) { mutableStateOf(track.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = StudioSurfaceElevated,
            title = { Text("تغییر نام لاین", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("نام یا برچسب لاین") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(text)
                        showRenameDialog = false
                    },
                ) {
                    Text("ذخیره", color = WaveOriginalTeal)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = StudioSurfaceElevated,
            title = { Text("حذف لاین صوتی؟", color = TextPrimary) },
            text = {
                Text(
                    text = "آیا مطمئن هستید که می‌خواهید لاین «${track.name}» حذف شود؟",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                ) {
                    Text("حذف", color = StudioDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            },
        )
    }
}
