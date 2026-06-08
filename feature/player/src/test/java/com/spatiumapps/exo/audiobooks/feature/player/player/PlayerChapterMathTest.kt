package com.spatiumapps.exo.audiobooks.feature.player.player

import com.spatiumapps.exo.audiobooks.core.model.Chapter
import com.spatiumapps.exo.audiobooks.feature.player.presentation.resolveChapterForPosition
import org.junit.Test
import org.junit.Assert.assertEquals

class PlayerChapterMathTest {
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
