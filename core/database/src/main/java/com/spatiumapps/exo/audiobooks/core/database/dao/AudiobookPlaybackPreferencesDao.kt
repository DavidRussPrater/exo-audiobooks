package com.spatiumapps.exo.audiobooks.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookPlaybackPreferencesEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AudiobookPlaybackPreferencesDao {
    @Upsert
    suspend fun upsert(item: AudiobookPlaybackPreferencesEntity)

    @Query("SELECT * FROM audiobook_playback_preferences WHERE audiobookId = :audiobookId LIMIT 1")
    fun observeByAudiobook(audiobookId: String): Flow<AudiobookPlaybackPreferencesEntity?>

    @Query("DELETE FROM audiobook_playback_preferences WHERE audiobookId = :audiobookId")
    suspend fun deleteByAudiobook(audiobookId: String)
}
