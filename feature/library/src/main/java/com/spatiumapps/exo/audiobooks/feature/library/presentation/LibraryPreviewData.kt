package com.spatiumapps.exo.audiobooks.feature.library.presentation

import com.spatiumapps.exo.audiobooks.core.library.data.model.LibraryItem

internal val libraryPreviewUiState =
    LibraryUiState(
        libraryItems =
            listOf(
                previewBook(
                    id = "project-hail-mary",
                    title = "Project Hail Mary",
                    author = "Andy Weir",
                    narrator = "Ray Porter",
                    hasProgress = true,
                    positionMs = 43_200_000L,
                ),
                previewBook(
                    id = "the-martian",
                    title = "The Martian",
                    author = "Andy Weir",
                    narrator = "R. C. Bray",
                ),
            ),
    )

private fun previewBook(
    id: String,
    title: String,
    author: String,
    narrator: String,
    hasProgress: Boolean = false,
    positionMs: Long = 0L,
) = LibraryItem(
    id = id,
    title = title,
    author = author,
    narrator = narrator,
    series = null,
    genre = "Science Fiction",
    coverUri = null,
    totalDurationMs = 58_200_000L,
    lastScannedAtEpochMs = 0L,
    hasProgress = hasProgress,
    positionMs = positionMs,
)
