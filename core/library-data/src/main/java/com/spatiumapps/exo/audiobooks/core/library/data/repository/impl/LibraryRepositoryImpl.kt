package com.spatiumapps.exo.audiobooks.core.library.data.repository.impl

import androidx.room.withTransaction
import com.spatiumapps.exo.audiobooks.core.database.ExoAudiobooksDatabase
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookDao
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookPlaybackPreferencesDao
import com.spatiumapps.exo.audiobooks.core.database.dao.ChapterDao
import com.spatiumapps.exo.audiobooks.core.database.dao.LibraryRootDao
import com.spatiumapps.exo.audiobooks.core.database.dao.PlaybackProgressDao
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookPlaybackPreferencesEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.ChapterEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.LibraryRootEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.PlaybackProgressEntity
import com.spatiumapps.exo.audiobooks.core.database.model.PopulatedAudiobook
import com.spatiumapps.exo.audiobooks.core.library.data.model.LibraryItem
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.AudiobookPlaybackPreferences
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import com.spatiumapps.exo.audiobooks.core.model.ListeningProgress
import com.spatiumapps.exo.audiobooks.core.model.PlaybackPositionFormat
import com.spatiumapps.exo.audiobooks.core.storage.LibraryScanner
import com.spatiumapps.exo.audiobooks.core.storage.ScanInput
import com.spatiumapps.exo.audiobooks.core.storage.ScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class LibraryRepositoryImpl(
    private val database: ExoAudiobooksDatabase,
    private val audiobookDao: AudiobookDao,
    private val audiobookPlaybackPreferencesDao: AudiobookPlaybackPreferencesDao,
    private val chapterDao: ChapterDao,
    private val playbackProgressDao: PlaybackProgressDao,
    private val libraryRootDao: LibraryRootDao,
    private val libraryScanner: LibraryScanner,
) : LibraryRepository {
    override suspend fun scanAndPersist(
        roots: List<String>,
        preferConventionalFolders: Boolean,
    ): ScanResult {
        val scanResult =
            libraryScanner.scan(
                ScanInput(
                    roots = roots,
                    preferConventionalFolders = preferConventionalFolders,
                    extractEmbeddedChapters = true,
                ),
            )

        persistScanResult(scanResult, roots)
        updateRootsScanTimestamp(roots)
        return scanResult
    }

    override suspend fun scanSavedRoots(preferConventionalFolders: Boolean): ScanResult {
        val roots = libraryRootDao.observeAll().first().map { it.rootUri }
        return scanAndPersist(roots, preferConventionalFolders)
    }

    override fun observeLibrary(): Flow<List<LibraryItem>> =
        audiobookDao.observeAllWithProgress().map { items ->
            items.map { item ->
                val entity = item.audiobook
                LibraryItem(
                    id = entity.id,
                    title = entity.title,
                    author = entity.author,
                    narrator = entity.narrator,
                    series = entity.series,
                    genre = entity.genre,
                    coverUri = entity.coverUri,
                    totalDurationMs = entity.totalDurationMs,
                    lastScannedAtEpochMs = entity.lastScannedAtEpochMs,
                    hasProgress = item.progressAudiobookId != null,
                    positionMs = item.positionMs?.takeIf { item.isBookRelative == true } ?: 0L,
                    isCompleted = item.isCompleted ?: false,
                )
            }
        }

    override fun observeRecentLibrary(): Flow<List<LibraryItem>> =
        audiobookDao.observeRecentAudiobooks().map { entities ->
            entities.map { entity ->
                LibraryItem(
                    id = entity.id,
                    title = entity.title,
                    author = entity.author,
                    narrator = entity.narrator,
                    series = entity.series,
                    genre = entity.genre,
                    coverUri = entity.coverUri,
                    totalDurationMs = entity.totalDurationMs,
                    lastScannedAtEpochMs = entity.lastScannedAtEpochMs,
                )
            }
        }

    override fun observeAudiobookDetails(audiobookId: String): Flow<Audiobook?> =
        audiobookDao.observeAudiobookWithDetails(audiobookId).map { populated ->
            populated?.toDomain()
        }

    override fun observeAudiobookPlaybackPreferences(audiobookId: String): Flow<AudiobookPlaybackPreferences?> =
        audiobookPlaybackPreferencesDao.observeByAudiobook(audiobookId).map { entity ->
            entity?.toDomain()
        }

    override fun observeProgress(audiobookId: String): Flow<ListeningProgress?> =
        playbackProgressDao.observeByAudiobook(audiobookId).map { entity ->
            entity?.let {
                ListeningProgress(
                    audiobookId = it.audiobookId,
                    chapterId = it.chapterId,
                    positionMs = it.positionMs,
                    updatedAtEpochMs = it.updatedAtEpochMs,
                    positionFormat = it.toPositionFormat(),
                )
            }
        }

    override suspend fun saveProgress(
        progress: ListeningProgress,
        isCompleted: Boolean,
        playbackSpeed: Float,
    ) {
        playbackProgressDao.upsert(
            PlaybackProgressEntity(
                audiobookId = progress.audiobookId,
                chapterId = progress.chapterId,
                positionMs = progress.positionMs,
                isCompleted = isCompleted,
                playbackSpeed = playbackSpeed,
                updatedAtEpochMs = progress.updatedAtEpochMs,
                isBookRelative = progress.positionFormat == PlaybackPositionFormat.BOOK_RELATIVE,
            ),
        )
    }

    override suspend fun getProgress(audiobookId: String): ListeningProgress? =
        playbackProgressDao.getProgressForBook(audiobookId)?.let { entity ->
            ListeningProgress(
                audiobookId = entity.audiobookId,
                chapterId = entity.chapterId,
                positionMs = entity.positionMs,
                updatedAtEpochMs = entity.updatedAtEpochMs,
                positionFormat = entity.toPositionFormat(),
            )
        }

    override suspend fun saveAudiobookPlaybackPreferences(preferences: AudiobookPlaybackPreferences) {
        audiobookPlaybackPreferencesDao.upsert(
            AudiobookPlaybackPreferencesEntity(
                audiobookId = preferences.audiobookId,
                playbackSpeed = preferences.playbackSpeed,
                seekBackIncrementMs = preferences.seekBackIncrementMs,
                seekForwardIncrementMs = preferences.seekForwardIncrementMs,
                previousChapterThresholdMs = preferences.previousChapterThresholdMs,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun clearAudiobookPlaybackPreferences(audiobookId: String) {
        audiobookPlaybackPreferencesDao.deleteByAudiobook(audiobookId)
    }

    override suspend fun saveLibraryRoot(
        rootUri: String,
        displayName: String?,
    ) {
        val now = System.currentTimeMillis()
        libraryRootDao.upsert(
            LibraryRootEntity(
                rootUri = rootUri,
                displayName = displayName,
                addedAtEpochMs = now,
                lastScannedAtEpochMs = null,
            ),
        )
    }

    override fun observeLibraryRoots(): Flow<List<String>> = libraryRootDao.observeAll().map { roots -> roots.map { it.rootUri } }

    override suspend fun removeLibraryRoot(rootUri: String) {
        libraryRootDao.deleteByRootUri(rootUri)
    }

    private suspend fun persistScanResult(
        scanResult: ScanResult,
        roots: List<String>,
    ) {
        val now = System.currentTimeMillis()
        val audiobookEntities =
            scanResult.books.map { book ->
                AudiobookEntity(
                    id = book.id,
                    title = book.title,
                    titleSource = SOURCE_SCAN,
                    author = book.author,
                    authorSource = SOURCE_SCAN,
                    narrator = book.narrator,
                    series = book.series,
                    genre = book.genre,
                    coverUri = book.coverUri,
                    totalDurationMs = book.totalDurationMs,
                    lastScannedAtEpochMs = now,
                )
            }

        val chapterEntities =
            scanResult.books.flatMap { book ->
                book.chapters.map { chapter ->
                    ChapterEntity(
                        id = chapter.id,
                        audiobookId = book.id,
                        title = chapter.title,
                        titleSource = SOURCE_SCAN,
                        sourceUri = chapter.sourceUri,
                        startPositionMs = chapter.startPositionMs,
                        durationMs = chapter.durationMs,
                        trackNumber = chapter.trackNumber,
                    )
                }
            }
        val scannedBookIds = scanResult.books.map { it.id }
        val scannedChapterIds = chapterEntities.map { it.id }

        database.withTransaction {
            audiobookDao.upsertAll(audiobookEntities)
            chapterDao.upsertAll(chapterEntities)

            // 1. Clean up chapters for the books we actually found (remove missing chapters)
            if (scannedBookIds.isNotEmpty()) {
                if (scannedChapterIds.isEmpty()) {
                    chapterDao.deleteByAudiobooks(scannedBookIds)
                } else {
                    chapterDao.deleteMissingForAudiobooks(scannedBookIds, scannedChapterIds)
                }
            }

            // 2. Clean up books only within the roots being scanned
            roots.forEach { root ->
                val rootPattern = if (root.endsWith("/")) root else "$root/"
                if (scannedBookIds.isEmpty()) {
                    audiobookDao.deleteByRoot("$rootPattern%")
                } else {
                    audiobookDao.deleteMissingInRoots(scannedBookIds, "$rootPattern%")
                }
            }
        }
    }

    private suspend fun updateRootsScanTimestamp(roots: List<String>) {
        if (roots.isEmpty()) return
        val now = System.currentTimeMillis()
        val existingRootUris = libraryRootDao.getAllRootUris().toSet()
        val existingToUpdate = roots.filter { it in existingRootUris }
        val missingToInsert = roots.filter { it !in existingRootUris }

        if (existingToUpdate.isNotEmpty()) {
            libraryRootDao.updateLastScannedAt(existingToUpdate, now)
        }

        missingToInsert.forEach { root ->
            libraryRootDao.upsert(
                LibraryRootEntity(
                    rootUri = root,
                    displayName = null,
                    addedAtEpochMs = now,
                    lastScannedAtEpochMs = now,
                ),
            )
        }
    }

    private fun PopulatedAudiobook.toDomain(): Audiobook =
        Audiobook(
            id = audiobook.id,
            title = audiobook.title,
            author = audiobook.author,
            narrator = audiobook.narrator,
            series = audiobook.series,
            genre = audiobook.genre,
            coverUri = audiobook.coverUri,
            totalDurationMs = audiobook.totalDurationMs,
            chapters =
                sortChaptersForPlaybackLocal(
                    chapters.map { chapter ->
                        Chapter(
                            id = chapter.id,
                            title = chapter.title,
                            sourceUri = chapter.sourceUri,
                            startPositionMs = chapter.startPositionMs,
                            durationMs = chapter.durationMs,
                            trackNumber = chapter.trackNumber,
                        )
                    },
                ),
        )
}

private fun sortChaptersForPlaybackLocal(chapters: List<Chapter>): List<Chapter> {
    val hasRealOffsets = chapters.any { it.startPositionMs > 0L }

    return if (hasRealOffsets) {
        chapters.sortedWith(
            compareBy<Chapter> { it.startPositionMs }
                .thenBy { chapterDiscTrackSortKeyFromText(it) ?: Int.MAX_VALUE }
                .thenBy { it.trackNumber ?: extractLeadingNumberFromTitleLocal(it.title) ?: Int.MAX_VALUE }
                .thenBy { it.title },
        )
    } else {
        chapters.sortedWith(
            compareBy<Chapter> { chapterDiscTrackSortKeyFromText(it) ?: Int.MAX_VALUE }
                .thenBy { it.trackNumber ?: extractLeadingNumberFromTitleLocal(it.title) ?: Int.MAX_VALUE }
                .thenBy { it.title },
        )
    }
}

private fun chapterDiscTrackSortKeyFromText(chapter: Chapter): Int? {
    val titleMatch = DISC_TRACK_REGEX.find(chapter.title)
    if (titleMatch != null) {
        return discTrackKey(titleMatch)
    }

    val sourceMatch = DISC_TRACK_REGEX.find(chapter.sourceUri)
    if (sourceMatch != null) {
        return discTrackKey(sourceMatch)
    }

    return null
}

private fun discTrackKey(match: MatchResult): Int? {
    val disc = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
    val track = match.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
    return (disc * 1_000) + track
}

private fun extractLeadingNumberFromTitleLocal(text: String): Int? {
    val digits = text.trimStart().takeWhile { it.isDigit() }
    return digits.toIntOrNull()
}

private fun AudiobookPlaybackPreferencesEntity.toDomain(): AudiobookPlaybackPreferences =
    AudiobookPlaybackPreferences(
        audiobookId = audiobookId,
        playbackSpeed = playbackSpeed,
        seekBackIncrementMs = seekBackIncrementMs,
        seekForwardIncrementMs = seekForwardIncrementMs,
        previousChapterThresholdMs = previousChapterThresholdMs,
    )

private fun PlaybackProgressEntity.toPositionFormat(): PlaybackPositionFormat =
    if (isBookRelative) {
        PlaybackPositionFormat.BOOK_RELATIVE
    } else {
        PlaybackPositionFormat.CHAPTER_RELATIVE
    }

private const val SOURCE_SCAN = "SCAN"
private val DISC_TRACK_REGEX = Regex("""[dD](\d+)[^\d]?[tT](\d+)""")
