package com.spatiumapps.exo.audiobooks.core.storage

import com.spatiumapps.exo.audiobooks.core.model.Chapter
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidLibraryScannerUtilsTest {
    @Test
    fun `folder context supports selecting library root`() {
        val context =
            folderContextFromPath(
                listOf(
                    folder("Audiobooks"),
                    folder("Andy Weir"),
                    folder("Project Hail Mary"),
                ),
            )

        assertEquals("Andy Weir", context.author)
        assertEquals("Project Hail Mary", context.book)
    }

    @Test
    fun `folder context supports selecting author root`() {
        val context =
            folderContextFromPath(
                listOf(
                    folder("Andy Weir"),
                    folder("Project Hail Mary"),
                ),
            )

        assertEquals("Andy Weir", context.author)
        assertEquals("Project Hail Mary", context.book)
    }

    @Test
    fun `folder context supports selecting book root and nested disc`() {
        val bookContext = folderContextFromPath(listOf(folder("Project Hail Mary")))
        val libraryNestedContext =
            folderContextFromPath(
                listOf(
                    folder("Audiobooks"),
                    folder("Andy Weir"),
                    folder("Project Hail Mary"),
                    folder("Disc 1"),
                ),
            )
        val authorNestedContext =
            folderContextFromPath(
                listOf(
                    folder("Andy Weir"),
                    folder("Project Hail Mary"),
                    folder("CD 1"),
                ),
            )
        val bookNestedContext =
            folderContextFromPath(
                listOf(
                    folder("Project Hail Mary"),
                    folder("Part 1"),
                ),
            )

        assertNull(bookContext.author)
        assertEquals("Project Hail Mary", bookContext.book)
        assertEquals("Andy Weir", libraryNestedContext.author)
        assertEquals("Project Hail Mary", libraryNestedContext.book)
        assertEquals("Andy Weir", authorNestedContext.author)
        assertEquals("Project Hail Mary", authorNestedContext.book)
        assertNull(bookNestedContext.author)
        assertEquals("Project Hail Mary", bookNestedContext.book)
    }

    @Test
    fun normalized_trimsAndNullsBlankStrings() {
        assertEquals("Author", "  Author  ".normalized())
        assertNull("   ".normalized())
        assertNull(null.normalized())
    }

    @Test
    fun extractLeadingNumberFromTitle_parsesOnlyLeadingDigits() {
        assertEquals(1, extractLeadingNumberFromTitle("01 - Chapter One"))
        assertEquals(42, extractLeadingNumberFromTitle("   42 Finale"))
        assertNull(extractLeadingNumberFromTitle("Chapter 12"))
        assertNull(extractLeadingNumberFromTitle("No Number"))
    }

    @Test
    fun chapterDiscTrackSortKey_parses_disc_track_from_title() {
        val chapter =
            Chapter(
                id = "id",
                title = "D8T12",
                sourceUri = "content://library/D8T12.mp3",
                startPositionMs = 0L,
                durationMs = 1_000L,
                trackNumber = null,
            )

        assertEquals(8_012, chapterDiscTrackSortKey(chapter))
    }

    @Test
    fun addBounded_capsErrorListAtMax() {
        val errors = mutableListOf<ScanError>()
        repeat(5) { index ->
            errors.addBounded(ScanError("path-$index", "error-$index"), max = 3)
        }

        assertEquals(3, errors.size)
        assertEquals("path-0", errors[0].path)
        assertEquals("path-2", errors[2].path)
    }

    @Test
    fun buildChaptersForFile_usesEmbeddedChapterOffsets() {
        val chapters =
            buildChaptersForFile(
                fileUri = "content://library/book.m4b",
                title = "Fallback Title",
                durationMs = 9_000L,
                trackNumber = 1,
                embeddedChapterCues =
                    listOf(
                        EmbeddedChapterCue(
                            title = "Chapter 1",
                            startPositionMs = 0L,
                            durationMs = 3_000L,
                            trackNumber = 1,
                        ),
                        EmbeddedChapterCue(
                            title = "Chapter 2",
                            startPositionMs = 3_000L,
                            durationMs = 3_500L,
                            trackNumber = 2,
                        ),
                        EmbeddedChapterCue(
                            title = "Chapter 3",
                            startPositionMs = 6_500L,
                            durationMs = 2_500L,
                            trackNumber = 3,
                        ),
                    ),
            )

        assertEquals(3, chapters.size)
        assertEquals("content://library/book.m4b#chapter-1", chapters[0].id)
        assertEquals(0L, chapters[0].startPositionMs)
        assertEquals(3_500L, chapters[1].durationMs)
        assertEquals(6_500L, chapters[2].startPositionMs)
        assertTrue(chapters.all { it.sourceUri == "content://library/book.m4b" })
    }

    @Test
    fun buildChaptersForFile_fallsBackToSingleChapterWhenNoEmbeddedChaptersExist() {
        val chapters =
            buildChaptersForFile(
                fileUri = "content://library/book.mp3",
                title = "Fallback Title",
                durationMs = 12_345L,
                trackNumber = 7,
                embeddedChapterCues = emptyList(),
            )

        assertEquals(1, chapters.size)
        assertEquals("content://library/book.mp3", chapters.single().id)
        assertEquals("Fallback Title", chapters.single().title)
        assertEquals(0L, chapters.single().startPositionMs)
        assertEquals(12_345L, chapters.single().durationMs)
        assertEquals(7, chapters.single().trackNumber)
    }

    @Test
    fun completeChapterDurations_backfillsMissingDurationsFromNeighborOffsets() {
        val completed =
            completeChapterDurations(
                cues =
                    listOf(
                        EmbeddedChapterCue("Chapter 1", startPositionMs = 0L, durationMs = 0L, trackNumber = 1),
                        EmbeddedChapterCue("Chapter 2", startPositionMs = 4_000L, durationMs = 0L, trackNumber = 2),
                        EmbeddedChapterCue("Chapter 3", startPositionMs = 9_000L, durationMs = 0L, trackNumber = 3),
                    ),
                fileDurationMs = 15_000L,
            )

        assertEquals(4_000L, completed[0].durationMs)
        assertEquals(5_000L, completed[1].durationMs)
        assertEquals(6_000L, completed[2].durationMs)
    }

    @Test
    fun hasUsefulChapterOffsets_returnsFalse_whenAllEmbeddedOffsetsAreZero() {
        val cues =
            listOf(
                EmbeddedChapterCue("Chapter 1", startPositionMs = 0L, durationMs = 1_000L, trackNumber = 1),
                EmbeddedChapterCue("Chapter 2", startPositionMs = 0L, durationMs = 1_000L, trackNumber = 2),
                EmbeddedChapterCue("Chapter 3", startPositionMs = 0L, durationMs = 1_000L, trackNumber = 3),
            )

        assertEquals(false, cues.hasUsefulChapterOffsets())
    }

    @Test
    fun hasUsefulChapterOffsets_returnsTrue_whenEmbeddedOffsetsAdvance() {
        val cues =
            listOf(
                EmbeddedChapterCue("Chapter 1", startPositionMs = 0L, durationMs = 4_000L, trackNumber = 1),
                EmbeddedChapterCue("Chapter 2", startPositionMs = 4_000L, durationMs = 5_000L, trackNumber = 2),
                EmbeddedChapterCue("Chapter 3", startPositionMs = 9_000L, durationMs = 6_000L, trackNumber = 3),
            )

        assertTrue(cues.hasUsefulChapterOffsets())
    }

    @Test
    fun `chapter track recognizes QuickTime tx3g mime type`() {
        assertTrue(isChapterMimeType("application/x-quicktime-tx3g"))
    }

    @Test
    fun decodeChapterListAtom_parsesChapterListTitlesAndOffsets() {
        val payload =
            byteArrayOf(
                0x00,
                0x00,
                0x00,
                0x00,
                0x02,
                0x00,
                0x00,
                0x00,
                0x00,
                0x00,
                0x00,
                0x00,
                0x00,
                0x09,
            ) + "Chapter 1".toByteArray() +
                byteArrayOf(
                    0x00,
                    0x00,
                    0x00,
                    0x00,
                    0x00,
                    0x00.toByte(),
                    0xBB.toByte(),
                    0x80.toByte(),
                    0x09,
                ) + "Chapter 2".toByteArray()

        val cues =
            decodeChapterListAtom(
                payload = payload,
                movieTimescale = 1_000L,
                fileDurationMs = 120_000L,
            )

        assertEquals(2, cues.size)
        assertEquals("Chapter 1", cues[0].title)
        assertEquals(0L, cues[0].startPositionMs)
        assertEquals("Chapter 2", cues[1].title)
        assertEquals(48_000L, cues[1].startPositionMs)
    }

    @Test
    fun decodeChapterTitle_readsTx3gLengthPrefixedText() {
        val payload = byteArrayOf(0x00, 0x09) + "Chapter 7".toByteArray()

        val title = decodeChapterTitle(java.nio.ByteBuffer.wrap(payload), payload.size)

        assertEquals("Chapter 7", title)
    }

    private fun folder(name: String): FolderPathEntry =
        FolderPathEntry(
            name = name,
            uri = "content://library/$name",
        )
}
