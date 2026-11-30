package dev.dkarski.unfurling.ui

import android.icu.text.DateFormat
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

/** Dates in the order and words of the language (ICU skeletons), never in a fixed pattern. */
private fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun formatDate(date: LocalDate, skeleton: String, locale: Locale): String =
    DateFormat.getInstanceForSkeleton(skeleton, locale).apply { timeZone = TimeZone.GMT_ZONE }.format(Date(date.millis()))

/** "23–29 Nov"; with the year only when the whole week is in another year. */
fun weekLabel(monday: LocalDate, today: LocalDate, locale: Locale): String {
    val last = monday.plusDays(6)
    val skeleton = if (monday.year == last.year && monday.year != today.year) "yMMMd" else "MMMd"
    val format = DateIntervalFormat.getInstance(skeleton, locale).apply { timeZone = TimeZone.GMT_ZONE }
    return format.format(DateInterval(monday.millis(), last.millis()))
}

/** "Wed, 25 Nov"; with the year when it is not this year. */
fun dayLabel(date: LocalDate, today: LocalDate, locale: Locale): String =
    formatDate(date, if (date.year == today.year) "MMMEd" else "yMMMEd", locale)

/** "November 2026", capitalised as a title. */
fun monthLabel(month: YearMonth, locale: Locale): String =
    formatDate(month.atDay(1), "yMMMM", locale).replaceFirstChar { it.titlecase(locale) }
