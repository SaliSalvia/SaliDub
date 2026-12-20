package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.SalviaDubViewModel
import com.example.ui.StudioScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.SalviaDubTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SalviaDubTheme {
                val vm: SalviaDubViewModel = viewModel()
                val context = LocalContext.current

                val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
                val projects by vm.projects.collectAsStateWithLifecycle()
                val activeRecovery by vm.activeRecovery.collectAsStateWithLifecycle()
                val activeProject by vm.activeProject.collectAsStateWithLifecycle()
                val activeTracks by vm.activeTracks.collectAsStateWithLifecycle()
                val originalWaveform by vm.originalWaveform.collectAsStateWithLifecycle()
                val isImportingVideo by vm.isImportingVideo.collectAsStateWithLifecycle()
                val isExtractingWaveform by vm.isExtractingWaveform.collectAsStateWithLifecycle()
                val recordingState by vm.recordingState.collectAsStateWithLifecycle()
                val processingStatus by vm.processingStatus.collectAsStateWithLifecycle()
                val previewSheetTrack by vm.previewSheetTrack.collectAsStateWithLifecycle()
                val previewState by vm.previewState.collectAsStateWithLifecycle()
                val exportState by vm.exportState.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val modelDownloadState by vm.modelDownloadState.collectAsStateWithLifecycle()

                LaunchedEffect(vm) {
                    vm.toastMessage.collect { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }

                Crossfade(
                    targetState = currentScreen,
                    animationSpec = tween(220),
                    label = "screen_crossfade",
                ) { screen ->
                    when (screen) {
                        is StudioScreen.Home -> {
                            HomeScreen(
                                projects = projects,
                                activeRecovery = activeRecovery,
                                isImporting = isImportingVideo,
                                onImportVideo = { uri -> vm.importVideoFromUri(uri) },
                                onOpenProject = { proj -> vm.navigateTo(StudioScreen.Workspace(proj.id)) },
                                onDeleteProject = { proj -> vm.deleteProject(proj) },
                                onResumeRecovery = { manifest -> vm.resumeCrashRecovery(manifest) },
                                onDiscardRecovery = { vm.discardCrashRecovery() },
                                onOpenSettings = { vm.navigateTo(StudioScreen.Settings) },
                            )
                        }

                        is StudioScreen.Workspace -> {
                            WorkspaceScreen(
                                project = activeProject,
                                tracks = activeTracks,
                                originalWaveform = originalWaveform,
                                isExtractingWaveform = isExtractingWaveform,
                                recordingState = recordingState,
                                processingStatus = processingStatus,
                                previewSheetTrack = previewSheetTrack,
                                previewState = previewState,
                                settings = settings,
                                onBack = { vm.navigateBack() },
                                onRenameProject = { title -> vm.renameProject(title) },
                                onStartRecording = { pos -> vm.startMicrophoneRecording(pos) },
                                onTogglePauseRecording = { vm.togglePauseRecording() },
                                onStopRecording = { vm.stopAndProcessRecording() },
                                onImportAudioTrack = { uri -> vm.importAudioTrack(uri) },
                                onVolumeChange = { track, vol -> vm.updateTrackVolume(track, vol) },
                                onToggleMute = { track -> vm.toggleTrackMute(track) },
                                onRenameTrack = { track, name -> vm.renameTrack(track, name) },
                                onDeleteTrack = { track -> vm.deleteTrack(track) },
                                onOpenPreviewSheet = { track -> vm.openTrackPreview(track) },
                                onClosePreviewSheet = { vm.closeTrackPreview() },
                                onTogglePreviewAudio = { path, vol -> vm.previewPlayer.togglePlay(path, vol) },
                                onSelectVersion = { track, useProc -> vm.toggleTrackUseProcessed(track, useProc) },
                                onToggleDsp = { track, ng, vc -> vm.updateTrackDspToggles(track, ng, vc) },
                                onReprocessTrack = { track -> vm.processMicrophoneTrack(track) },
                                onOpenExport = {
                                    activeProject?.let { vm.navigateTo(StudioScreen.Export(it.id)) }
                                },
                                onOpenSettings = { vm.navigateTo(StudioScreen.Settings) },
                            )
                        }

                        is StudioScreen.Export -> {
                            ExportScreen(
                                project = activeProject,
                                tracks = activeTracks,
                                settings = settings,
                                exportState = exportState,
                                onBack = { vm.navigateBack() },
                                onStartExport = { vm.startExport() },
                                onSaveToDevice = { vm.saveExportedVideoToGallery() },
                                onCreateShareIntent = { vm.createShareIntent() },
                            )
                        }

                        is StudioScreen.Settings -> {
                            SettingsScreen(
                                settings = settings,
                                downloadState = modelDownloadState,
                                onBack = { vm.navigateBack() },
                                onUpdateSettings = { transform -> vm.preferences.update(transform) },
                                onDownloadModel = { vm.downloadDeepFilterModel() },
                                onCancelDownload = { vm.cancelModelDownload() },
                                onRemoveModel = { vm.removeDeepFilterModel() },
                                onClearCache = { vm.clearTemporaryCache() },
                            )
                        }
                    }
                }
            }
        }
    }
}
