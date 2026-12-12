package dev.dkarski.unfurling.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalTest {
    private class Memory : HabitStorage {
        val habits = LinkedHashMap<String, Habit>()
        val entries = HashMap<EntryKey, Entry>()
        var broken = false
        override fun habits() = habits.values.sortedBy { it.position }
        override fun entries() = entries.toMap()
        override fun save(habits: List<Habit>, now: Long) { check(!broken); habits.forEach { this.habits[it.id] = it } }
        override fun save(key: EntryKey, entry: Entry, now: Long) { check(!broken); entries[key] = entry }
        override fun delete(habitIds: List<String>, now: Long) { check(!broken); habits.keys.removeAll(habitIds.toSet()); entries.keys.removeAll { it.habitId in habitIds } }
    }

    /** Runs tasks when told to, like a slow phone. */
    private class Queue : Executor {
        val tasks = ArrayDeque<Runnable>()
        override fun execute(task: Runnable) { tasks += task }
        fun run() { while (tasks.isNotEmpty()) tasks.removeFirst().run() }
    }

    private val now = Executor { it.run() }
    private val memory = Memory()
    private val wednesday = LocalDate.of(2026, 11, 25)

    private fun clock(time: String, zone: ZoneId = ZoneOffset.UTC): Clock = Clock.fixed(Instant.parse(time), zone)
    private fun journal(time: String = "2026-11-25T12:00:00Z") = Journal(memory, now, now, clock(time))
    private fun Journal.id(name: String) = habits!!.first { it.name == name }.id

    @Test fun `stale taps cannot write while a replacement is being read back`() {
        val j = journal().apply { add("A") }
        val id = j.id("A")
        val before = memory.habits.toMap()
        j.beginReplacement()
        assertFalse(j.toggle(id, wednesday))
        assertFalse(j.add("B"))
        assertFalse(j.edit(id, "Old edit", null))
        j.setArchived(listOf(id), true)
        j.move(id, 1)
        assertEquals(before, memory.habits)
        j.reload()
        assertTrue(j.toggle(id, wednesday))
    }

    @Test fun `entries and habits survive a restart`() {
        journal().apply { add("  Spacer\n po  parku "); toggle(id("Spacer po parku"), wednesday) }
        val again = journal()
        assertTrue(again.isDone(again.id("Spacer po parku"), wednesday))
        assertFalse(again.isDone(again.id("Spacer po parku"), wednesday.minusDays(1)))
    }

    @Test fun `undo is a stored row with a later time`() {
        val j = journal().apply { add("A") }
        val key = EntryKey(j.id("A"), wednesday)
        j.toggle(key.habitId, wednesday)
        val first = memory.entries[key]!!
        j.toggle(key.habitId, wednesday)
        val second = memory.entries[key]!!
        assertFalse(second.done)
        assertTrue(second.updatedAt > first.updatedAt)
    }

    @Test fun `correction after the clock was set back is still newer`() {
        val j = journal().apply { add("A") }
        val key = EntryKey(j.id("A"), LocalDate.of(2026, 11, 1))
        j.toggle(key.habitId, key.date)
        val before = memory.entries[key]!!.updatedAt
        j.clock = clock("2026-11-20T12:00:00Z")
        j.refreshToday() // the system tells the app about a changed clock
        j.toggle(key.habitId, key.date)
        assertEquals(Entry(false, before + 1), memory.entries[key])
    }

    @Test fun `future days are refused also on a stale screen`() {
        val j = journal().apply { add("A") }
        assertFalse(j.toggle(j.id("A"), wednesday.plusDays(1)))
        j.clock = clock("2026-11-26T00:00:01Z") // midnight passed, nobody told the journal
        assertFalse(j.toggle(j.id("A"), wednesday.plusDays(1))) // the day turned under the finger: shown, not written
        assertEquals(wednesday.plusDays(1), j.today)
        assertFalse(j.isDone(j.id("A"), wednesday.plusDays(1)))
        assertTrue(j.toggle(j.id("A"), wednesday.plusDays(1))) // the next tap is on the day now shown
    }

    @Test fun `a tap on the old day just after midnight writes nothing`() {
        val j = journal("2026-11-25T23:59:59Z").apply { add("A") }
        j.clock = clock("2026-11-26T00:00:00Z")
        assertFalse(j.toggle(j.id("A"), wednesday))
        assertFalse(j.isDone(j.id("A"), wednesday))
        assertEquals(wednesday.plusDays(1), j.today)
        assertTrue(j.toggle(j.id("A"), wednesday)) // a past day is still markable once the new day is on screen
        assertTrue(j.isDone(j.id("A"), wednesday))
    }

    @Test fun `the time to the next day counts to its first second`() {
        assertEquals(12 * 3600_000L + 1000, journal("2026-11-25T12:00:00Z").millisToNextDay())
        assertEquals(1500L, journal("2026-11-25T23:59:59.500Z").millisToNextDay()) // half a second left, plus one
        val warsaw = Journal(memory, now, now, clock("2026-11-25T22:30:00Z", ZoneId.of("Europe/Warsaw")))
        assertEquals(30 * 60_000L + 1000, warsaw.millisToNextDay()) // 23:30 in Warsaw: half an hour to its midnight
    }

    @Test fun `the day is local`() {
        val j = Journal(memory, now, now, clock("2026-11-25T23:30:00Z", ZoneId.of("Europe/Warsaw")))
        assertEquals(LocalDate.of(2026, 11, 26), j.today)
    }

    @Test fun `new year comes by the local clock and a change of zone moves today`() {
        val j = Journal(memory, now, now, clock("2026-12-31T23:30:00Z", ZoneId.of("Europe/Warsaw"))).apply { add("A") }
        assertEquals(LocalDate.of(2027, 1, 1), j.today)
        assertTrue(j.toggle(j.id("A"), LocalDate.of(2027, 1, 1)))
        assertFalse(j.toggle(j.id("A"), LocalDate.of(2027, 1, 2))) // the future stays closed
        j.clock = clock("2026-12-31T23:30:00Z", ZoneId.of("America/New_York")) // flown west: still the old year
        j.refreshToday()
        assertEquals(LocalDate.of(2026, 12, 31), j.today)
        assertTrue(j.isDone(j.id("A"), LocalDate.of(2027, 1, 1))) // a written day is kept, only today moved
    }

    @Test fun `the leap day is an ordinary day`() {
        val j = journal("2028-02-29T10:00:00Z").apply { add("A") }
        assertTrue(j.toggle(j.id("A"), LocalDate.of(2028, 2, 29)))
        assertTrue(journal("2028-03-01T10:00:00Z").isDone(j.id("A"), LocalDate.of(2028, 2, 29)))
    }

    @Test fun `order, rename, same name and empty names`() {
        val j = journal().apply { add("B"); add("A") }
        assertEquals(listOf("B", "A"), j.habits!!.map { it.name })
        val before = j.habits!![0]
        assertTrue(j.edit(before.id, "B", null))
        assertEquals(before, memory.habits[before.id])
        assertTrue(j.edit(before.id, "C", "walk"))
        assertEquals(before.copy(name = "C", icon = "walk", updatedAt = before.updatedAt + 1), memory.habits[before.id])
        assertFalse(j.add("  ") || j.edit(before.id, "\n", null))
        assertFalse(j.toggle("unknown", wednesday))
    }

    @Test fun `archive hides a habit, restore brings it back with entries and place`() {
        val j = journal().apply { add("A"); add("B") }
        val a = j.id("A")
        j.toggle(a, wednesday)
        j.setArchived(listOf(a), true)
        j.add("C")
        assertEquals(listOf("B", "C"), j.habits!!.map { it.name })
        assertEquals(listOf("A"), j.archived.map { it.name })
        assertFalse(j.toggle(a, wednesday)) // not from a stale screen
        val again = journal() // survives a restart
        assertEquals(listOf("A"), again.archived.map { it.name })
        again.setArchived(listOf(a), false)
        assertEquals(listOf("A", "B", "C"), again.habits!!.map { it.name })
        assertTrue(again.isDone(a, wednesday))
        assertTrue(again.archived.isEmpty())
    }

    @Test fun `delete removes only that habit with its entries`() {
        val j = journal().apply { add("A"); add("B") }
        val (a, b) = j.id("A") to j.id("B")
        j.toggle(a, wednesday); j.toggle(b, wednesday)
        j.delete(listOf(a)) // active: refused
        assertEquals(2, memory.habits.size)
        j.setArchived(listOf(a), true)
        j.delete(listOf(a, b)) // b is active: kept
        assertEquals(listOf("B"), j.habits!!.map { it.name })
        assertEquals(setOf(EntryKey(b, wednesday)), memory.entries.keys)
        assertEquals(setOf(b), memory.habits.keys)
        assertFalse(j.isDone(a, wednesday))
        j.delete(listOf("unknown"))
    }

    @Test fun `several habits at once, in one write`() {
        val j = journal().apply { add("A"); add("B"); add("C") }
        val ids = listOf(j.id("A"), j.id("C"))
        ids.forEach { j.toggle(it, wednesday) }
        assertEquals(2, memory.entries.size)
        j.setArchived(ids, true)
        assertEquals(listOf("B"), j.habits!!.map { it.name })
        assertEquals(listOf("A", "C"), j.archived.map { it.name })
        j.setArchived(ids, false)
        assertEquals(listOf("A", "B", "C"), j.habits!!.map { it.name })
        j.setArchived(ids, true)
        j.delete(ids + "unknown")
        assertEquals(listOf("B"), journal().habits!!.map { it.name })
        assertTrue(memory.entries.isEmpty())
    }

    @Test fun `reordering is saved, skips archived habits and has its own time`() {
        val j = journal().apply { add("A"); add("B"); add("C"); add("D") }
        j.setArchived(listOf(j.id("B")), true)
        val before = memory.habits.values.associateBy { it.name }
        j.move(j.id("C"), -1)
        assertEquals(listOf("C", "A", "D"), j.habits!!.map { it.name })
        assertEquals(listOf("C", "A", "D"), journal().habits!!.map { it.name }) // survives a restart
        val after = memory.habits.values.associateBy { it.name }
        assertEquals(before["D"], after["D"]) // not moved, not touched
        assertEquals(before["C"]!!.updatedAt, after["C"]!!.updatedAt)
        assertTrue(after["C"]!!.positionUpdatedAt > before["C"]!!.positionUpdatedAt)
        j.setArchived(listOf(j.id("C")), true)
        j.setArchived(j.archived.map { it.id }, false)
        assertEquals(listOf("C", "B", "A", "D"), j.habits!!.map { it.name })
    }

    @Test fun `the ends of the list and unknown habits do not move`() {
        val j = journal().apply { add("A"); add("B") }
        val before = memory.habits.toMap()
        j.move(j.id("A"), -1); j.move(j.id("B"), 1); j.move("unknown", 1)
        assertEquals(before, memory.habits.toMap())
    }

    @Test fun `new habits come last after reordering and deleting`() {
        val j = journal().apply { add("A"); add("B"); add("C") }
        j.move(j.id("C"), -1)
        j.id("A").let { j.setArchived(listOf(it), true); j.delete(listOf(it)) }
        j.add("D")
        assertEquals(listOf("C", "B", "D"), journal().habits!!.map { it.name })
    }

    @Test fun `a failed reorder is taken back`() {
        val j = journal().apply { add("A"); add("B") }
        memory.broken = true
        j.move(j.id("B"), -1)
        assertEquals(listOf("A", "B"), j.habits!!.map { it.name })
        assertTrue(j.saveFailed)
    }

    @Test fun `a failed delete brings the habit and its entries back`() {
        val j = journal().apply { add("A") }
        val a = j.id("A")
        j.toggle(a, wednesday)
        j.setArchived(listOf(a), true)
        memory.broken = true
        j.delete(listOf(a))
        assertTrue(j.saveFailed)
        assertEquals(listOf("A"), j.archived.map { it.name })
        assertTrue(j.isDone(a, wednesday))
    }

    @Test fun `a failed write is taken back and reported until the next good one`() {
        val j = journal().apply { add("A") }
        memory.broken = true
        j.toggle(j.id("A"), wednesday)
        assertTrue(j.saveFailed)
        assertFalse(j.isDone(j.id("A"), wednesday))
        memory.broken = false
        j.toggle(j.id("A"), wednesday)
        assertFalse(j.saveFailed)
        assertTrue(j.isDone(j.id("A"), wednesday))
    }

    @Test fun `quick taps on a slow phone end with the last state`() {
        val io = Queue()
        val main = Queue()
        val j = Journal(memory.apply { save(listOf(Habit("h", "A", null, 0, false, 0, 0))) }, io, main, clock("2026-11-25T12:00:00Z"))
        assertNull(j.habits)
        io.run(); main.run()
        repeat(5) { j.toggle("h", wednesday) }
        assertTrue(j.isDone("h", wednesday))
        io.run(); main.run()
        assertTrue(memory.entries[EntryKey("h", wednesday)]!!.done)
    }

    @Test fun `a tap made while reading back after a failure is not lost`() {
        val io = Queue()
        val main = Queue()
        val j = Journal(memory.apply { save(listOf(Habit("h", "A", null, 0, false, 0, 0))) }, io, main, clock("2026-11-25T12:00:00Z"))
        io.run(); main.run()
        memory.broken = true
        j.toggle("h", wednesday)
        io.run(); memory.broken = false
        main.run() // starts reading back
        io.run()
        j.toggle("h", wednesday.minusDays(1))
        repeat(3) { main.run(); io.run() }
        main.run()
        assertTrue(j.isDone("h", wednesday.minusDays(1)))
        assertFalse(j.isDone("h", wednesday))
    }
    @Test fun `first habit introduction is armed only after its write succeeds`() {
        val io = Queue()
        val j = Journal(memory, io, now, clock("2026-11-25T12:00:00Z"))
        io.run()
        assertEquals("new", j.firstUse.state)
        j.add("Water")
        assertEquals("new", j.firstUse.state)
        io.run()
        assertEquals("pending", j.firstUse.state)
    }

    @Test fun `a failed first addition keeps the empty journal invitation`() {
        val j = journal()
        memory.broken = true
        j.add("Water")
        assertTrue(j.saveFailed)
        assertTrue(j.habits!!.isEmpty())
        assertEquals("new", j.firstUse.state)
    }

}

class HabitTest {
    private fun day(text: String) = LocalDate.parse(text)

    @Test fun weeks() {
        assertEquals(day("2026-11-23"), day("2026-11-25").monday())
        assertEquals(day("2026-11-23"), day("2026-11-29").monday())
        assertEquals(day("2026-12-28"), day("2027-01-01").monday())
        assertEquals(day("2027-01-03"), weekFrom(day("2026-12-28")).last())
        assertEquals(day("2028-02-29"), weekFrom(day("2028-02-28"))[1]) // leap year
        assertEquals(day("2027-03-28"), weekFrom(day("2027-03-22")).last()) // summer time starts
    }

    @Test fun `current week follows the calendar, an older one stays`() {
        val sunday = day("2026-11-29")
        val wednesday = day("2026-11-25")
        assertEquals(day("2026-11-30"), shownDate(sunday, sunday, day("2026-11-30"), wholeWeek = false)) // today's page follows
        assertEquals(day("2026-11-30"), shownDate(day("2026-11-24"), sunday, day("2026-11-30"), wholeWeek = true)) // so does today's week
        assertEquals(day("2026-11-24"), shownDate(day("2026-11-24"), sunday, day("2026-11-30"), wholeWeek = false)) // an older day stays
        assertEquals(day("2026-11-16"), shownDate(day("2026-11-16"), sunday, day("2026-11-30"), wholeWeek = true)) // an older week stays
        assertEquals(day("2026-11-24"), shownDate(day("2026-11-24"), wednesday, wednesday, wholeWeek = false)) // nothing changed
        assertEquals(day("2026-11-10"), shownDate(day("2026-11-16"), sunday, day("2026-11-10"), wholeWeek = false)) // clock set back
        // New Year: today's day and today's week follow into January; the week of 29 Dec 2025 holds both years.
        assertEquals(day("2026-01-01"), shownDate(day("2025-12-31"), day("2025-12-31"), day("2026-01-01"), wholeWeek = false))
        assertEquals(day("2026-01-01"), shownDate(day("2025-12-29"), day("2025-12-31"), day("2026-01-01"), wholeWeek = true))
        assertEquals(day("2025-12-29"), day("2026-01-01").monday())
        assertEquals(day("2028-03-01"), shownDate(day("2028-02-29"), day("2028-02-29"), day("2028-03-01"), wholeWeek = false))
    }

    @Test fun names() {
        assertEquals("A b", cleanName(" A \n b "))
        assertNull(cleanName(" \t"))
        assertEquals(HABIT_NAME_MAX, cleanName("x".repeat(99))!!.length)
    }

    @Test fun monograms() {
        assertEquals(listOf("Sp", "Ży", "A", "5", "🙂", ""), listOf("spacer", "żywność", "a", "5 szklanek", "🙂 uśmiech", "").map(::monogram))
        assertEquals("X", monogram("x 2"))
    }

}
