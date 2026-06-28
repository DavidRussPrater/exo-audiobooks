package com.spatiumapps.exo.audiobooks.core.storage

import com.spatiumapps.exo.audiobooks.core.model.Audiobook

/**
 * Thin contract for SAF/local scanning. Implementation will live behind this interface.
 */
interface LibraryScanner {
    suspend fun scan(input: ScanInput): ScanResult
}

data class ScanInput(
    val roots: List<String>,
    val includeExtensions: Set<String> = DEFAULT_AUDIO_EXTENSIONS,
    val preferConventionalFolders: Boolean = true,
    val extractEmbeddedChapters: Boolean = false,
)

data class ScanResult(
    val books: List<Audiobook>,
    val scannedFileCount: Int,
    val skippedFileCount: Int,
    val errors: List<ScanError>,
)

data class ScanError(
    val path: String,
    val reason: String,
)

val DEFAULT_AUDIO_EXTENSIONS =
    setOf(
        "mp3",
        "m4a",
        "m4b",
        "aac",
        "ogg",
        "opus",
        "flac",
        "wav",
    )
