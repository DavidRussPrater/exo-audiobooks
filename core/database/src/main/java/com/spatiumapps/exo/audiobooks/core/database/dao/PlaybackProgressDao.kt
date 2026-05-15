package com.spatiumapps.exo.audiobooks.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.spatiumapps.exo.audiobooks.core.database.entity.PlaybackProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackProgressDao {

    @Upsert
    suspend fun upsert(item: PlaybackProgressEntity)

    @Query("SELECT * FROM playback_progress WHERE audiobookId = :audiobookId LIMIT 1")
    fun observeByAudiobook(audiobookId: String): Flow<PlaybackProgressEntity?>

    @Query("SELECT * FROM playback_progress WHERE audiobookId = :audiobookId")
    suspend fun getProgressForBook(audiobookId: String): PlaybackProgressEntity?
}
