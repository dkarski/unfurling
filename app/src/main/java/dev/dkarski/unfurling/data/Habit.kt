package dev.dkarski.unfurling.data

import java.text.BreakIterator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

const val HABIT_NAME_MAX = 60

/** [icon] is our own stable key, never a file name. Times are epoch milliseconds. */
data class Habit(
    val id: String,
    val name: String,
    val icon: String?,
    val position: Int,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    /** Separate, so that reordering on one device and renaming on another do not overwrite each other. */
    val positionUpdatedAt: Long = createdAt,
)

/** One habit on one local calendar day. */
data class EntryKey(val habitId: String, val date: LocalDate)

/** Undoing is stored as [done] = false, not as a missing row: "newer wins" needs its time. */
data class Entry(val done: Boolean, val updatedAt: Long)

/** Always later than the previous edit, also after the clock was set back (docs/DECISIONS.md, D1). */
fun editTime(now: Long, previous: Long?): Long = if (previous == null) now else maxOf(now, previous + 1)

/** A name ready to save, or null when there is nothing to save. */
fun cleanName(text: String): String? =
    text.replace(Regex("\\s+"), " ").trim().take(HABIT_NAME_MAX).trim().ifEmpty { null }

/** Stands in for a missing icon: two letters, or one character when the name does not start with letters. */
fun monogram(name: String): String {
    val characters = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(name) }
    val end = characters.next().takeIf { it != BreakIterator.DONE } ?: return ""
    val first = name.substring(0, end).uppercase(Locale.ROOT)
    val next = characters.next()
    if (next == BreakIterator.DONE || !name[0].isLetter() || !name[end].isLetter()) return first
    return first + name.substring(end, next).lowercase(Locale.ROOT)
}

fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Seven days from Monday. */
fun weekFrom(monday: LocalDate): List<LocalDate> = List(7) { monday.plusDays(it.toLong()) }

/**
 * The shown date after "today" changed from [before] to [today]: today's page follows the calendar, an older one stays,
 * nothing lies in the future. [wholeWeek]: any day of the current week counts as today's page (the week view).
 */
fun shownDate(shown: LocalDate, before: LocalDate, today: LocalDate, wholeWeek: Boolean): LocalDate =
    if (shown == before || shown > today || wholeWeek && shown.monday() == before.monday()) today else shown
