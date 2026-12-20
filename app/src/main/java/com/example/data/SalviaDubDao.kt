package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SalviaDubDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<DubProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProject(projectId: Long): Flow<DubProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProject(projectId: Long): DubProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: DubProjectEntity): Long

    @Update
    suspend fun updateProject(project: DubProjectEntity)

    @Query("UPDATE projects SET updatedAt = :ts WHERE id = :projectId")
    suspend fun touchProject(projectId: Long, ts: Long = System.currentTimeMillis())

    @Delete
    suspend fun deleteProject(project: DubProjectEntity)

    @Query("SELECT * FROM audio_tracks WHERE projectId = :projectId ORDER BY orderIndex ASC, id ASC")
    fun observeTracks(projectId: Long): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE projectId = :projectId ORDER BY orderIndex ASC, id ASC")
    suspend fun getTracks(projectId: Long): List<AudioTrackEntity>

    @Query("SELECT * FROM audio_tracks WHERE id = :trackId")
    suspend fun getTrack(trackId: Long): AudioTrackEntity?

    @Query("SELECT COUNT(*) FROM audio_tracks WHERE projectId = :projectId")
    suspend fun countTracks(projectId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: AudioTrackEntity): Long

    @Update
    suspend fun updateTrack(track: AudioTrackEntity)

    @Delete
    suspend fun deleteTrack(track: AudioTrackEntity)

    @Query("SELECT * FROM crash_recovery_manifest WHERE id = 1 AND isActive = 1")
    fun observeActiveRecovery(): Flow<CrashRecoveryManifestEntity?>

    @Query("SELECT * FROM crash_recovery_manifest WHERE id = 1 AND isActive = 1")
    suspend fun getActiveRecovery(): CrashRecoveryManifestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecovery(manifest: CrashRecoveryManifestEntity)

    @Query("DELETE FROM crash_recovery_manifest WHERE id = 1")
    suspend fun clearRecovery()
}
