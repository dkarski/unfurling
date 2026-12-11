package dev.dkarski.unfurling.print

import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.data.PrintSettings
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import java.time.DayOfWeek
import java.time.LocalDate

/** A column of the sheet: [top] the weekday, [bottom] the day number; both empty on a Day sheet, no top on a month. */
data class SheetColumn(val top: String, val bottom: String)

/**
 * A row: the habit's name (empty on a blank row), one mark per column, and for the Chain mark whether the series goes on
 * into the day before / after each column, also beyond the shown days (K5).
 */
data class SheetRow(val name: String, val icon: String?, val done: List<Boolean>, val before: List<Boolean> = emptyList(), val after: List<Boolean> = emptyList())

/** One printed page, with everything needed to draw it; no Android types, so it can be tested. Page numbers are not printed (WEB). */
data class SheetPage(
    val title: String,
    val columns: List<SheetColumn>,
    val rows: List<SheetRow>,
    val landscape: Boolean,
    val style: AppStyle,
    /** Rows one page holds: the row height is fixed like on paper, so a short last page keeps the same rows. */
    val rowsPerPage: Int,
)

/** Words that depend on the language; given by the caller so that the plan stays plain Kotlin. */
/** A habit as the sheet needs it: the name and the icon key (null = a monogram). */
data class SheetHabit(val name: String, val icon: String?)

class SheetWords(val periodTitle: (PrintKind, LocalDate) -> String, val blankTitle: (PrintKind) -> String, val weekday: (DayOfWeek, narrow: Boolean) -> String)

/**
 * The pages of one printout from the settings (the same rules as WEB's `PrintPages`): a period per [PrintSettings.count],
 * as many pages per period as the habits need, entries only on a dated sheet of real habits asked with history.
 */
fun buildSheet(settings: PrintSettings, habits: List<SheetHabit>, style: AppStyle, isDone: (habit: Int, day: LocalDate) -> Boolean, words: SheetWords): List<SheetPage> {
    val kind = settings.kind
    val perPage = PrintSettings.rowsPerPage(kind, style)
    val blank = settings.blank || habits.isEmpty()
    val rowCount = if (blank) minOf(settings.rows, perPage) else habits.size
    val chunks = (0 until rowCount).chunked(perPage).ifEmpty { listOf(emptyList()) }
    val withHistory = settings.dated && settings.history && !blank
    val pages = ArrayList<SheetPage>()
    for (i in 0 until settings.count) {
        val from = PrintSettings.step(kind, settings.start, i)
        val days = if (settings.dated) settings.days(from) else settings.universalDays
        val columns = days.map { columnOf(kind, it, settings.dated, words) }
        val title = if (settings.dated) words.periodTitle(kind, from) else words.blankTitle(kind)
        for (chunk in chunks) {
            val rows = chunk.map { index ->
                val chain = withHistory && style.mark == DoneMark.Chain
                SheetRow(
                    if (blank) "" else habits[index].name,
                    if (blank) null else habits[index].icon,
                    days.map { withHistory && isDone(index, it) },
                    if (chain) days.map { isDone(index, it) && isDone(index, it.minusDays(1)) } else emptyList(),
                    if (chain) days.map { isDone(index, it) && isDone(index, it.plusDays(1)) } else emptyList(),
                )
            }
            pages += SheetPage(title, columns, rows, kind.landscape, style, perPage)
        }
    }
    return pages
}

/** As WEB: a dated Month has a narrow weekday above the number, a Week or a Day a short one; a universal sheet has what is not a date. */
private fun columnOf(kind: PrintKind, day: LocalDate, dated: Boolean, words: SheetWords) = when (kind) {
    PrintKind.Day -> if (dated) SheetColumn(words.weekday(day.dayOfWeek, false), day.dayOfMonth.toString()) else SheetColumn("", "")
    PrintKind.Week -> SheetColumn(words.weekday(day.dayOfWeek, false), if (dated) day.dayOfMonth.toString() else "")
    PrintKind.Month -> SheetColumn(if (dated) words.weekday(day.dayOfWeek, true) else "", day.dayOfMonth.toString())
}
