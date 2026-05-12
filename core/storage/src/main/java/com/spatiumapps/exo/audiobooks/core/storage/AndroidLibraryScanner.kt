package com.spatiumapps.exo.audiobooks.core.storage

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

class AndroidLibraryScanner(
    private val context: Context
) : LibraryScanner {
    private companion object {
        const val MAX_SCAN_ERRORS = 500
    }

    override suspend fun scan(input: ScanInput): ScanResult = withContext(Dispatchers.IO) {
        val validExtensions = input.includeExtensions.map { it.lowercase(Locale.US) }.toSet()
        val booksByKey = linkedMapOf<String, MutableBook>()
        val seenChapterUris = hashSetOf<String>()
        val errors = mutableListOf<ScanError>()
        var scannedFileCount = 0
        var skippedFileCount = 0
        val coroutineContext = currentCoroutineContext()

        input.roots.forEach { rootUriString ->
            val root = DocumentFile.fromTreeUri(context, rootUriString.toUri())
            if (root == null || !root.exists()) {
                errors.addBounded(ScanError(rootUriString, "Invalid or inaccessible tree URI"), MAX_SCAN_ERRORS)
                return@forEach
            }

            val stack = ArrayDeque<DocumentFile>()
            stack.add(root)

            while (stack.isNotEmpty()) {
                coroutineContext.ensureActive()
                val node = stack.removeLast()
                if (!node.exists()) continue

                if (node.isDirectory) {
                    val children = runCatching { node.listFiles() }
                        .getOrElse { throwable ->
                            errors.addBounded(
                                ScanError(node.uri.toString(), throwable.message ?: "Failed to list directory"),
                                MAX_SCAN_ERRORS
                            )
                            emptyArray()
                        }
                    children.forEach { stack.add(it) }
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

                val parseResult = runCatching { parseChapter(node) }
                    .getOrElse { throwable ->
                        errors.addBounded(
                            ScanError(node.uri.toString(), throwable.message ?: "Failed to parse metadata"),
                            MAX_SCAN_ERRORS
                        )
                        null
                    }

                if (parseResult != null) {
                    val book = booksByKey.getOrPut(parseResult.bookKey) {
                        MutableBook(
                            id = parseResult.bookKey,
                            title = parseResult.bookTitle,
                            author = parseResult.author,
                            narrator = parseResult.narrator,
                            genre = parseResult.genre
                        )
                    }
                    book.chapters += parseResult.chapter
                }
            }
        }

        val books = booksByKey.values
            .map { book ->
                val sortedChapters = book.chapters.sortedWith(
                    compareBy<Chapter> { it.trackNumber ?: extractLeadingNumberFromTitle(it.title) ?: Int.MAX_VALUE }
                        .thenBy { it.title }
                )
                Audiobook(
                    id = book.id,
                    title = book.title,
                    author = book.author,
                    narrator = book.narrator,
                    genre = book.genre,
                    totalDurationMs = sortedChapters.sumOf { it.durationMs },
                    chapters = sortedChapters
                )
            }
            .sortedBy { it.title }

        ScanResult(
            books = books,
            scannedFileCount = scannedFileCount,
            skippedFileCount = skippedFileCount,
            errors = errors
        )
    }

    private fun parseChapter(file: DocumentFile): ChapterRow {
        val fileUri = file.uri
        val metadata = withMetadataRetriever { retriever ->
            runCatching {
                retriever.setDataSource(context, fileUri)
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).normalized()
                val author = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR).normalized()
                val narrator = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_WRITER).normalized()
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).normalized()
                val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).normalized()
                val trackRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                val durationRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ExtractedMetadata(
                    title = title,
                    author = author,
                    narrator = narrator,
                    album = album,
                    genre = genre,
                    trackNumber = trackRaw?.substringBefore('/')?.toIntOrNull(),
                    durationMs = durationRaw?.toLongOrNull() ?: 0L
                )
            }.getOrElse {
                ExtractedMetadata(durationMs = 0L)
            }
        }

        val parentFolderName = file.parentFile?.name.orEmpty()
        val chapterTitle = metadata.title ?: file.name?.substringBeforeLast('.') ?: "Unknown chapter"
        val bookTitle = metadata.album ?: parentFolderName.ifBlank { "Unknown book" }

        return ChapterRow(
            bookKey = file.parentFile?.uri?.toString() ?: "root:${bookTitle}",
            bookTitle = bookTitle,
            author = metadata.author,
            narrator = metadata.narrator,
            genre = metadata.genre,
            chapter = Chapter(
                id = fileUri.toString(),
                title = chapterTitle,
                sourceUri = fileUri.toString(),
                durationMs = metadata.durationMs,
                trackNumber = metadata.trackNumber
            )
        )
    }

}

internal fun extractLeadingNumberFromTitle(text: String): Int? {
    val digits = text.trimStart().takeWhile { it.isDigit() }
    return digits.toIntOrNull()
}

internal fun String?.normalized(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

internal fun MutableList<ScanError>.addBounded(error: ScanError, max: Int) {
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

private data class ExtractedMetadata(
    val title: String? = null,
    val author: String? = null,
    val narrator: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val trackNumber: Int? = null,
    val durationMs: Long = 0L
)

private data class ChapterRow(
    val bookKey: String,
    val bookTitle: String,
    val author: String?,
    val narrator: String?,
    val genre: String?,
    val chapter: Chapter
)

private data class MutableBook(
    val id: String,
    val title: String,
    val author: String?,
    val narrator: String?,
    val genre: String?,
    val chapters: MutableList<Chapter> = mutableListOf()
)
