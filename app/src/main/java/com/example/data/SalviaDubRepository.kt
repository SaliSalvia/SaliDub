package com.example.data

import kotlinx.coroutines.flow.Flow
import java.io.File

class SalviaDubRepository(private val dao: SalviaDubDao) {
    val projects: Flow<List<DubProjectEntity>> = dao.observeProjects()
    val activeRecovery: Flow<CrashRecoveryManifestEntity?> = dao.observeActiveRecovery()

    fun observeProject(projectId: Long): Flow<DubProjectEntity?> = dao.observeProject(projectId)
    fun observeTracks(projectId: Long): Flow<List<AudioTrackEntity>> = dao.observeTracks(projectId)

    suspend fun getProject(projectId: Long): DubProjectEntity? = dao.getProject(projectId)
    suspend fun getTracks(projectId: Long): List<AudioTrackEntity> = dao.getTracks(projectId)
    suspend fun getTrack(trackId: Long): AudioTrackEntity? = dao.getTrack(trackId)
    suspend fun countTracks(projectId: Long): Int = dao.countTracks(projectId)

    suspend fun insertProject(project: DubProjectEntity): Long = dao.insertProject(project)
    suspend fun updateProject(project: DubProjectEntity) = dao.updateProject(project.copy(updatedAt = System.currentTimeMillis()))
    suspend fun touchProject(projectId: Long) = dao.touchProject(projectId)

    suspend fun deleteProjectAndFiles(project: DubProjectEntity) {
        val tracks = dao.getTracks(project.id)
        tracks.forEach { deleteTrackFiles(it) }
        project.originalWaveformPath?.let { safeDelete(it) }
        project.thumbnailPath?.let { safeDelete(it) }
        project.localVideoPath.let { safeDelete(it) }
        project.lastExportPath?.let { safeDelete(it) }
        dao.deleteProject(project)
    }

    suspend fun insertTrack(track: AudioTrackEntity): Long {
        val id = dao.insertTrack(track)
        dao.touchProject(track.projectId)
        return id
    }

    suspend fun updateTrack(track: AudioTrackEntity) {
        dao.updateTrack(track)
        dao.touchProject(track.projectId)
    }

    suspend fun deleteTrack(track: AudioTrackEntity) {
        deleteTrackFiles(track)
        dao.deleteTrack(track)
        dao.touchProject(track.projectId)
    }

    suspend fun getActiveRecovery(): CrashRecoveryManifestEntity? = dao.getActiveRecovery()
    suspend fun upsertRecovery(manifest: CrashRecoveryManifestEntity) = dao.upsertRecovery(manifest)
    suspend fun clearRecovery(deleteTempFile: Boolean = false) {
        if (deleteTempFile) {
            dao.getActiveRecovery()?.let { safeDelete(it.tempPcmPath) }
        }
        dao.clearRecovery()
    }

    private fun deleteTrackFiles(track: AudioTrackEntity) {
        safeDelete(track.rawAudioPath)
        track.processedAudioPath?.let { safeDelete(it) }
        track.waveformRawPath?.let { safeDelete(it) }
        track.waveformProcessedPath?.let { safeDelete(it) }
    }

    private fun safeDelete(path: String) {
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }
}
