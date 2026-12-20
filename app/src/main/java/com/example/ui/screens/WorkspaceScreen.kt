package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.provider.Settings
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.audio.AudioPreviewState
import com.example.audio.RecordingState
import com.example.data.AudioTrackEntity
import com.example.data.DubProjectEntity
import com.example.data.StudioSettings
import com.example.ui.ProcessingStatus
import com.example.ui.components.AlignedLiveWaveformPanel
import com.example.ui.components.AudioTrackCard
import com.example.ui.components.InteractiveWaveformBar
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
import kotlinx.coroutines.delay

@Composable
fun WorkspaceScreen(
    project: DubProjectEntity?,
    tracks: List<AudioTrackEntity>,
    originalWaveform: FloatArray,
    isExtractingWaveform: Boolean,
    recordingState: RecordingState,
    processingStatus: ProcessingStatus,
    previewSheetTrack: AudioTrackEntity?,
    previewState: AudioPreviewState,
    settings: StudioSettings,
    onBack: () -> Unit,
    onRenameProject: (String) -> Unit,
    onStartRecording: (videoPosMs: Long) -> Unit,
    onTogglePauseRecording: () -> Boolean,
    onStopRecording: () -> Unit,
    onImportAudioTrack: (Uri) -> Unit,
    onVolumeChange: (AudioTrackEntity, Int) -> Unit,
    onToggleMute: (AudioTrackEntity) -> Unit,
    onRenameTrack: (AudioTrackEntity, String) -> Unit,
    onDeleteTrack: (AudioTrackEntity) -> Unit,
    onOpenPreviewSheet: (AudioTrackEntity) -> Unit,
    onClosePreviewSheet: () -> Unit,
    onTogglePreviewAudio: (String, Int) -> Unit,
    onSelectVersion: (AudioTrackEntity, Boolean) -> Unit,
    onToggleDsp: (AudioTrackEntity, Boolean, Boolean) -> Unit,
    onReprocessTrack: (AudioTrackEntity) -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val activity = context as? Activity
    if (settings.keepScreenOn && activity != null) {
        DisposableEffect(recordingState.isRecording) {
            if (recordingState.isRecording) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember { mutableStateOf<Surface?>(null) }
    var isVideoPrepared by remember { mutableStateOf(false) }
    var isVideoPlaying by remember { mutableStateOf(false) }
    var videoPositionMs by remember { mutableLongStateOf(0L) }
    var videoDurationMs by remember(project?.durationMs) { mutableLongStateOf(project?.durationMs ?: 1000L) }
    var isLoopEnabled by remember { mutableStateOf(false) }
    var loopStartFrac by remember { mutableFloatStateOf(0f) }
    var loopEndFrac by remember { mutableFloatStateOf(1f) }
    var showRenameProject by remember { mutableStateOf(false) }
    var showMicPermissionRationale by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val mp = mediaPlayer
            if (mp != null && isVideoPrepared) {
                runCatching {
                    mp.setVolume(0f, 0f)
                    if (!mp.isPlaying) {
                        mp.start()
                        isVideoPlaying = true
                    }
                }
            }
            onStartRecording(videoPositionMs)
        } else {
            showMicPermissionRationale = true
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportAudioTrack(uri)
    }

    fun triggerRecordOrStop() {
        if (recordingState.isRecording) {
            onStopRecording()
            mediaPlayer?.let { mp ->
                runCatching {
                    if (mp.isPlaying) mp.pause()
                    mp.setVolume(1f, 1f)
                }
                isVideoPlaying = false
            }
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                val mp = mediaPlayer
                if (mp != null && isVideoPrepared) {
                    runCatching {
                        // Mute video audio while continuing visual playback for lip-sync
                        mp.setVolume(0f, 0f)
                        if (!mp.isPlaying) {
                            mp.start()
                            isVideoPlaying = true
                        }
                    }
                }
                onStartRecording(videoPositionMs)
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Keep video playback muted during recording and restore volume afterwards
    LaunchedEffect(recordingState.isRecording, mediaPlayer, isVideoPrepared) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isVideoPrepared) return@LaunchedEffect
        runCatching {
            if (recordingState.isRecording) {
                mp.setVolume(0f, 0f)
                if (!recordingState.isPaused && !mp.isPlaying) {
                    mp.start()
                    isVideoPlaying = true
                }
            } else {
                mp.setVolume(1f, 1f)
            }
        }
    }

    // Poll video playhead position smoothly for synced waveform playhead & loop
    LaunchedEffect(mediaPlayer, isVideoPrepared, isVideoPlaying, isLoopEnabled, loopStartFrac, loopEndFrac) {
        while (true) {
            val mp = mediaPlayer
            if (mp != null && isVideoPrepared) {
                runCatching {
                    val pos = mp.currentPosition.toLong()
                    videoPositionMs = pos
                    val dur = mp.duration.toLong().coerceAtLeast(1L)
                    if (videoDurationMs <= 1000L && dur > 1000L) videoDurationMs = dur
                    isVideoPlaying = mp.isPlaying
                    if (isLoopEnabled && mp.isPlaying && dur > 0L) {
                        val endMs = (loopEndFrac * dur).toLong()
                        if (pos >= endMs - 120L) {
                            mp.seekTo((loopStartFrac * dur).toInt())
                        }
                    }
                }
            }
            delay(50L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
            runCatching { activeSurface?.release() }
            activeSurface = null
        }
    }

    val safeDuration = videoDurationMs.coerceAtLeast(1L)
    val progressFrac = (videoPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            StudioTransportBar(
                isRecording = recordingState.isRecording,
                isPaused = recordingState.isPaused,
                isVideoPlaying = isVideoPlaying,
                isLoopEnabled = isLoopEnabled,
                onTogglePlay = {
                    val mp = mediaPlayer ?: return@StudioTransportBar
                    if (!isVideoPrepared) return@StudioTransportBar
                    runCatching {
                        if (mp.isPlaying) {
                            mp.pause()
                            isVideoPlaying = false
                        } else {
                            mp.start()
                            isVideoPlaying = true
                        }
                    }
                },
                onToggleLoop = {
                    isLoopEnabled = !isLoopEnabled
                    mediaPlayer?.let { runCatching { it.isLooping = isLoopEnabled } }
                },
                onRecordOrStop = { triggerRecordOrStop() },
                onPauseResumeRecord = {
                    val paused = onTogglePauseRecording()
                    val mp = mediaPlayer
                    if (mp != null && isVideoPrepared) {
                        runCatching {
                            if (paused) {
                                mp.pause()
                                isVideoPlaying = false
                            } else {
                                mp.setVolume(0f, 0f)
                                mp.start()
                                isVideoPlaying = true
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(StudioObsidian),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (project == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("در حال بارگذاری پروژه…", color = TextSecondary)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .statusBarsPadding(),
                ) {
                    // Fixed Studio Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("workspace_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "بازگشت",
                                tint = TextPrimary,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showRenameProject = true }
                                .padding(horizontal = 4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = project.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(Icons.Rounded.Edit, null, tint = TextMuted, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = "${tracks.size} لاین • ${if (project.hasOriginalAudio) "دارای صدای اصلی" else "ویدیوی بی‌صدا"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("workspace_settings_button"),
                        ) {
                            Icon(Icons.Rounded.Settings, "تنظیمات", tint = TextSecondary)
                        }
                        Button(
                            onClick = onOpenExport,
                            enabled = !recordingState.isRecording,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .height(44.dp)
                                .padding(end = 6.dp)
                                .testTag("open_export_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaveOriginalTeal,
                                contentColor = StudioObsidian,
                            ),
                        ) {
                            Icon(Icons.Rounded.MovieCreation, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("خروجی", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    // Pinned Video Preview (TextureView for smooth rounded corners & zero scroll glitches on MIUI / Redmi Note 9S)
                    val videoAspect = if (project.width > 0 && project.height > 0) {
                        (project.width.toFloat() / project.height.toFloat()).coerceIn(1.35f, 1.9f)
                    } else {
                        16f / 9f
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .aspectRatio(videoAspect)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                            .border(
                                width = if (recordingState.isRecording) 2.dp else 1.dp,
                                color = if (recordingState.isRecording) WaveRecordCoral else StudioOutline,
                                shape = RoundedCornerShape(18.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                TextureView(ctx).apply {
                                    isOpaque = true
                                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                            runCatching {
                                                val s = Surface(st)
                                                activeSurface = s
                                                val mp = MediaPlayer().apply {
                                                    setDataSource(project.localVideoPath)
                                                    setSurface(s)
                                                    isLooping = isLoopEnabled
                                                    setOnErrorListener { _, _, _ ->
                                                        isVideoPrepared = false
                                                        isVideoPlaying = false
                                                        true
                                                    }
                                                    setOnPreparedListener { ready ->
                                                        isVideoPrepared = true
                                                        videoDurationMs = ready.duration.toLong().coerceAtLeast(1L)
                                                        if (videoPositionMs > 0L) {
                                                            ready.seekTo(videoPositionMs.toInt())
                                                        }
                                                        if (recordingState.isRecording) {
                                                            ready.setVolume(0f, 0f)
                                                        }
                                                    }
                                                    setOnCompletionListener {
                                                        isVideoPlaying = false
                                                    }
                                                    prepareAsync()
                                                }
                                                mediaPlayer = mp
                                            }
                                        }

                                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}

                                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                            runCatching {
                                                mediaPlayer?.stop()
                                                mediaPlayer?.release()
                                            }
                                            mediaPlayer = null
                                            runCatching { activeSurface?.release() }
                                            activeSurface = null
                                            isVideoPrepared = false
                                            isVideoPlaying = false
                                            return true
                                        }

                                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                                    }
                                }
                            },
                        )

                        if (recordingState.isRecording) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(StudioObsidian.copy(alpha = 0.85f))
                                    .border(1.dp, WaveRecordCoral.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeOff, null, tint = WaveRecordCoral, modifier = Modifier.size(14.dp))
                                Text("صدای ویدیو قطع است (لب‌خوانی)", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(StudioObsidian.copy(alpha = 0.72f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = WaveOriginalTeal, modifier = Modifier.size(13.dp))
                                Text("بازبینی", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Pinned Dual Waveform Panel
                    Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                        AnimatedContent(targetState = recordingState.isRecording, label = "waveform_mode") { isRec ->
                            if (isRec) {
                                AlignedLiveWaveformPanel(
                                    originalPeaks = originalWaveform,
                                    videoProgress = progressFrac,
                                    liveBars = recordingState.liveWaveform,
                                    elapsedMs = recordingState.elapsedMs,
                                    isPaused = recordingState.isPaused,
                                    chunkCount = recordingState.chunkCount,
                                    checkpointLabel = recordingState.lastCheckpointLabel,
                                )
                            } else {
                                InteractiveWaveformBar(
                                    peaks = originalWaveform,
                                    progress = progressFrac,
                                    durationMs = safeDuration,
                                    isLoopEnabled = isLoopEnabled,
                                    loopStartFraction = loopStartFrac,
                                    loopEndFraction = loopEndFrac,
                                    hasOriginalAudio = project.hasOriginalAudio,
                                    isExtracting = isExtractingWaveform,
                                    onSeekFraction = { frac ->
                                        val targetMs = (frac * safeDuration).toLong()
                                        videoPositionMs = targetMs
                                        mediaPlayer?.let { mp ->
                                            if (isVideoPrepared) runCatching { mp.seekTo(targetMs.toInt()) }
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Scrollable Multi-Track Mixer List
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (processingStatus.isActive) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = StudioSurfaceElevated,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, WaveOriginalTeal.copy(alpha = 0.45f)),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = processingStatus.stageLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                        )
                                        LinearProgressIndicator(
                                            progress = { processingStatus.progress },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                            color = WaveOriginalTeal,
                                            trackColor = StudioOutline,
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Layers, null, tint = TrackMusicAmber, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "لاین‌های صوتی (${tracks.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                    enabled = !recordingState.isRecording,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(48.dp).testTag("import_audio_track_button"),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, TrackMusicAmber.copy(alpha = 0.5f)),
                                ) {
                                    Icon(Icons.Rounded.AudioFile, null, tint = TrackMusicAmber, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("ایمپورت صدا", style = MaterialTheme.typography.labelSmall, color = TrackMusicAmber)
                                }
                            }
                        }

                        if (tracks.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = StudioSurface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.Mic, null, tint = WaveRecordCoral, modifier = Modifier.size(28.dp))
                                        Text("آمادهٔ اولین ضبط!", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            text = "دکمهٔ قرمز ضبط پایین صفحه را بزنید تا تصویر بدون صدا پخش شود و ترجمه/گویندگی شما هم‌زمان ضبط شود.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else {
                            items(tracks, key = { it.id }) { track ->
                                AudioTrackCard(
                                    track = track,
                                    isProcessingThis = processingStatus.isActive && processingStatus.trackId == track.id,
                                    onVolumeChange = { vol -> onVolumeChange(track, vol) },
                                    onToggleMute = { onToggleMute(track) },
                                    onRename = { name -> onRenameTrack(track, name) },
                                    onOpenPreview = { onOpenPreviewSheet(track) },
                                    onDelete = { onDeleteTrack(track) },
                                )
                            }
                        }

                        item { Spacer(Modifier.height(10.dp)) }
                    }
                }
            }
        }
    }

    previewSheetTrack?.let { track ->
        ProcessingPreviewSheet(
            track = track,
            processingStatus = processingStatus,
            previewState = previewState,
            deepFilterActive = settings.deepFilterEnabled && settings.deepFilterInstalled,
            onTogglePreviewAudio = onTogglePreviewAudio,
            onSelectVersion = { useProc -> onSelectVersion(track, useProc) },
            onToggleDsp = { ng, vc -> onToggleDsp(track, ng, vc) },
            onReprocess = { onReprocessTrack(track) },
            onDismiss = onClosePreviewSheet,
        )
    }

    if (showRenameProject && project != null) {
        var title by remember(project.title) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = { showRenameProject = false },
            containerColor = StudioSurfaceElevated,
            title = { Text("تغییر نام پروژه", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("نام پروژه") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameProject(title)
                        showRenameProject = false
                    },
                ) {
                    Text("ذخیره", color = WaveOriginalTeal)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameProject = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            },
        )
    }

    if (showMicPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showMicPermissionRationale = false },
            containerColor = StudioSurfaceElevated,
            title = { Text("دسترسی میکروفون لازم است", color = TextPrimary) },
            text = {
                Text(
                    "برای ضبط گویندگی و صداگذاری روی ویدیو، لطفاً مجوز استفاده از میکروفون را تأیید کنید یا از تنظیمات برنامه آن را فعال نمایید.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMicPermissionRationale = false
                        runCatching {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        }.onFailure {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                ) {
                    Text("تنظیمات برنامه", color = WaveOriginalTeal)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showMicPermissionRationale = false
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) {
                    Text("تلاش مجدد", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun StudioTransportBar(
    isRecording: Boolean,
    isPaused: Boolean,
    isVideoPlaying: Boolean,
    isLoopEnabled: Boolean,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onRecordOrStop: () -> Unit,
    onPauseResumeRecord: () -> Unit,
) {
    Surface(
        color = StudioSurface,
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = StudioOutline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (isRecording) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onPauseResumeRecord,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isPaused) StudioSuccess.copy(alpha = 0.2f) else StudioSurfaceElevated)
                            .testTag("pause_resume_record_button"),
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "ادامه ضبط" else "توقف موقت ضبط",
                            tint = if (isPaused) StudioSuccess else TrackMusicAmber,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = if (isPaused) "ادامه" else "مکث",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(StudioSurfaceElevated)
                            .testTag("play_pause_video_button"),
                    ) {
                        Icon(
                            imageVector = if (isVideoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isVideoPlaying) "توقف پخش" else "پخش ویدیو",
                            tint = WaveOriginalTeal,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = if (isVideoPlaying) "توقف" else "پخش",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(if (isRecording) WaveRecordCoral.copy(alpha = 0.22f) else WaveRecordCoral.copy(alpha = 0.16f))
                    .border(2.5.dp, WaveRecordCoral, CircleShape)
                    .clickable(onClick = onRecordOrStop)
                    .testTag("record_stop_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isRecording) 26.dp else 46.dp)
                        .clip(if (isRecording) RoundedCornerShape(7.dp) else CircleShape)
                        .background(WaveRecordCoral),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!isRecording) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "شروع ضبط صدا",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onToggleLoop,
                    enabled = !isRecording,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isLoopEnabled) WaveOriginalTeal.copy(alpha = 0.2f) else StudioSurfaceElevated)
                        .testTag("loop_toggle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "تکرار ویدیو",
                        tint = if (isLoopEnabled) WaveOriginalTeal else TextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = "تکرار",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLoopEnabled) WaveOriginalTeal else TextSecondary,
                )
            }
        }
    }
}
