package com.spatiumapps.exo.audiobooks.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "audiobooks")
data class AudiobookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val titleSource: String,
    val author: String?,
    val authorSource: String,
    val narrator: String?,
    val series: String?,
    val genre: String?,
    val coverUri: String?,
    val totalDurationMs: Long,
    val lastScannedAtEpochMs: Long,
)
