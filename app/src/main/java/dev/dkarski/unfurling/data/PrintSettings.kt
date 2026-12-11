package dev.dkarski.unfurling.data

import dev.dkarski.unfurling.ui.style.AppStyle
import java.time.LocalDate
import java.time.YearMonth

/** The format of a printout; Month is A4 landscape, Day and Week A4 portrait (the same as WEB, F0: Z1). */
enum class PrintKind(val landscape: Boolean) { Day(false), Week(false), Month(true) }

/**
 * What one printout is made of. Print is a one-off task (owner 27.11): every visit starts from [initial], nothing is
 * saved as a preference. The same settings as WEB's `PrintSettings`, so that the same data gives the same sheet.
 */
data class PrintSettings(
    val kind: PrintKind = PrintKind.Month,
    val dated: Boolean = true,
    /** First day of the first period (Monday for a week, the 1st for a month). */
    val start: LocalDate,
    val count: Int = 1,
    val history: Boolean = false,
    val blank: Boolean = false,
    /** Blank rows of a template: few by default, not a full page. */
    val rows: Int = 3,
) {
    fun withKind(kind: PrintKind, today: LocalDate) = copy(kind = kind, start = nextPeriod(kind, today))

    companion object {
        const val MAX_COUNT = 12

        /** Sheets are mostly for what comes next (owner 27.11): tomorrow, next week, next month. */
        fun initial(today: LocalDate) = PrintSettings(start = nextPeriod(PrintKind.Month, today))

        fun nextPeriod(kind: PrintKind, today: LocalDate): LocalDate = step(kind, today, 1)

        /** The first day of the period [by] periods from the one holding [shown]. */
        fun step(kind: PrintKind, shown: LocalDate, by: Int): LocalDate = when (kind) {
            PrintKind.Month -> YearMonth.from(shown).plusMonths(by.toLong()).atDay(1)
            PrintKind.Week -> shown.monday().plusWeeks(by.toLong())
            PrintKind.Day -> shown.plusDays(by.toLong())
        }

        /** Habits one page holds in this format and look (WEB `rowsPerPage`). */
        fun rowsPerPage(kind: PrintKind, style: AppStyle): Int = SheetMetrics.rowsPerPage(kind.landscape, style.scale, style.layout)
    }

    /** Days of the period starting at [from]; a universal sheet has no dates, only the longest period's columns. */
    fun days(from: LocalDate): List<LocalDate> = when (kind) {
        PrintKind.Month -> YearMonth.from(from).let { m -> List(m.lengthOfMonth()) { m.atDay(it + 1) } }
        PrintKind.Week -> weekFrom(from.monday())
        PrintKind.Day -> listOf(from)
    }

    /** The columns of a universal sheet: 31 days, or a week from Monday. */
    val universalDays: List<LocalDate>
        get() = days(LocalDate.of(2027, 1, 4).let { if (kind == PrintKind.Month) it.withDayOfMonth(1) else it })

    /** One start per printed period. */
    val periods: List<List<LocalDate>>
        get() = List(count) { i -> if (dated) days(step(kind, start, i)) else universalDays }

    /** Pages of the whole printout for [habits] shown habits (the rows when blank). A period needs one page at least. */
    fun pageCount(habits: Int, style: AppStyle): Int {
        val perPage = rowsPerPage(kind, style)
        val shown = if (blank) minOf(rows, perPage) else habits
        return count * maxOf(1, (shown + perPage - 1) / perPage)
    }
}
