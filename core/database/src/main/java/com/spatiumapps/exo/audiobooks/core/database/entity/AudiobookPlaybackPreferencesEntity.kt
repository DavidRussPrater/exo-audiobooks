package com.spatiumapps.exo.audiobooks.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audiobook_playback_preferences",
    foreignKeys = [
        ForeignKey(
            entity = AudiobookEntity::class,
            parentColumns = ["id"],
            childColumns = ["audiobookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("audiobookId")],
)
data class AudiobookPlaybackPreferencesEntity(
    @PrimaryKey val audiobookId: String,
    val playbackSpeed: Float?,
    val seekBackIncrementMs: Long?,
    val seekForwardIncrementMs: Long?,
    val previousChapterThresholdMs: Long?,
    val updatedAtEpochMs: Long,
)
