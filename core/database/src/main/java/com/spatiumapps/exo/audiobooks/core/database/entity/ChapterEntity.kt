package com.spatiumapps.exo.audiobooks.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chapters",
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
data class ChapterEntity(
    @PrimaryKey val id: String,
    val audiobookId: String,
    val title: String,
    val titleSource: String,
    val sourceUri: String,
    val startPositionMs: Long,
    val durationMs: Long,
    val trackNumber: Int?,
)
