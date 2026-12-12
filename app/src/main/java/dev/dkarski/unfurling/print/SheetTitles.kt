package dev.dkarski.unfurling.print

import android.icu.text.DateFormat
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.data.monday
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

private fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun String.capital(locale: Locale) = replaceFirstChar { it.titlecase(locale) }

/** The title of a period as WEB prints it: "Grudzień 2026", "7–13 gru", "Czwartek, 10 grudnia". */
fun periodTitle(kind: PrintKind, start: LocalDate, locale: Locale): String = when (kind) {
    PrintKind.Month -> format("yMMMM", start, locale).capital(locale)
    PrintKind.Day -> format("MMMMEEEEd", start, locale).capital(locale)
    PrintKind.Week -> {
        val first = start.monday()
        DateIntervalFormat.getInstance("MMMd", locale).apply { timeZone = TimeZone.GMT_ZONE }
            .format(DateInterval(first.millis(), first.plusDays(6).millis()))
    }
}

private fun format(skeleton: String, day: LocalDate, locale: Locale) =
    DateFormat.getInstanceForSkeleton(skeleton, locale).apply { timeZone = TimeZone.GMT_ZONE }.format(Date(day.millis()))

/** The words of a sheet in [locale]; the blank titles are the app's strings, passed in. */
fun sheetWords(locale: Locale, blankTitle: (PrintKind) -> String) = SheetWords(
    periodTitle = { kind, start -> periodTitle(kind, start, locale) },
    blankTitle = blankTitle,
    weekday = { day, narrow -> day.getDisplayName(if (narrow) TextStyle.NARROW_STANDALONE else TextStyle.SHORT, locale) },
)
