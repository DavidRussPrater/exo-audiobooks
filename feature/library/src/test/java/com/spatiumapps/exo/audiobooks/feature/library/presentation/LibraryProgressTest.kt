package com.spatiumapps.exo.audiobooks.feature.library.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryProgressTest {
    @Test
    fun `progress percentage uses full audiobook duration`() {
        val percentage =
            calculateProgressPercentage(
                positionMs = 90_000L,
                durationMs = 360_000L,
            )

        assertEquals(0.25f, percentage)
    }

    @Test
    fun `progress percentage is unavailable when duration is unknown`() {
        val percentage =
            calculateProgressPercentage(
                positionMs = 90_000L,
                durationMs = 0L,
            )

        assertNull(percentage)
    }

    @Test
    fun `progress percentage is clamped to completed range`() {
        val percentage =
            calculateProgressPercentage(
                positionMs = 400_000L,
                durationMs = 360_000L,
            )

        assertEquals(1f, percentage)
    }
}
