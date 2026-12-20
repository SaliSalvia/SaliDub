package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.WavUtils
import com.example.ui.theme.StudioMonoStyle
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaveOriginalTeal
import com.example.ui.theme.WaveRecordCoral

@Composable
fun InteractiveWaveformBar(
    peaks: FloatArray,
    progress: Float,
    durationMs: Long,
    isLoopEnabled: Boolean,
    loopStartFraction: Float,
    loopEndFraction: Float,
    hasOriginalAudio: Boolean,
    isExtracting: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeProgress = progress.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(WaveOriginalTeal),
                )
                Text(
                    text = "امواج صوتی اصلی ویدیو",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                )
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) {
                Text(
                    text = WavUtils.formatDurationMs((safeProgress * durationMs).toLong()) +
                        " / " + WavUtils.formatDurationCompact(durationMs),
                    style = StudioMonoStyle,
                    color = WaveOriginalTeal,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioObsidian)
                .testTag("original_waveform_scrubber")
                .pointerInput(peaks.size) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                }
                .pointerInput(peaks.size) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                isExtracting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = WaveOriginalTeal,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "در حال استخراج نوار صوتی اصلی…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                !hasOriginalAudio || peaks.isEmpty() -> {
                    Text(
                        text = if (!hasOriginalAudio) "این ویدیو صدای اصلی ندارد — آمادهٔ صداگذاری" else "نوار صوتی خالی",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                else -> {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)) {
                        val w = size.width
                        val h = size.height
                        val centerY = h / 2f

                        // Center baseline
                        drawLine(
                            color = StudioOutline.copy(alpha = 0.6f),
                            start = Offset(0f, centerY),
                            end = Offset(w, centerY),
                            strokeWidth = 1.dp.toPx(),
                        )

                        // Loop range shade
                        if (isLoopEnabled && loopEndFraction > loopStartFraction) {
                            val lx = loopStartFraction * w
                            val lw = (loopEndFraction - loopStartFraction) * w
                            drawRect(
                                color = WaveOriginalTeal.copy(alpha = 0.14f),
                                topLeft = Offset(lx, 0f),
                                size = Size(lw, h),
                            )
                        }

                        val barCount = peaks.size
                        val slot = w / barCount.coerceAtLeast(1)
                        val barW = (slot * 0.62f).coerceAtLeast(1.8f)

                        for (i in 0 until barCount) {
                            val frac = i.toFloat() / barCount.toFloat()
                            val x = i * slot
                            val barH = (peaks[i].coerceIn(0.05f, 1f) * h * 0.88f)
                            val color = if (frac <= safeProgress) {
                                WaveOriginalTeal
                            } else {
                                WaveOriginalTeal.copy(alpha = 0.32f)
                            }
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(x, centerY - barH / 2f),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                            )
                        }

                        // Playhead cursor
                        val px = safeProgress * w
                        drawLine(
                            color = Color.White,
                            start = Offset(px, 0f),
                            end = Offset(px, h),
                            strokeWidth = 2.dp.toPx(),
                        )
                        drawCircle(
                            color = WaveOriginalTeal,
                            radius = 4.dp.toPx(),
                            center = Offset(px, 4.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dual-waveform synchronized recording view:
 * - Top track (Teal): Scrolling original video audio centered at current playhead
 * - Bottom track (Coral): Live microphone waveform growing in real time right underneath
 */
@Composable
fun AlignedLiveWaveformPanel(
    originalPeaks: FloatArray,
    videoProgress: Float,
    liveBars: List<Float>,
    elapsedMs: Long,
    isPaused: Boolean,
    chunkCount: Int,
    checkpointLabel: String,
    modifier: Modifier = Modifier,
) {
    val pulse by rememberInfiniteTransition(label = "rec_pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "rec_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1F1219), StudioSurface),
                ),
            )
            .border(
                width = 1.5.dp,
                color = if (isPaused) StudioOutline else WaveRecordCoral.copy(alpha = 0.65f),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header: live timer + crash recovery checkpoint pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isPaused) Color(0xFFFBBF24) else WaveRecordCoral.copy(alpha = pulse)),
                )
                Text(
                    text = if (isPaused) "ضبط متوقف موقت" else "در حال ضبط…",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isPaused) Color(0xFFFBBF24) else WaveRecordCoral,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (chunkCount > 0 || checkpointLabel.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(StudioSuccess.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            tint = StudioSuccess,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = checkpointLabel.ifBlank { "ذخیره #$chunkCount" },
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioSuccess,
                        )
                    }
                }
                Text(
                    text = WavUtils.formatDurationMs(elapsedMs),
                    style = StudioMonoStyle.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                )
            }
        }

        // Top aligned track: Scrolling Original Video Reference Waveform (Teal)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioObsidian),
        ) {
            Text(
                text = "مرجع تصویر (بی‌صدا)",
                style = MaterialTheme.typography.labelSmall,
                color = WaveOriginalTeal.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Canvas(modifier = Modifier.fillMaxSize().padding(top = 14.dp, bottom = 4.dp)) {
                val w = size.width
                val h = size.height
                val centerX = w * 0.5f
                val centerY = h / 2f
                val total = originalPeaks.size
                if (total > 0) {
                    val currentIdx = (videoProgress.coerceIn(0f, 1f) * total).toInt()
                    val windowBars = 56
                    val slot = w / windowBars
                    val barW = (slot * 0.58f).coerceAtLeast(2f)
                    for (offsetIdx in -windowBars / 2..windowBars / 2) {
                        val peakIdx = currentIdx + offsetIdx
                        if (peakIdx !in 0 until total) continue
                        val x = centerX + offsetIdx * slot
                        val barH = originalPeaks[peakIdx].coerceIn(0.05f, 1f) * h * 0.9f
                        val c = if (offsetIdx <= 0) WaveOriginalTeal else WaveOriginalTeal.copy(alpha = 0.38f)
                        drawRoundRect(
                            color = c,
                            topLeft = Offset(x - barW / 2f, centerY - barH / 2f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )
                    }
                }
                // Aligned playhead
                drawLine(Color.White.copy(alpha = 0.8f), Offset(centerX, 0f), Offset(centerX, h), 1.5.dp.toPx())
            }
        }

        // Bottom aligned track: Live Microphone Waveform (Coral)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioObsidian),
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = WaveRecordCoral,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "صدای زنده میکروفون",
                    style = MaterialTheme.typography.labelSmall,
                    color = WaveRecordCoral,
                )
            }
            Canvas(modifier = Modifier.fillMaxSize().padding(top = 14.dp, bottom = 4.dp)) {
                val w = size.width
                val h = size.height
                val centerX = w * 0.5f
                val centerY = h / 2f
                val visible = liveBars.takeLast(48)
                val slot = (w * 0.5f) / 48f
                val barW = (slot * 0.62f).coerceAtLeast(2f)

                visible.forEachIndexed { idx, amp ->
                    val reverseIdx = visible.size - 1 - idx
                    val x = centerX - reverseIdx * slot
                    if (x >= 0f) {
                        val barH = (amp.coerceIn(0.05f, 1f) * h * 0.92f)
                        drawRoundRect(
                            color = if (isPaused) WaveRecordCoral.copy(alpha = 0.4f) else WaveRecordCoral,
                            topLeft = Offset(x - barW / 2f, centerY - barH / 2f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )
                    }
                }
                drawLine(WaveRecordCoral, Offset(centerX, 0f), Offset(centerX, h), 2.dp.toPx())
            }
        }
    }
}

@Composable
fun StaticMiniWaveform(
    peaks: FloatArray,
    color: Color,
    progress: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurfaceElevated)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (peaks.isEmpty()) {
            Spacer(Modifier.width(1.dp))
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h / 2f
                val slot = w / peaks.size.coerceAtLeast(1)
                val barW = (slot * 0.58f).coerceAtLeast(1.5f)
                peaks.forEachIndexed { i, p ->
                    val frac = i.toFloat() / peaks.size.toFloat()
                    val bh = (p.coerceIn(0.05f, 1f) * h * 0.9f)
                    val c = if (progress > 0f && frac <= progress) color else color.copy(alpha = 0.65f)
                    drawRoundRect(
                        color = c,
                        topLeft = Offset(i * slot, cy - bh / 2f),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
        }
    }
}
