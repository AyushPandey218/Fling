package com.fling.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionTest {
    @Test fun selectionTitles() {
        assertEquals("", Selection(emptyList()).title)
        assertEquals("घर.pdf", Selection(listOf("घर.pdf")).title)
        assertEquals("2 files", Selection(listOf("a", "a")).title)
    }

    @Test fun providerLabels() {
        assertEquals("Unnamed file", displayName(null))
        assertEquals("Unnamed file", displayName("  "))
        assertEquals("a.jpg", displayName("a\n\u202E.jpg"))
    }
}
