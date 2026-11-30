package dev.dkarski.unfurling.ui.month

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthTest {
    @Test fun `a saved month comes back across the turn of the year`() {
        listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2028, 2), YearMonth.of(1999, 1)).forEach {
            assertEquals(it, monthOf(it.index()))
        }
        assertEquals(YearMonth.of(2027, 1), monthOf(YearMonth.of(2026, 12).index() + 1))
        assertEquals(YearMonth.of(2026, 12), monthOf(YearMonth.of(2027, 1).index() - 1))
    }
}
