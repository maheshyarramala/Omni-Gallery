package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class GalleryFastScrollerTest {

    @Test
    fun fastScrollFractionToIndexClampsAndHandlesSmallLists() {
        assertEquals(0, fastScrollFractionToIndex(0f, 0))
        assertEquals(0, fastScrollFractionToIndex(0.75f, 1))
        assertEquals(0, fastScrollFractionToIndex(-0.5f, 100))
        assertEquals(0, fastScrollFractionToIndex(0f, 100))
        assertEquals(50, fastScrollFractionToIndex(0.5f, 101))
        assertEquals(99, fastScrollFractionToIndex(1f, 100))
        assertEquals(99, fastScrollFractionToIndex(2.5f, 100))
    }

    @Test
    fun formatFastScrollDateLabelFormatsRelativeAndHistoricalDates() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.JULY, 15, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val earlierSameYear = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 4, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val previousYear = Calendar.getInstance().apply {
            set(2024, Calendar.DECEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        assertEquals("", formatFastScrollDateLabel(0L, now.timeInMillis))
        assertEquals("", formatFastScrollDateLabel(-100L, now.timeInMillis))
        assertEquals("Today", formatFastScrollDateLabel(now.timeInMillis, now.timeInMillis))
        assertEquals("Yesterday", formatFastScrollDateLabel(yesterday.timeInMillis, now.timeInMillis))
        assertEquals("Mar 4", formatFastScrollDateLabel(earlierSameYear.timeInMillis, now.timeInMillis))
        assertEquals("Dec 2024", formatFastScrollDateLabel(previousYear.timeInMillis, now.timeInMillis))
    }
}
