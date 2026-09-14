package com.spatiumapps.exo.audiobooks.feature.library.presentation.model

enum class AudiobookStatus {
    NEW,
    STARTED,
    FINISHED,
}

data class AudiobookUiModel(
    val id: String,
    val groupLetter: String,
    val groupTitleCount: String,
    val title: String,
    val author: String,
    val narrator: String,
    val duration: String,
    val coverUri: String? = null,
    val status: AudiobookStatus = AudiobookStatus.NEW,
    val progressText: String? = null,
    val progressPercentage: Float? = null,
    val isPlaying: Boolean = false,
)
