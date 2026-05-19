package com.spatiumapps.exo.audiobooks.core.database.model

import androidx.room.Embedded
import androidx.room.Relation
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.ChapterEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.PlaybackProgressEntity

data class PopulatedAudiobook(
    @Embedded val audiobook: AudiobookEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "audiobookId",
    )
    val chapters: List<ChapterEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "audiobookId",
    )
    val progress: PlaybackProgressEntity?,
)
