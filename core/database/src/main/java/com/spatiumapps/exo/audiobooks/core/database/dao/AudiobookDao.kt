package com.spatiumapps.exo.audiobooks.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookEntity
import com.spatiumapps.exo.audiobooks.core.database.model.AudiobookWithProgress
import com.spatiumapps.exo.audiobooks.core.database.model.PopulatedAudiobook
import kotlinx.coroutines.flow.Flow

@Dao
interface AudiobookDao {
    @Upsert
    suspend fun upsertAll(items: List<AudiobookEntity>)

    @Query("SELECT * FROM audiobooks ORDER BY title")
    fun observeAll(): Flow<List<AudiobookEntity>>

    @Query(
        """
        SELECT audiobooks.*,
               playback_progress.audiobookId AS progressAudiobookId,
               playback_progress.positionMs AS positionMs,
               playback_progress.isCompleted AS isCompleted,
               playback_progress.isBookRelative AS isBookRelative
        FROM audiobooks
        LEFT JOIN playback_progress ON audiobooks.id = playback_progress.audiobookId
        ORDER BY audiobooks.title
        """,
    )
    fun observeAllWithProgress(): Flow<List<AudiobookWithProgress>>

    @Query(
        """
        SELECT audiobooks.*
        FROM audiobooks
        LEFT JOIN playback_progress ON audiobooks.id = playback_progress.audiobookId
        ORDER BY playback_progress.updatedAtEpochMs DESC, audiobooks.lastScannedAtEpochMs DESC
        """,
    )
    fun observeRecentAudiobooks(): Flow<List<AudiobookEntity>>

    @Transaction
    @Query("SELECT * FROM audiobooks WHERE id = :id")
    fun observeAudiobookWithDetails(id: String): Flow<PopulatedAudiobook?>

    @Query("DELETE FROM audiobooks WHERE id NOT IN (:existingIds)")
    suspend fun deleteMissingByIds(existingIds: List<String>)

    @Query("DELETE FROM audiobooks WHERE id NOT IN (:scannedIds) AND id LIKE :rootPattern")
    suspend fun deleteMissingInRoots(
        scannedIds: List<String>,
        rootPattern: String,
    )

    @Query("DELETE FROM audiobooks WHERE id LIKE :rootPattern")
    suspend fun deleteByRoot(rootPattern: String)

    @Query("DELETE FROM audiobooks")
    suspend fun clearAll()
}
