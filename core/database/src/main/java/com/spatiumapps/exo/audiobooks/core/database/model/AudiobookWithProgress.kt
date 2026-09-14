package com.spatiumapps.exo.audiobooks.core.database.model

import androidx.room.Embedded
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookEntity

data class AudiobookWithProgress(
    @Embedded val audiobook: AudiobookEntity,
    val progressAudiobookId: String?,
    val positionMs: Long?,
    val isCompleted: Boolean?,
    val isBookRelative: Boolean?,
)
