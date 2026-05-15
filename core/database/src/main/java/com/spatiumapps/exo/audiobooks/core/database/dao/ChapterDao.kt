package com.spatiumapps.exo.audiobooks.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.spatiumapps.exo.audiobooks.core.database.entity.ChapterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChapterDao {

    @Upsert
    suspend fun upsertAll(items: List<ChapterEntity>)

    @Query("SELECT * FROM chapters WHERE audiobookId = :audiobookId ORDER BY COALESCE(trackNumber, 999999), title")
    fun observeByAudiobook(audiobookId: String): Flow<List<ChapterEntity>>

    @Query("DELETE FROM chapters WHERE audiobookId = :audiobookId")
    suspend fun deleteByAudiobook(audiobookId: String)

    @Query("SELECT * FROM chapters WHERE audiobookId = :audiobookId ORDER BY COALESCE(trackNumber, 999999), title")
    suspend fun getChaptersForBook(audiobookId: String): List<ChapterEntity>

    @Query("DELETE FROM chapters")
    suspend fun clearAll()
}
