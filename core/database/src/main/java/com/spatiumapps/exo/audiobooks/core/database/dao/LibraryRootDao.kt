package com.spatiumapps.exo.audiobooks.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.spatiumapps.exo.audiobooks.core.database.entity.LibraryRootEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryRootDao {
    @Upsert
    suspend fun upsert(item: LibraryRootEntity)

    @Query("SELECT * FROM library_roots ORDER BY addedAtEpochMs DESC")
    fun observeAll(): Flow<List<LibraryRootEntity>>

    @Query("DELETE FROM library_roots WHERE rootUri = :rootUri")
    suspend fun deleteByRootUri(rootUri: String)

    @Query("UPDATE library_roots SET lastScannedAtEpochMs = :scannedAtEpochMs WHERE rootUri IN (:rootUris)")
    suspend fun updateLastScannedAt(
        rootUris: List<String>,
        scannedAtEpochMs: Long,
    )

    @Query("SELECT rootUri FROM library_roots")
    suspend fun getAllRootUris(): List<String>
}
