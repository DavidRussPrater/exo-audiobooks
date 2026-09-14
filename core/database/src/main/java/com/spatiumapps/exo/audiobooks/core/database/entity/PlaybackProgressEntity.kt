package com.spatiumapps.exo.audiobooks.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "playback_progress",
    foreignKeys = [
        ForeignKey(
            entity = AudiobookEntity::class,
            parentColumns = ["id"],
            childColumns = ["audiobookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackProgressEntity(
    @PrimaryKey val audiobookId: String,
    val chapterId: String?,
    val positionMs: Long,
    val isCompleted: Boolean,
    val playbackSpeed: Float,
    val updatedAtEpochMs: Long,
    @ColumnInfo(defaultValue = "0") val isBookRelative: Boolean,
)
