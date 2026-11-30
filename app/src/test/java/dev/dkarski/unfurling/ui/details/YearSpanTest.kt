package dev.dkarski.unfurling.ui.details

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class YearSpanTest {
    private val today = LocalDate.of(2026, 11, 26)
    private fun span(year: Int, month: Int) = yearSpan(today, YearMonth.of(year, month))

    @Test fun `the last 12 months end today`() {
        val span = span(2026, 11)
        assertEquals(LocalDate.of(2025, 12, 1), span.start)
        assertEquals(today, span.end)
    }

    @Test fun `every month of the window keeps the same window`() {
        assertEquals(span(2026, 11), span(2025, 12))
        assertEquals(span(2026, 11), span(2026, 4))
    }

    @Test fun `an older month moves the window back by 3 months`() {
        val span = span(2025, 11)
        assertEquals(LocalDate.of(2025, 9, 1), span.start)
        assertEquals(LocalDate.of(2026, 8, 31), span.end)
        assertEquals(span, span(2025, 9))
    }

    @Test fun `the next step back is 3 more months`() {
        assertEquals(LocalDate.of(2025, 6, 1), span(2025, 8).start)
        assertEquals(LocalDate.of(2024, 6, 1), span(2024, 6).start)
    }

    @Test fun `the window covers 52 to 54 weeks`() {
        for (m in 0L..60L) {
            val w = yearSpan(today, YearMonth.from(today).minusMonths(m)).weeks
            assert(w in 52..54) { "$m: $w" }
        }
    }
}
