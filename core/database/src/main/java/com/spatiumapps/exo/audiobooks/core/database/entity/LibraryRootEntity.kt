package com.spatiumapps.exo.audiobooks.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "library_roots")
data class LibraryRootEntity(
    @PrimaryKey val rootUri: String,
    val displayName: String?,
    val addedAtEpochMs: Long,
    val lastScannedAtEpochMs: Long?,
)
