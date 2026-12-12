package dev.dkarski.unfurling.data

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Executor

/**
 * Habits and entries in memory, with the rules of changing them. Used on the main thread; [io] must run one task
 * at a time, in order, so the last tap is also the last write.
 */
class Journal(private val storage: HabitStorage, private val io: Executor, private val main: Executor, var clock: Clock, val firstUse: FirstUse = FirstUse()) {
    /** In the user's order; null until loaded. */
    var habits by mutableStateOf<List<Habit>?>(null)
        private set
    var archived by mutableStateOf(emptyList<Habit>())
        private set
    var today: LocalDate by mutableStateOf(LocalDate.now(clock))
        private set
    var loadFailed by mutableStateOf(false)
        private set

    /** The last change could not be written; what is shown was read back from the storage. */
    var saveFailed by mutableStateOf(false)
        private set

    private var all = emptyList<Habit>()
    private val entries = HashMap<EntryKey, Entry>()

    // One state per shown cell: a tap must redraw that cell only.
    private val cells = HashMap<EntryKey, MutableState<Boolean>>()

    private var edits = 0

    init { load() }

    private var replacing = false

    /** Stop taps based on the previous in-memory journal until the replacement has been read back. */
    fun beginReplacement() { replacing = true; firstUse.dismiss() }
    fun reload() = load(unlockReplacement = true)

    fun changeStyle(settings: SettingsStore, style: dev.dkarski.unfurling.ui.style.AppStyle, done: () -> Unit) {
        if (replacing) return
        io.execute {
            val result = runCatching { settings.style = style }
            main.execute { saveFailed = result.isFailure; done() }
        }
    }

    private fun load(unlockReplacement: Boolean = false) {
        val editsBefore = edits
        io.execute {
            val data = runCatching { storage.habits() to storage.entries() }
            main.execute {
                if (edits == editsBefore) {
                    show(data)
                    if (unlockReplacement && data.isSuccess) replacing = false
                } else load(unlockReplacement) // an edit made meanwhile may be missing in it
            }
        }
    }

    private fun show(data: Result<Pair<List<Habit>, Map<EntryKey, Entry>>>) {
        loadFailed = data.isFailure
        data.onSuccess { (habits, loaded) ->
            entries.clear()
            entries.putAll(loaded)
            cells.forEach { (key, cell) -> cell.value = entries[key]?.done == true }
            firstUse.initialize(habits.size)
            show(habits)
        }
    }

    private fun show(list: List<Habit>) {
        all = list
        habits = list.filter { !it.archived }
        archived = list.filter { it.archived }
    }

    fun refreshToday() {
        today = LocalDate.now(clock)
    }

    fun isDone(habitId: String, date: LocalDate): Boolean {
        val key = EntryKey(habitId, date)
        return cells.getOrPut(key) { mutableStateOf(entries[key]?.done == true) }.value
    }

    /** Milliseconds until the first second of the next local day (never less than a second). */
    fun millisToNextDay(): Long {
        val zone = clock.zone
        val next = LocalDate.now(clock).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return (next + 1000 - clock.millis()).coerceAtLeast(1000)
    }

    /**
     * False when nothing changed: a future day, whatever the screen still shows, or a day that turned since the screen
     * was drawn. Such a tap only moves [today] on (the screen follows) and writes nothing, so a mark never lands on a
     * day other than the one the person saw.
     */
    fun toggle(habitId: String, date: LocalDate): Boolean {
        if (replacing) return false
        val seen = today
        refreshToday()
        if (today != seen) return false
        if (date > today || habits.orEmpty().none { it.id == habitId }) return false
        val key = EntryKey(habitId, date)
        val old = entries[key]
        val new = Entry(old?.done != true, editTime(clock.millis(), old?.updatedAt))
        entries[key] = new
        cells[key]?.value = new.done
        write { storage.save(key, new, new.updatedAt) }
        return true
    }

    /** False when the name is empty. */
    fun add(name: String, icon: String? = null): Boolean {
        if (replacing) return false
        val clean = cleanName(name) ?: return false
        val now = clock.millis()
        val position = (all.maxOfOrNull { it.position } ?: -1) + 1
        val habit = Habit(UUID.randomUUID().toString(), clean, icon, position, archived = false, createdAt = now, updatedAt = now)
        show(all + habit)
        write(onSaved = { firstUse.added() }) { storage.save(listOf(habit), now) }
        return true
    }

    /** False when the name is empty or the habit is gone. */
    fun edit(habitId: String, name: String, icon: String?): Boolean {
        if (replacing) return false
        val clean = cleanName(name) ?: return false
        if (all.none { it.id == habitId }) return false
        change(listOf(habitId)) { it.copy(name = clean, icon = icon) }
        return true
    }

    /** Out of every view, with entries kept; [archive] false brings them back to their places. */
    fun setArchived(habitIds: List<String>, archive: Boolean) = change(habitIds) { it.copy(archived = archive) }

    /** For good, with all entries. Only from the archive: an active habit is never deleted. */
    fun delete(habitIds: List<String>) {
        if (replacing) return
        val ids = habitIds.filter { id -> archived.any { it.id == id } }
        if (ids.isEmpty()) return
        show(all.filter { it.id !in ids })
        entries.keys.removeAll { it.habitId in ids }
        cells.keys.removeAll { it.habitId in ids }
        val now = clock.millis()
        write { storage.delete(ids, now) }
    }

    /** One place up ([by] -1) or down (1) among the shown habits; archived ones keep their places between them. */
    fun move(habitId: String, by: Int) {
        if (replacing) return
        val shown = all.filter { !it.archived }
        val from = shown.indexOfFirst { it.id == habitId }
        if (from < 0 || from + by !in shown.indices) return
        val order = shown.toMutableList().apply { add(from + by, removeAt(from)) }.iterator()
        val now = clock.millis()
        val moved = all.map { if (it.archived) it else order.next() }.mapIndexed { i, habit ->
            if (habit.position == i) habit else habit.copy(position = i, positionUpdatedAt = editTime(now, habit.positionUpdatedAt))
        }
        val changed = moved.filter { it !in all }
        if (changed.isEmpty()) return
        show(moved)
        write { storage.save(changed, now) }
    }

    /** Saving without a change is not an edit: the time stays. */
    private fun change(habitIds: List<String>, change: (Habit) -> Habit) {
        if (replacing) return
        val now = clock.millis()
        val changed = all.filter { it.id in habitIds && change(it) != it }
            .associate { it.id to change(it).copy(updatedAt = editTime(now, it.updatedAt)) }
        if (changed.isEmpty()) return
        show(all.map { changed[it.id] ?: it })
        write { storage.save(changed.values.toList(), now) }
    }

    private fun write(onSaved: () -> Unit = {}, save: () -> Unit) {
        edits++
        io.execute {
            val failed = runCatching(save).isFailure
            main.execute {
                if (!failed) onSaved()
                saveFailed = failed
                if (failed) load() // never show as saved something that is not
            }
        }
    }
}
