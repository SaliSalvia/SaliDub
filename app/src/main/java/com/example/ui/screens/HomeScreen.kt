package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.WavUtils
import com.example.data.CrashRecoveryManifestEntity
import com.example.data.DubProjectEntity
import com.example.ui.components.OfflineBadge
import com.example.ui.components.VideoThumbnailImage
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    projects: List<DubProjectEntity>,
    activeRecovery: CrashRecoveryManifestEntity?,
    isImporting: Boolean,
    onImportVideo: (android.net.Uri) -> Unit,
    onOpenProject: (DubProjectEntity) -> Unit,
    onDeleteProject: (DubProjectEntity) -> Unit,
    onResumeRecovery: (CrashRecoveryManifestEntity) -> Unit,
    onDiscardRecovery: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // Zero-permission Android Photo Picker for selecting videos from gallery
    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onImportVideo(uri)
    }

    var projectPendingDelete by remember { mutableStateOf<DubProjectEntity?>(null) }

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
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(listOf(WaveOriginalTeal, WaveRecordCoral)),
                                    )
                                    .padding(1.5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(StudioObsidian),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = WaveOriginalTeal,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "SalviaDub",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "استودیوی دوبله و صداگذاری",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OfflineBadge()
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("open_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "تنظیمات استودیو",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                        }
                    }
                }

                // Crash Recovery Banner (if an interrupted recording session exists in Room)
                item {
                    AnimatedVisibility(visible = activeRecovery != null) {
                        activeRecovery?.let { rec ->
                            CrashRecoveryBanner(
                                manifest = rec,
                                onResume = { onResumeRecovery(rec) },
                                onDiscard = onDiscardRecovery,
                            )
                        }
                    }
                }

                // Hero Studio Card with Import Video CTA
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .border(1.dp, StudioOutline, RoundedCornerShape(24.dp)),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_studio_hero_1797741725976),
                            contentDescription = "تصویر استودیوی صداگذاری",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(232.dp),
                            contentScale = ContentScale.Crop,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(232.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            StudioObsidian.copy(alpha = 0.25f),
                                            StudioObsidian.copy(alpha = 0.78f),
                                            StudioObsidian.copy(alpha = 0.96f),
                                        ),
                                    ),
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "ترجمه و صداگذاری استودیویی، همین‌جا روی گوشی",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                            )
                            Text(
                                text = "حذف نویز خودکار، زنجیرهٔ ووکال حرفه‌ای، میکس چندلاین و خروجی بی‌افت بدون نیاز به اینترنت.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = {
                                    pickVideoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                    )
                                },
                                enabled = !isImporting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("import_video_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WaveOriginalTeal,
                                    contentColor = StudioObsidian,
                                ),
                            ) {
                                if (isImporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp,
                                        color = StudioObsidian,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("در حال آماده‌سازی ویدیو…", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.VideoCall,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "وارد کردن ویدیو از گالری",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                }

                // Studio Capabilities Pill Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioFeaturePill(
                            icon = Icons.Rounded.AutoFixHigh,
                            label = "حذف نویز و ووکال",
                            accent = WaveOriginalTeal,
                            modifier = Modifier.weight(1f),
                        )
                        StudioFeaturePill(
                            icon = Icons.Rounded.Layers,
                            label = "میکس چندلایه",
                            accent = TrackMusicAmber,
                            modifier = Modifier.weight(1f),
                        )
                        StudioFeaturePill(
                            icon = Icons.Rounded.GraphicEq,
                            label = "مستر -14 LUFS",
                            accent = WaveRecordCoral,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Section Title: Recent Projects
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "پروژه‌های قبلی",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                        )
                        if (projects.isNotEmpty()) {
                            Text(
                                text = "${projects.size} پروژه",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                if (projects.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = StudioSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 34.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(WaveOriginalTeal.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = WaveOriginalTeal,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Text(
                                    text = "هنوز پروژه‌ای نساخته‌اید",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "برای شروع، یک ویدیو از گالری انتخاب کنید تا نوار صوتی آن استخراج شود و ضبط دوبله را آغاز کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(projects, key = { it.id }) { project ->
                        ProjectRowCard(
                            project = project,
                            onClick = { onOpenProject(project) },
                            onDelete = { projectPendingDelete = project },
                        )
                    }
                }
            }
        }
    }

    projectPendingDelete?.let { proj ->
        AlertDialog(
            onDismissRequest = { projectPendingDelete = null },
            containerColor = StudioSurfaceElevated,
            title = { Text("حذف پروژه؟", color = TextPrimary) },
            text = {
                Text(
                    text = "پروژه «${proj.title}» و تمام لاین‌های صوتی ضبط‌شدهٔ آن برای همیشه حذف می‌شوند.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProject(proj)
                        projectPendingDelete = null
                    },
                ) {
                    Text("حذف", color = StudioDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingDelete = null }) {
                    Text("انصراف", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun CrashRecoveryBanner(
    manifest: CrashRecoveryManifestEntity,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("crash_recovery_banner"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF281910),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, TrackMusicAmber.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(TrackMusicAmber.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = TrackMusicAmber,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ضبط قطع‌شده پیدا شد (${manifest.trackName})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TrackMusicAmber,
                    )
                    Text(
                        text = "${manifest.chunkCount} بخش ایمن ذخیره شده. حدود ۲.۵ ثانیهٔ آخر برای اطمینان کنار گذاشته می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("resume_crash_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TrackMusicAmber,
                        contentColor = StudioObsidian,
                    ),
                ) {
                    Text("ادامه از ضبط قطع‌شده", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onDiscard,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("discard_crash_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                ) {
                    Text("حذف", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun StudioFeaturePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurface)
            .border(1.dp, StudioOutline, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProjectRowCard(
    project: DubProjectEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateStr = remember(project.updatedAt) {
        SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(Date(project.updatedAt))
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("project_card_${project.id}"),
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VideoThumbnailImage(
                thumbnailPath = project.thumbnailPath,
                modifier = Modifier.size(width = 86.dp, height = 62.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = WavUtils.formatDurationCompact(project.durationMs),
                        style = StudioMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = WaveOriginalTeal,
                    )
                    if (project.width > 0 && project.height > 0) {
                        Text(
                            text = "${project.width}×${project.height}",
                            style = StudioMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = TextMuted,
                        )
                    }
                    if (!project.hasOriginalAudio) {
                        Text(
                            text = "بدون صدای اصلی",
                            style = MaterialTheme.typography.labelSmall,
                            color = TrackMusicAmber,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (project.lastExportPath != null) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = StudioSuccess,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "خروجی دارد",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioSuccess,
                        )
                    }
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_project_${project.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف پروژه",
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
