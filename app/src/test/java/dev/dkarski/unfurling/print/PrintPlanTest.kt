package dev.dkarski.unfurling.print

import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.data.PrintSettings
import dev.dkarski.unfurling.ui.style.AppStyle
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintPlanTest {
    private val today = LocalDate.of(2026, 12, 10)
    private val words = SheetWords({ k, d -> "$k $d" }, { "blank $it" }, { d, _ -> d.name.take(2) })
    private val base = PrintSettings.initial(today)
    private fun habits(vararg names: String) = names.map { SheetHabit(it, null) }

    @Test fun monthIsLandscapeWithAColumnPerDay() {
        val page = buildSheet(base, habits("A", "B"), AppStyle(), { _, _ -> false }, words).single()
        assertTrue(page.landscape)
        assertEquals(31, page.columns.size) // January 2027
        assertEquals(listOf("A", "B"), page.rows.map { it.name })
        assertEquals("Month 2027-01-01", page.title)
    }

    @Test fun manyHabitsTakeMorePagesPerPeriod() {
        val many = List(20) { SheetHabit("h$it", null) }
        val pages = buildSheet(base.copy(count = 2), many, AppStyle(), { _, _ -> false }, words)
        assertEquals(4, pages.size)
        assertEquals(listOf(16, 4, 16, 4), pages.map { it.rows.size })
    }

    @Test fun historyOnlyOnADatedSheetOfRealHabits() {
        val all = { _: Int, _: LocalDate -> true }
        val with = base.copy(history = true)
        assertTrue(buildSheet(with, habits("A"), AppStyle(), all, words).single().rows.single().done.all { it })
        assertFalse(buildSheet(with.copy(dated = false), habits("A"), AppStyle(), all, words).single().rows.single().done.any { it })
        assertFalse(buildSheet(with.copy(blank = true), habits("A"), AppStyle(), all, words).single().rows.first().done.any { it })
    }

    @Test fun blankRowsHaveNoNamesAndNoHabitsMeansBlank() {
        val blank = buildSheet(base.copy(blank = true, rows = 3), habits("A"), AppStyle(), { _, _ -> false }, words).single()
        assertEquals(listOf("", "", ""), blank.rows.map { it.name })
        assertEquals(3, buildSheet(base, emptyList<SheetHabit>(), AppStyle(), { _, _ -> false }, words).single().rows.size)
    }

    @Test fun weekHasWeekdayAndDayAndPortraitPages() {
        val s = base.copy(kind = PrintKind.Week, start = LocalDate.of(2026, 12, 14))
        val page = buildSheet(s, habits("A"), AppStyle(), { _, _ -> false }, words).single()
        assertFalse(page.landscape)
        assertEquals(SheetColumn("MO", "14"), page.columns.first())
        assertEquals(7, page.columns.size)
        assertEquals("blank Week", buildSheet(s.copy(dated = false), habits("A"), AppStyle(), { _, _ -> false }, words).single().title)
    }
}
