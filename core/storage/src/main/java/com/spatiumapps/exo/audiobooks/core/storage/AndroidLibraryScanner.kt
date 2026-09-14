package com.spatiumapps.exo.audiobooks.core.storage

import android.content.Context
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import androidx.media3.inspector.MetadataRetriever
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.util.Locale

@UnstableApi
class AndroidLibraryScanner(
    private val context: Context,
) : LibraryScanner {
    private companion object {
        const val TAG = "AndroidLibraryScanner"
        const val MAX_SCAN_ERRORS = 500
        const val UNKNOWN_BOOK = "Unknown book"
        const val UNKNOWN_CHAPTER = "Unknown chapter"
    }

    override suspend fun scan(input: ScanInput): ScanResult =
        withContext(Dispatchers.IO) {
            val scanStartedAt = System.currentTimeMillis()
            val validExtensions = input.includeExtensions.map { it.lowercase(Locale.US) }.toSet()
            val booksByKey = linkedMapOf<String, MutableBook>()
            val seenChapterUris = hashSetOf<String>()
            val errors = mutableListOf<ScanError>()
            val sourceScanCache = mutableMapOf<String, SourceScanCacheEntry>()
            val sidecarArtworkCache = mutableMapOf<String, String?>()
            val sidecarArtworkCandidates = mutableMapOf<String, List<TraversalNode>>()
            val timingStats = ScanTimingStats()
            var scannedFileCount = 0
            var skippedFileCount = 0
            val coroutineContext = currentCoroutineContext()

            val books =
                withMetadataRetriever { retriever ->
                    // Reuse one retriever across the scan and isolate per-file failures below.
                    input.roots.forEach { rootUriString ->
                        val root = DocumentFile.fromTreeUri(context, rootUriString.toUri())
                        if (root == null || !root.exists()) {
                            errors.addBounded(ScanError(rootUriString, "Invalid or inaccessible tree URI"), MAX_SCAN_ERRORS)
                            return@forEach
                        }

                        val stack = ArrayDeque<ScanNode>()
                        stack.add(
                            ScanNode(
                                file =
                                    TraversalNode(
                                        uri = root.uri,
                                        name = root.name,
                                        mimeType = root.type,
                                        isDirectory = root.isDirectory,
                                    ),
                                folderPath = emptyList(),
                            ),
                        )

                        while (stack.isNotEmpty()) {
                            coroutineContext.ensureActive()
                            val (node, currentFolderPath) = stack.removeLast()

                            if (node.isDirectory) {
                                val children =
                                    runCatching { queryChildNodes(node.uri) }
                                        .getOrElse { throwable ->
                                            errors.addBounded(
                                                ScanError(node.uri.toString(), throwable.message ?: "Failed to list directory"),
                                                MAX_SCAN_ERRORS,
                                            )
                                            emptyList()
                                        }
                                sidecarArtworkCandidates[node.uri.toString()] =
                                    children.filter { !it.isDirectory && it.isImageFile() }

                                val childrenFolderPath =
                                    currentFolderPath +
                                        FolderPathEntry(
                                            name = node.name?.normalized(),
                                            uri = node.uri.toString(),
                                        )
                                children.forEach { stack.add(ScanNode(it, childrenFolderPath)) }
                                continue
                            }

                            val fileName = node.name.orEmpty()
                            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.US)
                            if (extension !in validExtensions) {
                                skippedFileCount++
                                continue
                            }

                            scannedFileCount++
                            val chapterUri = node.uri.toString()
                            if (!seenChapterUris.add(chapterUri)) {
                                skippedFileCount++
                                continue
                            }

                            val parseResult =
                                runCatching {
                                    // Keep a single corrupt file from aborting the shared-retriever scan.
                                    parseChapter(
                                        file = node,
                                        extension = extension,
                                        retriever = retriever,
                                        sourceScanCache = sourceScanCache,
                                        extractEmbeddedChapters = input.extractEmbeddedChapters,
                                        timingStats = timingStats,
                                        folderContext = folderContextFromPath(currentFolderPath),
                                        preferConventionalFolders = input.preferConventionalFolders,
                                    )
                                }.getOrElse { throwable ->
                                    errors.addBounded(
                                        ScanError(node.uri.toString(), throwable.message ?: "Failed to parse metadata"),
                                        MAX_SCAN_ERRORS,
                                    )
                                    null
                                }

                            if (parseResult != null) {
                                val book =
                                    booksByKey.getOrPut(parseResult.bookKey) {
                                        MutableBook(
                                            id = parseResult.bookKey,
                                            title = parseResult.bookTitle,
                                            author = parseResult.author,
                                            narrator = parseResult.narrator,
                                            genre = parseResult.genre,
                                            bookFolderUri = parseResult.bookFolderUri,
                                        )
                                    }
                                book.chapters += parseResult.chapters
                            }
                        }
                    }

                    booksByKey.values
                        .map { book ->
                            val sortedChapters = sortChaptersForPlayback(book.chapters)
                            Audiobook(
                                id = book.id,
                                title = book.title,
                                author = book.author,
                                narrator = book.narrator,
                                genre = book.genre,
                                coverUri =
                                    measureTimedValue(
                                        onElapsed = { timingStats.coverResolutionTimeMs += it },
                                    ) {
                                        resolveCoverUri(
                                            book = book,
                                            chapters = sortedChapters,
                                            retriever = retriever,
                                            sourceScanCache = sourceScanCache,
                                            sidecarArtworkCache = sidecarArtworkCache,
                                            sidecarArtworkCandidates = sidecarArtworkCandidates,
                                        )
                                    },
                                totalDurationMs = sortedChapters.sumOf { it.durationMs },
                                chapters = sortedChapters,
                            )
                        }.sortedBy { it.title }
                }

            val totalScanTimeMs = System.currentTimeMillis() - scanStartedAt
            Log.d(
                TAG,
                "scan complete total=${totalScanTimeMs}ms books=${books.size} scannedFiles=$scannedFileCount " +
                    "extractEmbeddedChapters=${input.extractEmbeddedChapters} " +
                    "skippedFiles=$skippedFileCount errors=${errors.size} metadata=${timingStats.metadataReadTimeMs}ms " +
                    "chapters=${timingStats.chapterExtractionTimeMs}ms covers=${timingStats.coverResolutionTimeMs}ms",
            )

            ScanResult(
                books = books,
                scannedFileCount = scannedFileCount,
                skippedFileCount = skippedFileCount,
                errors = errors,
            )
        }

    fun sortChaptersForPlayback(chapters: List<Chapter>): List<Chapter> {
        val hasRealOffsets = chapters.any { it.startPositionMs > 0L }

        return if (hasRealOffsets) {
            chapters.sortedWith(
                compareBy<Chapter> { it.startPositionMs }
                    .thenBy { chapterDiscTrackSortKey(it) ?: Int.MAX_VALUE }
                    .thenBy { it.trackNumber ?: extractLeadingNumberFromTitle(it.title) ?: Int.MAX_VALUE }
                    .thenBy { it.title },
            )
        } else {
            chapters.sortedWith(
                compareBy<Chapter> { chapterDiscTrackSortKey(it) ?: Int.MAX_VALUE }
                    .thenBy { it.trackNumber ?: extractLeadingNumberFromTitle(it.title) ?: Int.MAX_VALUE }
                    .thenBy { it.title },
            )
        }
    }

    private fun parseChapter(
        file: TraversalNode,
        extension: String,
        retriever: MediaMetadataRetriever,
        sourceScanCache: MutableMap<String, SourceScanCacheEntry>,
        extractEmbeddedChapters: Boolean,
        timingStats: ScanTimingStats,
        folderContext: FolderContext,
        preferConventionalFolders: Boolean,
    ): ParsedBookRow {
        val fileUri = file.uri
        val sourceUri = fileUri.toString()
        val metadata =
            sourceScanCache
                .getOrPut(sourceUri) {
                    SourceScanCacheEntry(
                        metadata =
                            measureTimedValue(
                                onElapsed = { timingStats.metadataReadTimeMs += it },
                            ) {
                                readMetadata(fileUri, retriever)
                            },
                    )
                }.metadata

        val titleCandidate =
            chooseMetadata(
                tagValue = metadata.title,
                folderValue = null,
                filenameValue = file.name?.substringBeforeLast('.')?.normalized(),
                preferConventionalFolders = preferConventionalFolders,
            )
        val authorCandidate =
            chooseMetadata(
                tagValue = metadata.author,
                folderValue = folderContext.author,
                filenameValue = null,
                preferConventionalFolders = preferConventionalFolders,
            )
        val bookCandidate =
            chooseMetadata(
                tagValue = metadata.album,
                folderValue = folderContext.book,
                filenameValue = null,
                preferConventionalFolders = preferConventionalFolders,
            )

        val bookTitle = bookCandidate.value ?: UNKNOWN_BOOK
        val embeddedChapterCues =
            if (shouldExtractEmbeddedChapters(extractEmbeddedChapters = extractEmbeddedChapters, extension = extension)) {
                measureTimedValue(
                    onElapsed = { timingStats.chapterExtractionTimeMs += it },
                ) {
                    extractEmbeddedChapterCues(
                        fileUri = fileUri,
                        fileDurationMs = metadata.durationMs,
                    )
                }
            } else {
                emptyList()
            }

        val chapters =
            buildChaptersForFile(
                fileUri = sourceUri,
                title = titleCandidate.value ?: UNKNOWN_CHAPTER,
                durationMs = metadata.durationMs,
                trackNumber = metadata.trackNumber,
                embeddedChapterCues = embeddedChapterCues,
            )

        return ParsedBookRow(
            bookKey = folderContext.bookUri ?: "unknown_parent:$bookTitle:${authorCandidate.value ?: "unknown_author"}",
            bookTitle = bookTitle,
            author = authorCandidate.value,
            narrator = metadata.narrator,
            genre = metadata.genre,
            bookFolderUri = folderContext.bookUri,
            chapters = chapters,
        )
    }

    private fun shouldExtractEmbeddedChapters(
        extractEmbeddedChapters: Boolean,
        extension: String,
    ): Boolean = extractEmbeddedChapters && (extension == "m4b" || extension == "m4a" || extension == "mp4")

    private fun resolveCoverUri(
        book: MutableBook,
        chapters: List<Chapter>,
        retriever: MediaMetadataRetriever,
        sourceScanCache: MutableMap<String, SourceScanCacheEntry>,
        sidecarArtworkCache: MutableMap<String, String?>,
        sidecarArtworkCandidates: Map<String, List<TraversalNode>>,
    ): String? =
        findSidecarArtworkUri(book.bookFolderUri, sidecarArtworkCache, sidecarArtworkCandidates)
            ?: resolveEmbeddedArtworkUri(book, chapters, retriever, sourceScanCache)

    private fun findSidecarArtworkUri(
        bookFolderUri: String?,
        sidecarArtworkCache: MutableMap<String, String?>,
        sidecarArtworkCandidates: Map<String, List<TraversalNode>>,
    ): String? {
        val cacheKey = bookFolderUri ?: return null
        if (sidecarArtworkCache.containsKey(cacheKey)) {
            return sidecarArtworkCache[cacheKey]
        }

        val imageFiles = sidecarArtworkCandidates[cacheKey].orEmpty()
        if (imageFiles.isEmpty()) {
            sidecarArtworkCache[cacheKey] = null
            return null
        }

        val preferredMatch =
            imageFiles.firstOrNull { file ->
                file.name.normalized()?.lowercase(Locale.US) in PREFERRED_ARTWORK_FILE_NAMES
            }
        if (preferredMatch != null) {
            return preferredMatch.uri.toString().also { sidecarArtworkCache[cacheKey] = it }
        }

        return imageFiles
            .singleOrNull()
            ?.uri
            ?.toString()
            .also { sidecarArtworkCache[cacheKey] = it }
    }

    private fun resolveEmbeddedArtworkUri(
        book: MutableBook,
        chapters: List<Chapter>,
        retriever: MediaMetadataRetriever,
        sourceScanCache: MutableMap<String, SourceScanCacheEntry>,
    ): String? {
        val sourceUri = chapters.firstSourceUriOrNull() ?: return null
        sourceScanCache[sourceUri]?.cachedEmbeddedArtworkUri?.let { return it }
        val source = sourceUri.toUri()

        val embeddedArtwork =
            runCatching {
                retriever.setDataSource(context, source)
                retriever.embeddedPicture
            }.getOrNull() ?: return null

        return cacheEmbeddedArtwork(
            cacheKey = book.id,
            sourceUri = sourceUri,
            bytes = embeddedArtwork,
        )?.toUri()?.toString()?.also { cachedUri ->
            val existingEntry = sourceScanCache[sourceUri]
            if (existingEntry != null) {
                sourceScanCache[sourceUri] = existingEntry.copy(cachedEmbeddedArtworkUri = cachedUri)
            }
        }
    }

    private fun readMetadata(
        fileUri: android.net.Uri,
        retriever: MediaMetadataRetriever,
    ): ExtractedMetadata =
        runCatching {
            retriever.setDataSource(context, fileUri)
            val retrieverDurationMs =
                retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
            ExtractedMetadata(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).normalized(),
                author =
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).normalized()
                        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR).normalized()
                        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).normalized(),
                narrator = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_WRITER).normalized(),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).normalized(),
                genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).normalized(),
                trackNumber =
                    retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                        ?.substringBefore('/')
                        ?.toIntOrNull(),
                durationMs =
                    retrieverDurationMs
                        ?: readDurationFromTrackMetadata(fileUri),
            )
        }.getOrElse {
            ExtractedMetadata(durationMs = 0L)
        }

    private fun readDurationFromTrackMetadata(fileUri: android.net.Uri): Long {
        val assetFileDescriptor = context.contentResolver.openAssetFileDescriptor(fileUri, "r") ?: return 0L
        return try {
            val extractor = MediaExtractorCompat(context)
            try {
                extractor.setDataSource(assetFileDescriptor)
                (0 until extractor.getTrackCount())
                    .maxOfOrNull { trackIndex ->
                        val format = extractor.getTrackFormat(trackIndex)
                        if (format.containsKey(MediaFormat.KEY_DURATION)) {
                            format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L) / 1_000L
                        } else {
                            0L
                        }
                    } ?: 0L
            } finally {
                extractor.release()
            }
        } catch (_: Throwable) {
            0L
        } finally {
            assetFileDescriptor.close()
        }
    }

    private fun cacheEmbeddedArtwork(
        cacheKey: String,
        sourceUri: String,
        bytes: ByteArray,
    ): File? {
        val extension = artworkFileExtension(bytes)
        val artworkDirectory = File(context.filesDir, EMBEDDED_ARTWORK_DIRECTORY_NAME)
        if (!artworkDirectory.exists() && !artworkDirectory.mkdirs()) {
            return null
        }

        val targetFile = File(artworkDirectory, "${cacheSafeSegment(cacheKey)}.$extension")
        if (targetFile.exists() && targetFile.length() > 0L) {
            return targetFile
        }

        return runCatching {
            targetFile.writeBytes(bytes)
            targetFile
        }.getOrElse {
            File(artworkDirectory, "${cacheSafeSegment(sourceUri)}.$extension")
                .takeIf { fallback ->
                    runCatching {
                        fallback.writeBytes(bytes)
                        true
                    }.getOrDefault(false)
                }
        }
    }

    private fun artworkFileExtension(bytes: ByteArray): String =
        when {
            bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte() -> "png"

            bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte() -> "jpg"

            bytes.size >= 12 &&
                bytes.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()) &&
                bytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray()) -> "webp"

            else -> "jpg"
        }

    private fun cacheSafeSegment(value: String): String =
        value
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(120)

    private fun queryChildNodes(parentUri: android.net.Uri): List<TraversalNode> {
        val parentDocumentId = DocumentsContract.getDocumentId(parentUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(parentUri, parentDocumentId)
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )

        return buildList {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val documentIdIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val displayNameIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeTypeIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val documentId = cursor.getString(documentIdIndex)
                    val displayName = cursor.getString(displayNameIndex)
                    val mimeType = cursor.getString(mimeTypeIndex)
                    add(
                        TraversalNode(
                            uri = DocumentsContract.buildDocumentUriUsingTree(parentUri, documentId),
                            name = displayName,
                            mimeType = mimeType,
                            isDirectory = mimeType == DocumentsContract.Document.MIME_TYPE_DIR,
                        ),
                    )
                }
            }
        }
    }

    private fun extractEmbeddedChapterCues(
        fileUri: android.net.Uri,
        fileDurationMs: Long,
    ): List<EmbeddedChapterCue> {
        val chapterListCues = extractEmbeddedChapterCuesFromChapterList(fileUri, fileDurationMs)
        if (chapterListCues.hasUsefulChapterOffsets()) {
            Log.d(TAG, "embeddedChapters uri=${fileUri.lastPathSegment} source=chpl count=${chapterListCues.size}")
            return completeChapterDurations(chapterListCues, fileDurationMs)
        }

        val textTrackCues = extractEmbeddedChapterCuesFromTextTrack(fileUri)
        if (textTrackCues.hasUsefulChapterOffsets()) {
            Log.d(TAG, "embeddedChapters uri=${fileUri.lastPathSegment} source=text count=${textTrackCues.size}")
            return completeChapterDurations(textTrackCues, fileDurationMs)
        }

        val timelineCues = extractEmbeddedChapterCuesFromTimeline(fileUri)
        if (timelineCues.hasUsefulChapterOffsets()) {
            Log.d(TAG, "embeddedChapters uri=${fileUri.lastPathSegment} source=timeline count=${timelineCues.size}")
            return completeChapterDurations(timelineCues, fileDurationMs)
        }

        Log.d(
            TAG,
            "embeddedChapters uri=${fileUri.lastPathSegment} source=none " +
                "chpl=${chapterListCues.size} text=${textTrackCues.size} timeline=${timelineCues.size}",
        )
        return emptyList()
    }

    private fun extractEmbeddedChapterCuesFromTimeline(fileUri: android.net.Uri): List<EmbeddedChapterCue> =
        try {
            MetadataRetriever
                .Builder(context, MediaItem.fromUri(fileUri))
                .build()
                .use { retriever ->
                    val timeline = retriever.retrieveTimeline().get()
                    val periodCount = timeline.periodCount
                    if (periodCount <= 1) {
                        return emptyList()
                    }

                    val period = Timeline.Period()
                    buildList {
                        repeat(periodCount) { index ->
                            timeline.getPeriod(index, period, true)
                            val startPositionMs = period.positionInWindowUs.div(1_000L).coerceAtLeast(0L)
                            val durationMs =
                                when {
                                    period.durationUs == C.TIME_UNSET -> 0L
                                    period.durationUs < 0L -> 0L
                                    else -> period.durationUs / 1_000L
                                }
                            add(
                                EmbeddedChapterCue(
                                    title = period.id?.toString().normalized() ?: "Chapter ${index + 1}",
                                    startPositionMs = startPositionMs,
                                    durationMs = durationMs,
                                    trackNumber = index + 1,
                                ),
                            )
                        }
                    }
                }
        } catch (_: Throwable) {
            emptyList()
        }

    private fun extractEmbeddedChapterCuesFromTextTrack(fileUri: android.net.Uri): List<EmbeddedChapterCue> {
        val assetFileDescriptor = context.contentResolver.openAssetFileDescriptor(fileUri, "r") ?: return emptyList()
        return try {
            val extractor = android.media.MediaExtractor()
            try {
                extractor.setDataSource(
                    assetFileDescriptor.fileDescriptor,
                    assetFileDescriptor.startOffset,
                    assetFileDescriptor.length,
                )
                val chapterTrackIndex =
                    (0 until extractor.getTrackCount())
                        .firstOrNull { trackIndex ->
                            val trackFormat = extractor.getTrackFormat(trackIndex)
                            Log.d(
                                TAG,
                                "chapterTrack uri=${fileUri.lastPathSegment} index=$trackIndex " +
                                    "mime=${trackFormat.getString(MediaFormat.KEY_MIME)} " +
                                    "isChapter=${isChapterTrack(trackFormat)}",
                            )
                            isChapterTrack(trackFormat)
                        } ?: return emptyList()

                extractor.selectTrack(chapterTrackIndex)
                val buffer = ByteBuffer.allocate(CHAPTER_TRACK_BUFFER_BYTES)
                val cues = mutableListOf<EmbeddedChapterCue>()
                var index = 0

                do {
                    val sampleTimeUs = extractor.getSampleTime()
                    if (sampleTimeUs < 0L) {
                        break
                    }
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize <= 0) {
                        if (!extractor.advance()) break
                        continue
                    }
                    val title =
                        decodeChapterTitle(buffer, sampleSize).normalized() ?: "Chapter ${index + 1}"
                    cues +=
                        EmbeddedChapterCue(
                            title = title,
                            startPositionMs = sampleTimeUs / 1_000L,
                            durationMs = 0L,
                            trackNumber = index + 1,
                        )
                    index++
                } while (extractor.advance())

                cues
            } finally {
                extractor.release()
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            assetFileDescriptor.close()
        }
    }

    private fun extractEmbeddedChapterCuesFromChapterList(
        fileUri: android.net.Uri,
        fileDurationMs: Long,
    ): List<EmbeddedChapterCue> {
        val inputStream = context.contentResolver.openInputStream(fileUri) ?: return emptyList()
        return try {
            DataInputStream(BufferedInputStream(inputStream)).use { stream ->
                val parseResult = parseMp4ForChapterList(stream) ?: return emptyList()
                decodeChapterListAtom(
                    payload = parseResult.chapterListPayload,
                    movieTimescale = parseResult.movieTimescale,
                    fileDurationMs = fileDurationMs,
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}

internal fun buildChaptersForFile(
    fileUri: String,
    title: String,
    durationMs: Long,
    trackNumber: Int?,
    embeddedChapterCues: List<EmbeddedChapterCue>,
): List<Chapter> =
    if (embeddedChapterCues.isNotEmpty()) {
        embeddedChapterCues.mapIndexed { index, cue ->
            Chapter(
                id = "$fileUri#chapter-${index + 1}",
                title = cue.title,
                sourceUri = fileUri,
                startPositionMs = cue.startPositionMs,
                durationMs = cue.durationMs,
                trackNumber = cue.trackNumber,
            )
        }
    } else {
        listOf(
            Chapter(
                id = fileUri,
                title = title,
                sourceUri = fileUri,
                startPositionMs = 0L,
                durationMs = durationMs,
                trackNumber = trackNumber,
            ),
        )
    }

internal fun completeChapterDurations(
    cues: List<EmbeddedChapterCue>,
    fileDurationMs: Long,
): List<EmbeddedChapterCue> {
    if (cues.isEmpty()) return emptyList()

    val sorted = cues.sortedBy { it.startPositionMs }.toMutableList()
    for (index in 0 until sorted.lastIndex) {
        val current = sorted[index]
        val next = sorted[index + 1]
        if (current.durationMs <= 0L) {
            sorted[index] =
                current.copy(
                    durationMs = (next.startPositionMs - current.startPositionMs).coerceAtLeast(0L),
                )
        }
    }

    val last = sorted.last()
    if (last.durationMs <= 0L) {
        sorted[sorted.lastIndex] =
            last.copy(
                durationMs = (fileDurationMs - last.startPositionMs).coerceAtLeast(0L),
            )
    }

    return sorted
}

internal fun List<EmbeddedChapterCue>.hasUsefulChapterOffsets(): Boolean {
    if (isEmpty()) return false
    if (size == 1) return first().startPositionMs >= 0L

    val sortedOffsets = map { it.startPositionMs }.sorted()
    val hasIncreasingOffsets = sortedOffsets.zipWithNext().any { (current, next) -> next > current }
    return hasIncreasingOffsets && sortedOffsets.any { offset -> offset > 0L }
}

internal fun isChapterTrack(trackFormat: MediaFormat): Boolean {
    val mimeType = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)
    return isChapterMimeType(mimeType)
}

internal fun isChapterMimeType(mimeType: String): Boolean {
    val normalizedMimeType = mimeType.lowercase(Locale.US)
    return MimeTypes.isText(normalizedMimeType) ||
        normalizedMimeType.contains("subtitle") ||
        normalizedMimeType in
        setOf(
            "application/tx3g",
            "application/x-subrip",
            "application/mp4vtt",
            "application/vobsub",
        )
}

internal fun decodeChapterTitle(
    buffer: ByteBuffer,
    sampleSize: Int,
): String? {
    if (sampleSize <= 0) return null

    val readableSize = sampleSize.coerceAtMost(buffer.capacity())
    val readableBuffer = buffer.duplicate()
    readableBuffer.position(0)
    readableBuffer.limit(readableSize)
    val bytes = ByteArray(readableSize)
    readableBuffer.get(bytes, 0, readableSize)

    val tx3gPayload =
        if (readableSize > 2) {
            val declaredLength = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
            if (declaredLength in 1..(readableSize - 2)) {
                bytes.copyOfRange(2, 2 + declaredLength)
            } else {
                bytes
            }
        } else {
            bytes
        }

    return decodeTextPayload(tx3gPayload)
}

private fun decodeTextPayload(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return null

    val decoded =
        listOf(
            Charsets.UTF_8,
            Charsets.UTF_16BE,
            Charsets.UTF_16LE,
        ).asSequence()
            .mapNotNull { charset -> decodeWithCharset(bytes, charset) }
            .firstOrNull { text -> text.any { !it.isISOControl() } }

    return decoded?.trim()?.takeIf { it.isNotEmpty() }
}

private fun decodeWithCharset(
    bytes: ByteArray,
    charset: Charset,
): String? =
    runCatching {
        charset.decode(ByteBuffer.wrap(bytes)).toString()
    }.getOrNull()

internal fun decodeChapterListAtom(
    payload: ByteArray,
    movieTimescale: Long?,
    fileDurationMs: Long,
): List<EmbeddedChapterCue> {
    val chapterRecords =
        listOf(4, 8)
            .asSequence()
            .mapNotNull { headerBytes -> parseChapterListRecords(payload, headerBytes) }
            .maxByOrNull { records -> records.size }
            ?: return emptyList()

    val timescale =
        chooseChapterListTimescale(
            rawTimestamps = chapterRecords.map { it.rawTimestamp },
            movieTimescale = movieTimescale,
            fileDurationMs = fileDurationMs,
        )

    return chapterRecords.mapIndexed { index, record ->
        EmbeddedChapterCue(
            title = record.title.normalized() ?: "Chapter ${index + 1}",
            startPositionMs = rawTimestampToMs(record.rawTimestamp, timescale),
            durationMs = 0L,
            trackNumber = index + 1,
        )
    }
}

private fun parseChapterListRecords(
    payload: ByteArray,
    headerBytes: Int,
): List<RawChapterRecord>? {
    if (payload.size <= headerBytes) return null

    val chapterCount = payload[headerBytes].toInt() and 0xFF
    if (chapterCount <= 0) return null

    var offset = headerBytes + 1
    val records = mutableListOf<RawChapterRecord>()
    repeat(chapterCount) {
        if (offset + 9 > payload.size) return null

        val timestamp = readLongBigEndian(payload, offset)
        offset += 8
        val titleLength = payload[offset].toInt() and 0xFF
        offset += 1
        if (offset + titleLength > payload.size) return null

        val titleBytes = payload.copyOfRange(offset, offset + titleLength)
        offset += titleLength
        records +=
            RawChapterRecord(
                rawTimestamp = timestamp,
                title = decodeTextPayload(titleBytes) ?: titleBytes.decodeToString(),
            )
    }

    if (records.zipWithNext().any { (current, next) -> next.rawTimestamp < current.rawTimestamp }) {
        return null
    }

    return records
}

private fun chooseChapterListTimescale(
    rawTimestamps: List<Long>,
    movieTimescale: Long?,
    fileDurationMs: Long,
): Long {
    val candidates =
        buildList {
            add(10_000_000L)
            add(1_000L)
            movieTimescale?.takeIf { it > 0L }?.let { add(it) }
        }.distinct()

    if (fileDurationMs <= 0L) {
        return candidates.first()
    }

    return candidates.minByOrNull { timescale ->
        val lastStartMs = rawTimestampToMs(rawTimestamps.lastOrNull() ?: 0L, timescale)
        kotlin.math.abs(fileDurationMs - lastStartMs)
    } ?: 10_000_000L
}

private fun rawTimestampToMs(
    rawTimestamp: Long,
    timescale: Long,
): Long =
    if (timescale <= 0L) {
        0L
    } else {
        (rawTimestamp * 1_000L) / timescale
    }

private fun parseMp4ForChapterList(stream: DataInputStream): Mp4ChapterListParseResult? =
    readAtoms(
        stream = stream,
        bytesAvailable = Long.MAX_VALUE,
        movieTimescale = null,
    )

private fun readAtoms(
    stream: DataInputStream,
    bytesAvailable: Long,
    movieTimescale: Long?,
): Mp4ChapterListParseResult? {
    var bytesRead = 0L
    var currentMovieTimescale = movieTimescale

    while (bytesRead + MP4_ATOM_HEADER_BYTES <= bytesAvailable) {
        val atomSize = stream.readInt().toLong() and 0xFFFFFFFFL
        val atomTypeBytes = ByteArray(4)
        stream.readFully(atomTypeBytes)
        bytesRead += MP4_ATOM_HEADER_BYTES

        val atomType = atomTypeBytes.toString(Charsets.US_ASCII)
        val actualAtomSize =
            when (atomSize) {
                0L -> {
                    bytesAvailable - bytesRead + MP4_ATOM_HEADER_BYTES
                }

                1L -> {
                    val extendedSize = stream.readLong()
                    bytesRead += 8
                    extendedSize
                }

                else -> {
                    atomSize
                }
            }
        val headerBytes = if (atomSize == 1L) 16 else MP4_ATOM_HEADER_BYTES
        val payloadSize = (actualAtomSize - headerBytes).coerceAtLeast(0L)

        when (atomType) {
            "mvhd" -> {
                val payload = ByteArray(payloadSize.toInt())
                stream.readFully(payload)
                bytesRead += payloadSize
                currentMovieTimescale = parseMovieHeaderTimescale(payload) ?: currentMovieTimescale
            }

            "chpl" -> {
                val payload = ByteArray(payloadSize.toInt())
                stream.readFully(payload)
                return Mp4ChapterListParseResult(
                    movieTimescale = currentMovieTimescale,
                    chapterListPayload = payload,
                )
            }

            in MP4_CONTAINER_ATOMS -> {
                val childPayloadSize =
                    if (atomType == "meta" && payloadSize >= 4L) {
                        val versionAndFlags = ByteArray(4)
                        stream.readFully(versionAndFlags)
                        bytesRead += 4
                        payloadSize - 4L
                    } else {
                        payloadSize
                    }
                val nestedResult = readAtoms(stream, childPayloadSize, currentMovieTimescale)
                if (nestedResult != null) {
                    return nestedResult
                }
                bytesRead += childPayloadSize
            }

            else -> {
                skipFully(stream, payloadSize)
                bytesRead += payloadSize
            }
        }
    }

    return null
}

private fun parseMovieHeaderTimescale(payload: ByteArray): Long? {
    if (payload.size < 16) return null

    val version = payload[0].toInt() and 0xFF
    val timescaleOffset =
        if (version == 1) {
            20
        } else {
            12
        }
    if (payload.size < timescaleOffset + 4) return null

    return readIntBigEndian(payload, timescaleOffset).toLong() and 0xFFFFFFFFL
}

private fun readLongBigEndian(
    bytes: ByteArray,
    offset: Int,
): Long {
    var value = 0L
    repeat(8) { index ->
        value = (value shl 8) or (bytes[offset + index].toLong() and 0xFFL)
    }
    return value
}

private fun readIntBigEndian(
    bytes: ByteArray,
    offset: Int,
): Int =
    ((bytes[offset].toInt() and 0xFF) shl 24) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
        (bytes[offset + 3].toInt() and 0xFF)

private fun skipFully(
    inputStream: InputStream,
    bytesToSkip: Long,
) {
    var remaining = bytesToSkip
    while (remaining > 0L) {
        val skipped = inputStream.skip(remaining)
        if (skipped > 0L) {
            remaining -= skipped
        } else if (inputStream.read() == -1) {
            break
        } else {
            remaining--
        }
    }
}

internal fun chapterDiscTrackSortKey(chapter: Chapter): Int? {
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

internal fun extractLeadingNumberFromTitle(text: String): Int? {
    val digits = text.trimStart().takeWhile { it.isDigit() }
    return digits.toIntOrNull()
}

private fun List<Chapter>.firstSourceUriOrNull(): String? = asSequence().map { it.sourceUri }.firstOrNull()

private fun TraversalNode.isImageFile(): Boolean {
    val normalizedName = name.normalized()?.lowercase(Locale.US).orEmpty()
    return mimeType?.startsWith("image/") == true ||
        normalizedName.endsWith(".jpg") ||
        normalizedName.endsWith(".jpeg") ||
        normalizedName.endsWith(".png") ||
        normalizedName.endsWith(".webp")
}

internal fun String?.normalized(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

internal fun MutableList<ScanError>.addBounded(
    error: ScanError,
    max: Int,
) {
    if (size < max) add(error)
}

private inline fun <T> withMetadataRetriever(block: (MediaMetadataRetriever) -> T): T {
    val retriever = MediaMetadataRetriever()
    return try {
        block(retriever)
    } finally {
        retriever.release()
    }
}

private inline fun <T> measureTimedValue(
    onElapsed: (Long) -> Unit,
    block: () -> T,
): T {
    val startedAt = System.currentTimeMillis()
    return block().also {
        onElapsed(System.currentTimeMillis() - startedAt)
    }
}

private fun chooseMetadata(
    tagValue: String?,
    folderValue: String?,
    filenameValue: String?,
    preferConventionalFolders: Boolean,
): ValueWithSource {
    val normalizedTag = tagValue.normalized()
    val normalizedFolder = folderValue.normalized()
    val normalizedFile = filenameValue.normalized()

    if (preferConventionalFolders && normalizedFolder != null) {
        return ValueWithSource(normalizedFolder, MetadataSource.FOLDER)
    }
    if (normalizedTag != null) {
        return ValueWithSource(normalizedTag, MetadataSource.TAG)
    }
    if (normalizedFolder != null) {
        return ValueWithSource(normalizedFolder, MetadataSource.FOLDER)
    }
    if (normalizedFile != null) {
        return ValueWithSource(normalizedFile, MetadataSource.FILENAME)
    }
    return ValueWithSource(null, MetadataSource.UNKNOWN)
}

internal data class FolderContext(
    val author: String?,
    val book: String?,
    val bookUri: String?,
)

private data class ScanNode(
    val file: TraversalNode,
    val folderPath: List<FolderPathEntry>,
)

internal data class FolderPathEntry(
    val name: String?,
    val uri: String,
)

internal fun folderContextFromPath(folderPath: List<FolderPathEntry>): FolderContext {
    val namedFolders =
        folderPath
            .filter { it.name != null }
            .dropLastWhile { entry -> entry.name?.matches(AUXILIARY_MEDIA_FOLDER_REGEX) == true }
    val authorFolder: FolderPathEntry?
    val bookFolder: FolderPathEntry?
    when (namedFolders.size) {
        0 -> {
            authorFolder = null
            bookFolder = null
        }

        1 -> {
            authorFolder = null
            bookFolder = namedFolders[0]
        }

        2 -> {
            authorFolder = namedFolders[0]
            bookFolder = namedFolders[1]
        }

        else -> {
            authorFolder = namedFolders[1]
            bookFolder = namedFolders[2]
        }
    }
    return FolderContext(
        author = authorFolder?.name,
        book = bookFolder?.name,
        bookUri = bookFolder?.uri,
    )
}

private data class TraversalNode(
    val uri: android.net.Uri,
    val name: String?,
    val mimeType: String?,
    val isDirectory: Boolean,
)

private enum class MetadataSource {
    TAG,
    FOLDER,
    FILENAME,
    UNKNOWN,
}

private data class ValueWithSource(
    val value: String?,
    val source: MetadataSource,
)

private data class ExtractedMetadata(
    val title: String? = null,
    val author: String? = null,
    val narrator: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val trackNumber: Int? = null,
    val durationMs: Long = 0L,
)

private data class ScanTimingStats(
    var metadataReadTimeMs: Long = 0L,
    var chapterExtractionTimeMs: Long = 0L,
    var coverResolutionTimeMs: Long = 0L,
)

private data class SourceScanCacheEntry(
    val metadata: ExtractedMetadata,
    val cachedEmbeddedArtworkUri: String? = null,
)

private data class ParsedBookRow(
    val bookKey: String,
    val bookTitle: String,
    val author: String?,
    val narrator: String?,
    val genre: String?,
    val bookFolderUri: String?,
    val chapters: List<Chapter>,
)

private data class MutableBook(
    val id: String,
    val title: String,
    val author: String?,
    val narrator: String?,
    val genre: String?,
    val bookFolderUri: String?,
    val chapters: MutableList<Chapter> = mutableListOf(),
)

internal data class EmbeddedChapterCue(
    val title: String,
    val startPositionMs: Long,
    val durationMs: Long,
    val trackNumber: Int,
)

private const val CHAPTER_TRACK_BUFFER_BYTES = 8 * 1024
private const val MP4_ATOM_HEADER_BYTES = 8L
private const val EMBEDDED_ARTWORK_DIRECTORY_NAME = "audiobook_artwork"
private val MP4_CONTAINER_ATOMS = setOf("moov", "udta", "trak", "mdia", "minf", "stbl", "meta")
private val DISC_TRACK_REGEX = Regex("""[dD](\d+)[^\d]?[tT](\d+)""")
private val AUXILIARY_MEDIA_FOLDER_REGEX = Regex("""(?i)^(disc|disk|cd|part|volume|vol)[ _.-]*\d+$""")
private val PREFERRED_ARTWORK_FILE_NAMES =
    setOf(
        "cover.jpg",
        "cover.jpeg",
        "cover.png",
        "folder.jpg",
        "folder.jpeg",
        "folder.png",
        "front.jpg",
        "front.jpeg",
        "front.png",
    )

private data class RawChapterRecord(
    val rawTimestamp: Long,
    val title: String,
)

private class Mp4ChapterListParseResult(
    val movieTimescale: Long?,
    val chapterListPayload: ByteArray,
)
