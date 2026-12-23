package com.muvi.feature.video

import com.muvi.core.common.SortPreferences
import com.muvi.core.common.naturalNameCompare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SortPreferencesTest {
    @Test fun savedSortIsRestored() {
        val valid = setOf("NEWEST", "NAME_AZ", "NAME_ZA")
        assertEquals("NAME_AZ", SortPreferences.resolve("NAME_AZ", valid, "NEWEST"))
    }

    @Test fun missingOrUnknownSortFallsBackToDefault() {
        val valid = setOf("NEWEST", "NAME_AZ")
        assertEquals("NEWEST", SortPreferences.resolve(null, valid, "NEWEST"))
        assertEquals("NEWEST", SortPreferences.resolve("BOGUS", valid, "NEWEST"))
    }

    @Test fun episodesSortInNaturalOrder() {
        val names = listOf("Show E10", "Show E2", "Show E1", "Show E02x", "Another E3")
        val sorted = names.sortedWith { a, b -> naturalNameCompare(a, b) }
        assertEquals(listOf("Another E3", "Show E1", "Show E2", "Show E02x", "Show E10"), sorted)
    }

    @Test fun naturalCompareIsCaseInsensitive() {
        assertTrue(naturalNameCompare("apple 2", "Banana 10") < 0)
        assertEquals(0, naturalNameCompare("Same E1", "same e1"))
    }
}
