package com.spatiumapps.exo.audiobooks.core.storage

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

class AndroidLibraryScanner(
    private val context: Context,
) : LibraryScanner {
    private companion object {
        const val MAX_SCAN_ERRORS = 500
        const val UNKNOWN_BOOK = "Unknown book"
        const val UNKNOWN_CHAPTER = "Unknown chapter"
    }

    override suspend fun scan(input: ScanInput): ScanResult =
        withContext(Dispatchers.IO) {
            val validExtensions = input.includeExtensions.map { it.lowercase(Locale.US) }.toSet()
            val booksByKey = linkedMapOf<String, MutableBook>()
            val seenChapterUris = hashSetOf<String>()
            val errors = mutableListOf<ScanError>()
            var scannedFileCount = 0
            var skippedFileCount = 0
            val coroutineContext = currentCoroutineContext()

            withMetadataRetriever { retriever ->
                input.roots.forEach { rootUriString ->
                    val root = DocumentFile.fromTreeUri(context, rootUriString.toUri())
                    if (root == null || !root.exists()) {
                        errors.addBounded(ScanError(rootUriString, "Invalid or inaccessible tree URI"), MAX_SCAN_ERRORS)
                        return@forEach
                    }

                    val stack = ArrayDeque<ScanNode>()
                    stack.add(ScanNode(root, FolderContext(author = null, book = null, bookUri = null)))

                    while (stack.isNotEmpty()) {
                        coroutineContext.ensureActive()
                        val (node, currentFolderContext) = stack.removeLast()

                        if (node.isDirectory) {
                            val children =
                                runCatching { node.listFiles() }
                                    .getOrElse { throwable ->
                                        errors.addBounded(
                                            ScanError(node.uri.toString(), throwable.message ?: "Failed to list directory"),
                                            MAX_SCAN_ERRORS,
                                        )
                                        emptyArray()
                                    }
                            val childrenContext =
                                if (currentFolderContext.author == null) {
                                    FolderContext(author = node.name?.normalized(), book = null, bookUri = null)
                                } else {
                                    FolderContext(
                                        author = currentFolderContext.author,
                                        book = node.name?.normalized(),
                                        bookUri = node.uri.toString(),
                                    )
                                }
                            children.forEach { stack.add(ScanNode(it, childrenContext)) }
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
                                parseChapter(
                                    file = node,
                                    retriever = retriever,
                                    folderContext = currentFolderContext,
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
                                    )
                                }
                            book.chapters += parseResult.chapter
                        }
                    }
                }
            }

            val books =
                booksByKey.values
                    .map { book ->
                        val sortedChapters =
                            book.chapters.sortedWith(
                                compareBy<Chapter> { it.trackNumber ?: extractLeadingNumberFromTitle(it.title) ?: Int.MAX_VALUE }
                                    .thenBy { it.title },
                            )
                        Audiobook(
                            id = book.id,
                            title = book.title,
                            author = book.author,
                            narrator = book.narrator,
                            genre = book.genre,
                            totalDurationMs = sortedChapters.sumOf { it.durationMs },
                            chapters = sortedChapters,
                        )
                    }.sortedBy { it.title }

            ScanResult(
                books = books,
                scannedFileCount = scannedFileCount,
                skippedFileCount = skippedFileCount,
                errors = errors,
            )
        }

    private fun parseChapter(
        file: DocumentFile,
        retriever: MediaMetadataRetriever,
        folderContext: FolderContext,
        preferConventionalFolders: Boolean,
    ): ChapterRow {
        val fileUri = file.uri
        val metadata =
            runCatching {
                retriever.setDataSource(context, fileUri)
                ExtractedMetadata(
                    title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).normalized(),
                    author = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR).normalized(),
                    narrator = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_WRITER).normalized(),
                    album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).normalized(),
                    genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).normalized(),
                    trackNumber =
                        retriever
                            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                            ?.substringBefore('/')
                            ?.toIntOrNull(),
                    durationMs =
                        retriever
                            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L,
                )
            }.getOrElse {
                ExtractedMetadata(durationMs = 0L)
            }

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

        val chapterTitle = titleCandidate.value ?: UNKNOWN_CHAPTER
        val bookTitle = bookCandidate.value ?: UNKNOWN_BOOK

        return ChapterRow(
            bookKey = folderContext.bookUri ?: "unknown_parent:$bookTitle:${authorCandidate.value ?: "unknown_author"}",
            bookTitle = bookTitle,
            author = authorCandidate.value,
            narrator = metadata.narrator,
            genre = metadata.genre,
            chapter =
                Chapter(
                    id = fileUri.toString(),
                    title = chapterTitle,
                    sourceUri = fileUri.toString(),
                    durationMs = metadata.durationMs,
                    trackNumber = metadata.trackNumber,
                ),
        )
    }
}

internal fun extractLeadingNumberFromTitle(text: String): Int? {
    val digits = text.trimStart().takeWhile { it.isDigit() }
    return digits.toIntOrNull()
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

private data class FolderContext(
    val author: String?,
    val book: String?,
    val bookUri: String?,
)

private data class ScanNode(
    val file: DocumentFile,
    val context: FolderContext,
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

private data class ChapterRow(
    val bookKey: String,
    val bookTitle: String,
    val author: String?,
    val narrator: String?,
    val genre: String?,
    val chapter: Chapter,
)

private data class MutableBook(
    val id: String,
    val title: String,
    val author: String?,
    val narrator: String?,
    val genre: String?,
    val chapters: MutableList<Chapter> = mutableListOf(),
)
