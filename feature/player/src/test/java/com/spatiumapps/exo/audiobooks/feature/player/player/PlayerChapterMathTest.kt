package com.spatiumapps.exo.audiobooks.feature.player.player

import com.spatiumapps.exo.audiobooks.core.model.AudiobookPlaybackPreferences
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import com.spatiumapps.exo.audiobooks.core.model.PlaybackPositionFormat
import com.spatiumapps.exo.audiobooks.core.preferences.model.UserPreferences
import com.spatiumapps.exo.audiobooks.feature.player.presentation.calculateBookPosition
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolveChapterForBookPosition
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolveChapterForPosition
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolveEffectivePlaybackPreferences
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolvePositionWithinChapter
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolvePreferredAudiobookId
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolveRestoredChapterPosition
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolveResumeChapter
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerChapterMathTest {
    @Test
    fun `legacy chapter relative progress restores without subtracting earlier chapters`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 12_000L),
            )

        val position =
            resolveRestoredChapterPosition(
                chapters = chapters,
                chapterId = "chapter-2",
                savedPositionMs = 3_000L,
                positionFormat = PlaybackPositionFormat.CHAPTER_RELATIVE,
            )

        assertEquals(3_000L, position)
    }

    @Test
    fun `unknown chapter duration does not discard book relative progress`() {
        val chapters = listOf(chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 0L))

        val position =
            resolveRestoredChapterPosition(
                chapters = chapters,
                chapterId = "chapter-1",
                savedPositionMs = 3_000L,
                positionFormat = PlaybackPositionFormat.BOOK_RELATIVE,
            )

        assertEquals(3_000L, position)
    }

    @Test
    fun `calculateBookPosition includes completed multi file chapters`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 12_000L),
            )

        val position = calculateBookPosition(chapters, "chapter-2", 3_000L)

        assertEquals(13_000L, position)
    }

    @Test
    fun `book position restores chapter and relative position`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 10_000L, durationMs = 12_000L),
            )

        val chapter = resolveChapterForBookPosition(chapters, 13_000L)
        val chapterPosition = resolvePositionWithinChapter(chapters, chapter?.id, 13_000L)

        assertEquals("chapter-2", chapter?.id)
        assertEquals(3_000L, chapterPosition)
    }

    @Test
    fun `new book with unknown chapter durations starts at first chapter`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 0L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 0L),
                chapter(id = "chapter-3", startPositionMs = 0L, durationMs = 0L),
            )

        val chapter = resolveChapterForBookPosition(chapters, bookPositionMs = 0L)

        assertEquals("chapter-1", chapter?.id)
    }

    @Test
    fun `shouldSeekToPreviousChapter returns true near chapter start`() {
        val shouldGoToPrevious =
            shouldSeekToPreviousChapter(
                positionWithinChapterMs = 4_000L,
                thresholdMs = 5_000L,
            )

        assertEquals(true, shouldGoToPrevious)
    }

    @Test
    fun `shouldSeekToPreviousChapter returns false after threshold`() {
        val shouldGoToPrevious =
            shouldSeekToPreviousChapter(
                positionWithinChapterMs = 6_000L,
                thresholdMs = 5_000L,
            )

        assertEquals(false, shouldGoToPrevious)
    }

    @Test
    fun `computeSingleSourceSeekPosition seeks backward across chapter boundaries`() {
        val targetPositionMs =
            computeSingleSourceSeekPosition(
                currentPositionMs = 35_000L,
                deltaMs = -30_000L,
                durationMs = 120_000L,
            )

        assertEquals(5_000L, targetPositionMs)
    }

    @Test
    fun `computeSingleSourceSeekPosition clamps to file duration`() {
        val targetPositionMs =
            computeSingleSourceSeekPosition(
                currentPositionMs = 110_000L,
                deltaMs = 30_000L,
                durationMs = 120_000L,
            )

        assertEquals(120_000L, targetPositionMs)
    }

    @Test
    fun `resolveChapterForPosition returns chapter containing absolute position`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 10_000L, durationMs = 12_000L),
                chapter(id = "chapter-3", startPositionMs = 22_000L, durationMs = 8_000L),
            )

        val chapter = resolveChapterForPosition(chapters = chapters, absolutePositionMs = 18_000L)

        assertEquals("chapter-2", chapter?.id)
    }

    @Test
    fun `resolveChapterForPosition supports restarting current chapter from absolute position`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 10_000L, durationMs = 12_000L),
                chapter(id = "chapter-3", startPositionMs = 22_000L, durationMs = 8_000L),
            )

        val chapter = resolveChapterForPosition(chapters = chapters, absolutePositionMs = 24_500L)

        assertEquals("chapter-3", chapter?.id)
        assertEquals(22_000L, chapter?.startPositionMs)
    }

    @Test
    fun `resolveChapterForPosition returns first chapter when all files have zero offsets`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 12_000L),
                chapter(id = "chapter-3", startPositionMs = 0L, durationMs = 8_000L),
            )

        val chapter = resolveChapterForPosition(chapters = chapters, absolutePositionMs = 0L)

        assertEquals("chapter-1", chapter?.id)
    }

    @Test
    fun `single source snapshot uses first chapter when all offsets are unknown`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 0L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 0L),
                chapter(id = "chapter-3", startPositionMs = 0L, durationMs = 0L),
            )

        val chapter = resolveSingleSourceChapter(chapters, positionMs = 0L)

        assertEquals("chapter-1", chapter?.id)
    }

    @Test
    fun `zero position ignores stale final chapter when all durations are unknown`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 0L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 0L),
                chapter(id = "chapter-3", startPositionMs = 0L, durationMs = 0L),
            )

        val chapter =
            resolveResumeChapter(
                chapters = chapters,
                progressChapterId = "chapter-3",
                absolutePositionMs = 0L,
            )

        assertEquals("chapter-1", chapter?.id)
    }

    @Test
    fun `resolveResumeChapter prefers saved chapter id for multi file books`() {
        val chapters =
            listOf(
                chapter(id = "chapter-1", startPositionMs = 0L, durationMs = 10_000L),
                chapter(id = "chapter-2", startPositionMs = 0L, durationMs = 12_000L),
                chapter(id = "chapter-3", startPositionMs = 0L, durationMs = 8_000L),
            )

        val chapter =
            resolveResumeChapter(
                chapters = chapters,
                progressChapterId = "chapter-2",
                absolutePositionMs = 5_000L,
            )

        assertEquals("chapter-2", chapter?.id)
    }

    @Test
    fun `resolvePreferredAudiobookId prefers explicit selection over saved and recent`() {
        val audiobookId =
            resolvePreferredAudiobookId(
                selectedAudiobookId = "selected-book",
                savedAudiobookId = "saved-book",
                recentAudiobookId = "recent-book",
            )

        assertEquals("selected-book", audiobookId)
    }

    @Test
    fun `resolvePreferredAudiobookId prefers saved book over recent fallback`() {
        val audiobookId =
            resolvePreferredAudiobookId(
                selectedAudiobookId = null,
                savedAudiobookId = "saved-book",
                recentAudiobookId = "recent-book",
            )

        assertEquals("saved-book", audiobookId)
    }

    @Test
    fun `resolveEffectivePlaybackPreferences uses per book speed override`() {
        val effectivePreferences =
            resolveEffectivePlaybackPreferences(
                globalPreferences =
                    UserPreferences(
                        playbackSpeed = 1.25f,
                        seekBackIncrementMs = 10_000L,
                        seekForwardIncrementMs = 30_000L,
                        previousChapterThresholdMs = 5_000L,
                    ),
                audiobookPlaybackPreferences =
                    AudiobookPlaybackPreferences(
                        audiobookId = "book-1",
                        playbackSpeed = 1.5f,
                    ),
            )

        assertEquals(1.5f, effectivePreferences.playbackSpeed)
        assertEquals(10_000L, effectivePreferences.seekBackIncrementMs)
    }

    private fun chapter(
        id: String,
        startPositionMs: Long,
        durationMs: Long,
    ): Chapter =
        Chapter(
            id = id,
            title = id,
            sourceUri = "content://book/$id",
            startPositionMs = startPositionMs,
            durationMs = durationMs,
            trackNumber = 1,
        )
}
