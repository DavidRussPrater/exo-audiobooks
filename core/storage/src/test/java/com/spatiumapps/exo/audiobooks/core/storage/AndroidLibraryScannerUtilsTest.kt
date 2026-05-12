package com.spatiumapps.exo.audiobooks.core.storage

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull


class AndroidLibraryScannerUtilsTest {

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
    fun addBounded_capsErrorListAtMax() {
        val errors = mutableListOf<ScanError>()
        repeat(5) { index ->
            errors.addBounded(ScanError("path-$index", "error-$index"), max = 3)
        }

        assertEquals(3, errors.size)
        assertEquals("path-0", errors[0].path)
        assertEquals("path-2", errors[2].path)
    }
}
