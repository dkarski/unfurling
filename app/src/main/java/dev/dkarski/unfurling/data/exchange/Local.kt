package dev.dkarski.unfurling.data.exchange

import dev.dkarski.unfurling.data.Entry
import dev.dkarski.unfurling.data.EntryKey
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.editTime

/*
 * Between the saved journal and a package (contract/EXCHANGE.md §1, §5). Only done days travel; undos are not a state.
 * Settings travel as saved text by known key; unknown values stay text and draw as defaults (W5).
 */

/** The look that travels (§1); theme, language, view and vibration stay on the device. */
val SETTING_KEYS = listOf("mark", "scale", "layout")

/** Everything the exchange reads or replaces, taken in one read so it is a consistent picture. */
data class JournalState(
    /** All habits, archived too, in the user's order. */
    val habits: List<Habit>,
    /** Done days only. */
    val done: Set<EntryKey>,
    val settings: Map<String, String>,
    val habitsClock: CollectionClock,
    val settingsClock: CollectionClock,
)

fun toPackage(state: JournalState, now: Long): ExchangePackage {
    val done = state.done.groupBy({ it.habitId }, { it.date })
    return ExchangePackage(
        senderKind = SenderKind.Kompakt,
        createdAt = now / 1000,
        habitsClock = PackageClock(state.habitsClock.lastEdit, state.habitsClock.baseEdit),
        habits = state.habits.sortedBy { it.position }.map { h ->
            PackageHabit(h.id, h.name, h.icon, h.archived, h.createdAt / 1000, done[h.id].orEmpty().sorted())
        },
        settings = PackageSettings(
            PackageClock(state.settingsClock.lastEdit, state.settingsClock.baseEdit),
            SETTING_KEYS.mapNotNull { key -> state.settings[key]?.let { key to it } }.toMap(),
        ),
    )
}

/**
 * The state a package gives this device. Import: both clocks = the package's lastEdit (§1). Restoring the kept copy is a
 * local edit (§6): with [restoreAt] lastEdit = editTime(restoreAt, current) and the current baseEdit stays. A package
 * without settings keeps the current look and its clock. Habits and entries carry the package's lastEdit as their edit
 * time, so later edits here stay later.
 */
fun fromPackage(p: ExchangePackage, current: JournalState, restoreAt: Long? = null): JournalState {
    val time = p.habitsClock.lastEdit
    val habits = p.habits.mapIndexed { position, h ->
        val created = h.createdAt * 1000
        Habit(h.id, h.name, h.icon, position, h.archived, createdAt = created, updatedAt = time, positionUpdatedAt = time)
    }
    val done = p.habits.flatMap { h -> h.done.map { EntryKey(h.id, it) } }.toSet()
    fun clock(incoming: Long, local: CollectionClock) =
        if (restoreAt != null) CollectionClock(editTime(restoreAt, local.lastEdit), local.baseEdit) else CollectionClock(incoming, incoming)
    return JournalState(
        habits = habits,
        done = done,
        settings = p.settings?.values ?: current.settings,
        habitsClock = clock(time, current.habitsClock),
        settingsClock = p.settings?.let { clock(it.clock.lastEdit, current.settingsClock) } ?: current.settingsClock,
    )
}

/** Entries to write for [state]: done days only, with the collection's edit time (§5: done = 0 rows are not needed). */
fun entriesOf(state: JournalState): Map<EntryKey, Entry> {
    val time = state.habits.maxOfOrNull { it.updatedAt } ?: state.habitsClock.lastEdit
    return state.done.associateWith { Entry(true, time) }
}

/** Local date and minute, matching the web sender; no habit names or other journal data enter the name. */
fun exportFileName(localTime: java.time.LocalDateTime): String =
    "unfurling-${localTime.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", java.util.Locale.ROOT))}.unfurling"

/** Receiver-only selection. Serialized packages remain complete and unchanged. */
data class ImportScope(val habits: Boolean = true, val settings: Boolean = true) {
    val mask get() = (if (habits) 1 else 0) or (if (settings) 2 else 0)
    companion object { fun fromMask(mask: Int) = ImportScope(mask and 1 != 0, mask and 2 != 0) }
}
fun projectImport(next: JournalState, local: JournalState, scope: ImportScope) = JournalState(
    if (scope.habits) next.habits else local.habits,
    if (scope.habits) next.done else local.done,
    if (scope.settings) next.settings else local.settings,
    if (scope.habits) next.habitsClock else local.habitsClock,
    if (scope.settings) next.settingsClock else local.settingsClock,
)
