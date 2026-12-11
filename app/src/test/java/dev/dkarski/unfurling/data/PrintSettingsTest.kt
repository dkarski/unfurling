package dev.dkarski.unfurling.data

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals

class PrintSettingsTest {
    private val today = LocalDate.of(2026, 12, 10)

    @Test fun startsAtNextMonth() {
        val s = PrintSettings.initial(today)
        assertEquals(PrintKind.Month, s.kind)
        assertEquals(LocalDate.of(2027, 1, 1), s.start)
    }

    @Test fun changingTheFormatMovesTheStartToTheNextPeriod() {
        val s = PrintSettings.initial(today)
        assertEquals(LocalDate.of(2026, 12, 14), s.withKind(PrintKind.Week, today).start) // next Monday
        assertEquals(LocalDate.of(2026, 12, 11), s.withKind(PrintKind.Day, today).start)
    }

    @Test fun periodsAreStepped() {
        val s = PrintSettings.initial(today).copy(count = 2)
        assertEquals(listOf(31, 28), s.periods.map { it.size }) // January, February 2027
        assertEquals(LocalDate.of(2027, 2, 1), s.periods[1].first())
    }

    @Test fun universalSheetHasTheLongestPeriod() {
        assertEquals(31, PrintSettings.initial(today).copy(dated = false).periods.single().size)
        assertEquals(7, PrintSettings.initial(today).copy(kind = PrintKind.Week, dated = false).periods.single().size)
    }

    @Test fun pagesFollowRowsAndCount() {
        val s = PrintSettings.initial(today).copy(count = 2)
        assertEquals(2, s.pageCount(10))
        assertEquals(4, s.pageCount(17)) // 17 habits need two pages in a month
        assertEquals(2, s.pageCount(0))
        assertEquals(2, s.copy(blank = true).pageCount(40))
    }
}
