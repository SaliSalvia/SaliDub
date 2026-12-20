package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioMixerAndMaster
import com.example.audio.AudioPreviewPlayer
import com.example.audio.ChunkedAudioRecorder
import com.example.audio.MasteringReport
import com.example.audio.StudioDspProcessor
import com.example.audio.VideoAudioMuxer
import com.example.audio.VideoInspector
import com.example.audio.WavUtils
import com.example.audio.WaveformExtractor
import com.example.data.AppDatabase
import com.example.data.AudioTrackEntity
import com.example.data.CrashRecoveryManifestEntity
import com.example.data.DubProjectEntity
import com.example.data.SalviaDubRepository
import com.example.data.StudioPreferences
import com.example.data.StudioSettings
import com.example.data.TrackType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface StudioScreen {
    data object Home : StudioScreen
    data class Workspace(val projectId: Long) : StudioScreen
    data class Export(val projectId: Long) : StudioScreen
    data object Settings : StudioScreen
}

data class ProcessingStatus(
    val isActive: Boolean = false,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val trackId: Long? = null,
)

data class ExportUiState(
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val outputMp4Path: String? = null,
    val report: MasteringReport? = null,
    val savedUri: Uri? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SalviaDubViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val db = AppDatabase.getInstance(context)
    val repository = SalviaDubRepository(db.dao())
    val preferences = StudioPreferences(context)

    val settings: StateFlow<StudioSettings> = preferences.settings
    val projects: StateFlow<List<DubProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activeRecovery: StateFlow<CrashRecoveryManifestEntity?> = repository.activeRecovery
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _backStack = MutableStateFlow<List<StudioScreen>>(listOf(StudioScreen.Home))
    val currentScreen: StateFlow<StudioScreen> = _backStack
        .map { it.lastOrNull() ?: StudioScreen.Home }
        .stateIn(viewModelScope, SharingStarted.Eagerly, StudioScreen.Home)

    private val _activeProjectId = MutableStateFlow<Long?>(null)
    val activeProject: StateFlow<DubProjectEntity?> = _activeProjectId
        .flatMapLatest { id -> if (id != null) repository.observeProject(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeTracks: StateFlow<List<AudioTrackEntity>> = _activeProjectId
        .flatMapLatest { id -> if (id != null) repository.observeTracks(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _originalWaveform = MutableStateFlow(FloatArray(0))
    val originalWaveform: StateFlow<FloatArray> = _originalWaveform.asStateFlow()

    private val _isImportingVideo = MutableStateFlow(false)
    val isImportingVideo: StateFlow<Boolean> = _isImportingVideo.asStateFlow()

    private val _isExtractingWaveform = MutableStateFlow(false)
    val isExtractingWaveform: StateFlow<Boolean> = _isExtractingWaveform.asStateFlow()

    private val _processingStatus = MutableStateFlow(ProcessingStatus())
    val processingStatus: StateFlow<ProcessingStatus> = _processingStatus.asStateFlow()

    private val _exportState = MutableStateFlow(ExportUiState())
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _previewSheetTrack = MutableStateFlow<AudioTrackEntity?>(null)
    val previewSheetTrack: StateFlow<AudioTrackEntity?> = _previewSheetTrack.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val recorder = ChunkedAudioRecorder(
        scope = viewModelScope,
        onCheckpoint = { manifest -> repository.upsertRecovery(manifest) },
    )
    val recordingState = recorder.state

    val previewPlayer = AudioPreviewPlayer(viewModelScope)
    val previewState = previewPlayer.state

    private var activeRecordProjectId: Long = 0L
    private var activeRecordTrackId: Long = 0L
    private var activeRecordTrackName: String = ""
    private var activeRecordStartOffsetMs: Long = 0L
    private var activeRecordPcmFile: File? = null
    private var isFinalizingRecording: Boolean = false
    private var waveformExtractJob: Job? = null

    fun navigateTo(screen: StudioScreen) {
        previewPlayer.stop()
        if (screen is StudioScreen.Workspace) {
            openProjectInternal(screen.projectId)
        }
        if (screen is StudioScreen.Export) {
            _exportState.value = ExportUiState()
        }
        val stack = _backStack.value
        if (stack.lastOrNull() == screen) return
        _backStack.value = stack + screen
    }

    fun navigateBack(): Boolean {
        previewPlayer.stop()
        if (recordingState.value.isRecording) {
            _toastMessage.tryEmit("ابتدا ضبط در حال انجام را متوقف کنید.")
            return true
        }
        val stack = _backStack.value
        return if (stack.size > 1) {
            val next = stack.dropLast(1)
            _backStack.value = next
            when (val top = next.last()) {
                is StudioScreen.Workspace -> openProjectInternal(top.projectId)
                is StudioScreen.Home -> _activeProjectId.value = null
                else -> Unit
            }
            true
        } else {
            false
        }
    }

    fun importVideoFromUri(uri: Uri) {
        if (_isImportingVideo.value) return
        viewModelScope.launch {
            _isImportingVideo.value = true
            try {
                val info = VideoInspector.importAndInspectVideo(context, uri)
                val project = DubProjectEntity(
                    title = info.title,
                    videoUriString = uri.toString(),
                    localVideoPath = info.localVideoPath,
                    durationMs = info.durationMs,
                    width = info.width,
                    height = info.height,
                    hasOriginalAudio = info.hasOriginalAudio,
                    originalWaveformPath = null,
                    thumbnailPath = info.thumbnailPath,
                    targetLufs = settings.value.targetLufs,
                    truePeakDb = settings.value.truePeakDb,
                )
                val id = repository.insertProject(project)
                navigateTo(StudioScreen.Workspace(id))
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _toastMessage.tryEmit("خطا در وارد کردن ویدیو: ${t.localizedMessage ?: "نامشخص"}")
            } finally {
                _isImportingVideo.value = false
            }
        }
    }

    private fun openProjectInternal(projectId: Long) {
        waveformExtractJob?.cancel()
        _activeProjectId.value = projectId
        waveformExtractJob = viewModelScope.launch {
            val project = repository.getProject(projectId) ?: return@launch
            if (!File(project.localVideoPath).exists()) {
                _toastMessage.tryEmit("فایل ویدیوی این پروژه پیدا نشد.")
            }
            val existingWf = WavUtils.loadWaveform(project.originalWaveformPath)
            if (existingWf.isNotEmpty() || !project.hasOriginalAudio) {
                _originalWaveform.value = existingWf
                _isExtractingWaveform.value = false
            } else {
                _originalWaveform.value = FloatArray(0)
                _isExtractingWaveform.value = true
                try {
                    val wfDir = File(context.filesDir, "waveforms").apply { mkdirs() }
                    val wfFile = File(wfDir, "orig_${project.id}.wf")
                    val extracted = WaveformExtractor.extractWaveformFromMedia(
                        filePath = project.localVideoPath,
                        outWaveformFile = wfFile,
                        targetBars = 280,
                        durationHintMs = project.durationMs,
                    )
                    if (_activeProjectId.value == projectId) {
                        _originalWaveform.value = extracted
                        if (extracted.isNotEmpty()) {
                            repository.updateProject(project.copy(originalWaveformPath = wfFile.absolutePath))
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    _toastMessage.tryEmit("استخراج نوار موج انجام نشد: ${t.localizedMessage ?: "خطای ناشناخته"}")
                } finally {
                    if (_activeProjectId.value == projectId) {
                        _isExtractingWaveform.value = false
                    }
                }
            }
        }
    }

    fun renameProject(title: String) {
        val clean = title.trim().ifBlank { return }
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            repository.updateProject(proj.copy(title = clean))
        }
    }

    fun deleteProject(project: DubProjectEntity) {
        viewModelScope.launch {
            if (activeRecovery.value?.projectId == project.id) {
                repository.clearRecovery(deleteTempFile = true)
            }
            repository.deleteProjectAndFiles(project)
            _toastMessage.tryEmit("پروژه حذف شد.")
        }
    }

    fun startMicrophoneRecording(videoPositionMs: Long, customName: String? = null) {
        val proj = activeProject.value ?: return
        if (recordingState.value.isRecording || isFinalizingRecording) return
        previewPlayer.stop()

        viewModelScope.launch {
            val count = repository.countTracks(proj.id)
            val trackName = customName?.takeIf { it.isNotBlank() } ?: "گویندگی ${count + 1}"
            val tempDir = File(context.filesDir, "temp_recordings").apply { mkdirs() }
            val pcmFile = File(tempDir, "rec_${proj.id}_${System.currentTimeMillis()}.pcm")

            activeRecordProjectId = proj.id
            activeRecordTrackId = 0L
            activeRecordTrackName = trackName
            activeRecordStartOffsetMs = videoPositionMs.coerceAtLeast(0L)
            activeRecordPcmFile = pcmFile

            recorder.startNewOrResume(
                projectId = proj.id,
                trackId = 0L,
                trackName = trackName,
                targetPcmFile = pcmFile,
                videoPositionMs = videoPositionMs,
                startOffsetMs = activeRecordStartOffsetMs,
                isCrashResume = false,
                onError = { msg -> _toastMessage.tryEmit(msg) },
            )
        }
    }

    fun resumeCrashRecovery(manifest: CrashRecoveryManifestEntity) {
        if (recordingState.value.isRecording || isFinalizingRecording) return
        viewModelScope.launch {
            val proj = repository.getProject(manifest.projectId)
            if (proj == null) {
                repository.clearRecovery(deleteTempFile = true)
                _toastMessage.tryEmit("پروژهٔ قبلی یافت نشد.")
                return@launch
            }
            val pcmFile = File(manifest.tempPcmPath)
            if (!pcmFile.exists() || pcmFile.length() == 0L) {
                repository.clearRecovery(deleteTempFile = true)
                _toastMessage.tryEmit("فایل موقت ضبط آسیب دیده است.")
                return@launch
            }

            activeRecordProjectId = proj.id
            activeRecordTrackId = manifest.trackId
            activeRecordTrackName = manifest.trackName
            activeRecordStartOffsetMs = manifest.startOffsetMs
            activeRecordPcmFile = pcmFile

            navigateTo(StudioScreen.Workspace(proj.id))
            _toastMessage.tryEmit("در حال ادامهٔ ضبط از آخرین نقطهٔ ایمن…")

            recorder.startNewOrResume(
                projectId = proj.id,
                trackId = manifest.trackId,
                trackName = manifest.trackName,
                targetPcmFile = pcmFile,
                videoPositionMs = manifest.videoPositionMs,
                startOffsetMs = manifest.startOffsetMs,
                isCrashResume = true,
                previousBytes = manifest.validBytesCommitted,
                previousChunks = manifest.chunkCount,
                sessionId = manifest.sessionId,
                onError = { msg -> _toastMessage.tryEmit(msg) },
            )
        }
    }

    fun discardCrashRecovery() {
        viewModelScope.launch {
            repository.clearRecovery(deleteTempFile = true)
            _toastMessage.tryEmit("جلسهٔ ناقص پاک شد.")
        }
    }

    fun togglePauseRecording(): Boolean = recorder.togglePause()

    fun stopAndProcessRecording() {
        val projectId = if (activeRecordProjectId > 0L) activeRecordProjectId else (activeProject.value?.id ?: return)
        if (!recordingState.value.isRecording || isFinalizingRecording) return
        isFinalizingRecording = true

        viewModelScope.launch {
            try {
                val tracksDir = File(context.filesDir, "tracks").apply { mkdirs() }
                val wfDir = File(context.filesDir, "waveforms").apply { mkdirs() }
                val ts = System.currentTimeMillis()
                val rawWav = File(tracksDir, "mic_raw_${projectId}_$ts.wav")
                val rawWf = File(wfDir, "mic_raw_${projectId}_$ts.wf")

                // Wrapping the PCM stream into a WAV is disk I/O: keep it off the main thread.
                val durationMs = withContext(Dispatchers.IO) { recorder.stopAndFinalize(rawWav) }
                repository.clearRecovery(deleteTempFile = false)

                if (durationMs < 200L) {
                    runCatching { rawWav.delete() }
                    _toastMessage.tryEmit("مدت ضبط خیلی کوتاه بود.")
                    return@launch
                }

                val rawPeaks = withContext(Dispatchers.IO) {
                    WavUtils.computeWaveformFromPcmOrWav(rawWav, 260).also { WavUtils.saveWaveform(it, rawWf) }
                }

                val order = repository.countTracks(projectId)
                val newTrack = AudioTrackEntity(
                    projectId = projectId,
                    name = activeRecordTrackName.ifBlank { "گویندگی ${order + 1}" },
                    type = TrackType.MICROPHONE,
                    rawAudioPath = rawWav.absolutePath,
                    waveformRawPath = rawWf.absolutePath,
                    volumePercent = 100,
                    startOffsetMs = activeRecordStartOffsetMs,
                    durationMs = durationMs,
                    isProcessed = false,
                    orderIndex = order,
                )
                val insertedId = repository.insertTrack(newTrack)
                val savedTrack = newTrack.copy(id = insertedId)
                if (rawPeaks.isNotEmpty()) {
                    processMicrophoneTrack(savedTrack, openPreviewAfter = true)
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _toastMessage.tryEmit("خطا در ذخیرهٔ ضبط: ${t.localizedMessage ?: "نامشخص"}")
            } finally {
                isFinalizingRecording = false
            }
        }
    }

    fun processMicrophoneTrack(track: AudioTrackEntity, openPreviewAfter: Boolean = false) {
        if (track.type != TrackType.MICROPHONE) return
        viewModelScope.launch {
            _processingStatus.value = ProcessingStatus(isActive = true, progress = 0.05f, stageLabel = "آماده‌سازی پردازش استودیویی…", trackId = track.id)
            try {
                val tracksDir = File(context.filesDir, "tracks").apply { mkdirs() }
                val wfDir = File(context.filesDir, "waveforms").apply { mkdirs() }
                val rawFile = File(track.rawAudioPath)
                if (!rawFile.exists()) error("فایل صوتی خام پیدا نشد")

                val procWav = File(tracksDir, "mic_proc_${track.id}_${System.currentTimeMillis()}.wav")
                val procWf = File(wfDir, "mic_proc_${track.id}_${System.currentTimeMillis()}.wf")

                val result = StudioDspProcessor.processMicrophoneWav(
                    rawWavFile = rawFile,
                    outProcessedWavFile = procWav,
                    outProcessedWaveformFile = procWf,
                    settings = settings.value,
                    enableNoiseGate = track.isNoiseGateEnabled,
                    enableVocalChain = track.isVocalChainEnabled,
                    onProgress = { p, label ->
                        _processingStatus.value = ProcessingStatus(isActive = true, progress = p, stageLabel = label, trackId = track.id)
                    },
                )

                // Delete older processed file to keep storage tight
                track.processedAudioPath?.let { runCatching { File(it).delete() } }
                track.waveformProcessedPath?.let { runCatching { File(it).delete() } }

                val updated = track.copy(
                    processedAudioPath = procWav.absolutePath,
                    waveformProcessedPath = procWf.absolutePath,
                    isProcessed = true,
                    useProcessedAudio = true,
                    noiseFloorDb = result.noiseFloorDb,
                )
                repository.updateTrack(updated)
                if (_previewSheetTrack.value?.id == track.id || openPreviewAfter) {
                    _previewSheetTrack.value = updated
                }
                _toastMessage.tryEmit("پردازش استودیویی با موفقیت انجام شد.")
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _toastMessage.tryEmit("خطا در پردازش صدا: ${t.localizedMessage ?: "نامشخص"}")
            } finally {
                _processingStatus.value = ProcessingStatus()
            }
        }
    }

    fun importAudioTrack(uri: Uri) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            _processingStatus.value = ProcessingStatus(isActive = true, progress = 0.25f, stageLabel = "در حال تبدیل و افزودن فایل صوتی…")
            try {
                val tracksDir = File(context.filesDir, "tracks").apply { mkdirs() }
                val wfDir = File(context.filesDir, "waveforms").apply { mkdirs() }
                val ts = System.currentTimeMillis()
                val outWav = File(tracksDir, "bgm_${proj.id}_$ts.wav")
                val outWf = File(wfDir, "bgm_${proj.id}_$ts.wf")

                val durationMs = WaveformExtractor.decodeAudioUriToWav(context, uri, outWav, outWf)
                if (durationMs < 100L) {
                    runCatching { outWav.delete() }
                    runCatching { outWf.delete() }
                    error("فایل صوتی خالی یا غیرقابل خواندن است")
                }
                val label = VideoInspector.resolveDisplayName(context, uri)
                    ?.substringBeforeLast('.')
                    ?.take(28)
                    ?.ifBlank { null }
                    ?: "موسیقی پس‌زمینه"

                val order = repository.countTracks(proj.id)
                val track = AudioTrackEntity(
                    projectId = proj.id,
                    name = label,
                    type = TrackType.IMPORTED_AUDIO,
                    rawAudioPath = outWav.absolutePath,
                    waveformRawPath = outWf.absolutePath,
                    volumePercent = 35, // sensible default for BGM under voiceover
                    startOffsetMs = 0L,
                    durationMs = durationMs,
                    isProcessed = false,
                    isNoiseGateEnabled = false,
                    isVocalChainEnabled = false,
                    useProcessedAudio = false,
                    orderIndex = order,
                )
                repository.insertTrack(track)
                _toastMessage.tryEmit("فایل صوتی اضافه شد (فقط کنترل ولوم اعمال می‌شود).")
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _toastMessage.tryEmit("خطا در ایمپورت صدا: ${t.localizedMessage ?: "فرمت پشتیبانی نمی‌شود"}")
            } finally {
                _processingStatus.value = ProcessingStatus()
            }
        }
    }

    fun updateTrackVolume(track: AudioTrackEntity, volumePercent: Int) {
        viewModelScope.launch {
            repository.updateTrack(track.copy(volumePercent = volumePercent.coerceIn(0, 150)))
        }
    }

    fun toggleTrackMute(track: AudioTrackEntity) {
        viewModelScope.launch {
            repository.updateTrack(track.copy(isMuted = !track.isMuted))
        }
    }

    fun renameTrack(track: AudioTrackEntity, newName: String) {
        val clean = newName.trim().ifBlank { return }
        viewModelScope.launch {
            repository.updateTrack(track.copy(name = clean))
        }
    }

    fun updateTrackDspToggles(track: AudioTrackEntity, noiseGate: Boolean, vocalChain: Boolean) {
        val updated = track.copy(isNoiseGateEnabled = noiseGate, isVocalChainEnabled = vocalChain)
        viewModelScope.launch {
            repository.updateTrack(updated)
            if (_previewSheetTrack.value?.id == track.id) _previewSheetTrack.value = updated
        }
    }

    fun toggleTrackUseProcessed(track: AudioTrackEntity, useProcessed: Boolean) {
        val updated = track.copy(useProcessedAudio = useProcessed)
        viewModelScope.launch {
            repository.updateTrack(updated)
            if (_previewSheetTrack.value?.id == track.id) _previewSheetTrack.value = updated
        }
    }

    fun deleteTrack(track: AudioTrackEntity) {
        previewPlayer.stop()
        if (_previewSheetTrack.value?.id == track.id) _previewSheetTrack.value = null
        viewModelScope.launch {
            repository.deleteTrack(track)
            _toastMessage.tryEmit("لاین حذف شد.")
        }
    }

    fun openTrackPreview(track: AudioTrackEntity) {
        previewPlayer.stop()
        _previewSheetTrack.value = track
    }

    fun closeTrackPreview() {
        previewPlayer.stop()
        _previewSheetTrack.value = null
    }

    fun startExport() {
        val proj = activeProject.value ?: return
        val tracks = activeTracks.value
        if (_exportState.value.isExporting) return
        if (!File(proj.localVideoPath).exists()) {
            _exportState.value = ExportUiState(errorMessage = "فایل ویدیوی این پروژه پیدا نشد. لطفاً ویدیو را دوباره وارد کنید.")
            return
        }

        viewModelScope.launch {
            _exportState.value = ExportUiState(isExporting = true, progress = 0.04f, stageLabel = "آماده‌سازی میکس نهایی…")
            val tempDir = File(context.cacheDir, "mix_work").apply { mkdirs() }
            val masterWav = File(tempDir, "master_${proj.id}_${System.currentTimeMillis()}.wav")
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val outMp4 = File(exportsDir, "SalviaDub_${proj.id}_${System.currentTimeMillis()}.mp4")
            try {
                val cfg = settings.value
                val report = AudioMixerAndMaster.mixAndMaster(
                    tracks = tracks,
                    videoDurationMs = proj.durationMs,
                    outMasterWavFile = masterWav,
                    targetLufs = cfg.targetLufs,
                    truePeakDb = cfg.truePeakDb,
                    tempDir = tempDir,
                    onProgress = { p, label ->
                        _exportState.value = _exportState.value.copy(progress = p * 0.50f, stageLabel = label)
                    },
                )

                VideoAudioMuxer.muxVideoWithMasteredWav(
                    sourceVideoPath = proj.localVideoPath,
                    masterWavFile = masterWav,
                    outMp4File = outMp4,
                    onProgress = { p, label ->
                        _exportState.value = _exportState.value.copy(progress = 0.50f + p * 0.50f, stageLabel = label)
                    },
                )

                // Remove the previous export file of this project so storage does not grow forever.
                val previousExport = proj.lastExportPath
                if (!previousExport.isNullOrBlank() && previousExport != outMp4.absolutePath) {
                    runCatching { File(previousExport).delete() }
                }

                repository.updateProject(
                    proj.copy(
                        lastExportPath = outMp4.absolutePath,
                        lastExportAt = System.currentTimeMillis(),
                        targetLufs = cfg.targetLufs,
                        truePeakDb = cfg.truePeakDb,
                    )
                )

                _exportState.value = ExportUiState(
                    isExporting = false,
                    progress = 1f,
                    stageLabel = "خروجی نهایی آماده است!",
                    outputMp4Path = outMp4.absolutePath,
                    report = report,
                )
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                runCatching { outMp4.delete() }
                _exportState.value = ExportUiState(
                    isExporting = false,
                    errorMessage = t.localizedMessage ?: "خطا در ساخت فایل نهایی",
                )
            } finally {
                runCatching { masterWav.delete() }
            }
        }
    }

    fun saveExportedVideoToGallery() {
        val path = _exportState.value.outputMp4Path ?: return
        val projTitle = activeProject.value?.title ?: "SalviaDub"
        viewModelScope.launch {
            val uri = runCatching {
                VideoAudioMuxer.saveVideoToDeviceDocuments(context, File(path), "SalviaDub_$projTitle")
            }.getOrNull()
            if (uri != null) {
                _exportState.value = _exportState.value.copy(savedUri = uri)
                _toastMessage.tryEmit("ویدیو در پوشه Movies/SalviaDub ذخیره شد.")
            } else {
                _toastMessage.tryEmit("خطا در ذخیرهٔ ویدیو در دستگاه.")
            }
        }
    }

    fun createShareIntent(): Intent? {
        val path = _exportState.value.outputMp4Path ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { VideoAudioMuxer.buildShareIntent(context, file) }.getOrNull()
    }

    fun clearTemporaryCache() {
        viewModelScope.launch(Dispatchers.IO) {
            context.cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
            _toastMessage.tryEmit("حافظهٔ موقت پاک‌سازی شد.")
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorder.release()
        previewPlayer.stop()
    }
}
