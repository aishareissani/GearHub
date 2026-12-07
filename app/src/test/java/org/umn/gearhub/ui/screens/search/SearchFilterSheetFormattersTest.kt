package org.umn.gearhub.ui.screens.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.umn.gearhub.util.formatDate
import org.umn.gearhub.util.formatDateRange
import java.time.LocalDate

class SearchFilterSheetFormattersTest {

    @Test
    fun formatShortRupiahAbbreviatesThousandsAndMillions() {
        assertEquals("Rp100rb", formatShortRupiah(100_000))
        assertEquals("Rp250rb", formatShortRupiah(250_000))
        assertEquals("Rp1jt", formatShortRupiah(1_000_000))
        assertEquals("Rp1.250.000", formatShortRupiah(1_250_000))
        assertEquals("Rp75.500", formatShortRupiah(75_500))
    }

    @Test
    fun customDateLabelFormatsSingleDayAndRange() {
        val start = LocalDate.of(2026, 12, 8)
        val end = LocalDate.of(2026, 12, 10)

        assertNull(customDateLabel(null, null))
        assertEquals(formatDate(start), customDateLabel(start, null))
        assertEquals(formatDate(start), customDateLabel(start, start))
        assertEquals(formatDateRange(start, end), customDateLabel(start, end))
    }
}
