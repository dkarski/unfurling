package dev.dkarski.unfurling.print

import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.data.PrintSettings
import java.time.DayOfWeek
import java.time.LocalDate

/** A column of the sheet: [top] the weekday, [bottom] the day number; both empty on a Day sheet, no top on a month. */
data class SheetColumn(val top: String, val bottom: String)

/** A row: the habit's name (empty on a blank row) and one mark per column. */
data class SheetRow(val name: String, val done: List<Boolean>)

/** One printed page, with everything needed to draw it; no Android types, so it can be tested. */
data class SheetPage(
    val title: String,
    val columns: List<SheetColumn>,
    val rows: List<SheetRow>,
    val landscape: Boolean,
    /** Rows one page holds: the row height is fixed like on paper, so a short last page keeps the same rows. */
    val rowsPerPage: Int,
    val page: Int,
    val pageCount: Int,
)

/** Words that depend on the language; given by the caller so that the plan stays plain Kotlin. */
class SheetWords(val periodTitle: (PrintKind, LocalDate) -> String, val blankTitle: (PrintKind) -> String, val weekday: (DayOfWeek) -> String)

/**
 * The pages of one printout from the settings (the same rules as WEB's `PrintPages`): a period per [PrintSettings.count],
 * as many pages per period as the habits need, entries only on a dated sheet of real habits asked with history.
 */
fun buildSheet(settings: PrintSettings, habits: List<String>, isDone: (habit: Int, day: LocalDate) -> Boolean, words: SheetWords): List<SheetPage> {
    val kind = settings.kind
    val perPage = PrintSettings.rowsPerPage(kind)
    val blank = settings.blank || habits.isEmpty()
    val rowCount = if (blank) minOf(settings.rows, perPage) else habits.size
    val chunks = (0 until rowCount).chunked(perPage).ifEmpty { listOf(emptyList()) }
    val withHistory = settings.dated && settings.history && !blank
    val pages = ArrayList<SheetPage>()
    val total = settings.count * chunks.size
    for (i in 0 until settings.count) {
        val from = PrintSettings.step(kind, settings.start, i)
        val days = if (settings.dated) settings.days(from) else settings.universalDays
        val columns = days.map { columnOf(kind, it, settings.dated, words) }
        val title = if (settings.dated) words.periodTitle(kind, from) else words.blankTitle(kind)
        for (chunk in chunks) {
            val rows = chunk.map { index ->
                SheetRow(
                    if (blank) "" else habits[index],
                    days.map { withHistory && isDone(index, it) },
                )
            }
            pages += SheetPage(title, columns, rows, kind.landscape, perPage, pages.size + 1, total)
        }
    }
    return pages
}

private fun columnOf(kind: PrintKind, day: LocalDate, dated: Boolean, words: SheetWords) = when (kind) {
    PrintKind.Day -> SheetColumn("", "")
    PrintKind.Week -> SheetColumn(words.weekday(day.dayOfWeek), if (dated) day.dayOfMonth.toString() else "")
    PrintKind.Month -> SheetColumn("", day.dayOfMonth.toString())
}
