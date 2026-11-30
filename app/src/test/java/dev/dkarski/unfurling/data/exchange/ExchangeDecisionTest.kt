package dev.dkarski.unfurling.data.exchange

import dev.dkarski.unfurling.data.EntryKey
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ExchangeDecisionTest {
    private val now = 1_800_000_000_000L
    private val clock = CollectionClock(100, 100)
    private val settings = mapOf("mark" to "Dot", "scale" to "L", "layout" to "Boxes")
    private val habit = PackageHabit("00000000-0000-0000-0000-000000000001", "Rest", "future-icon", true, 0,
        listOf(LocalDate.of(2026, 11, 1)))
    private fun pack(last: Long = 200, base: Long = 100) = ExchangePackage(
        SenderKind.Web, now / 1000, PackageClock(last, base), listOf(habit), PackageSettings(PackageClock(100, 100), settings),
    )
    private fun decision(p: ExchangePackage = pack(), local: CollectionClock = clock, has: Boolean = true, same: Boolean = true) =
        decide(p, local, clock, has, same, now)
    private fun state() = JournalState(emptyList(), emptySet(), settings, clock, clock)

    @Test fun `U1 empty receiver asks for the first journal`() {
        assertEquals(PackageStatus.First, decision(has = false).status)
    }
    @Test fun `U2 sender knows a receiver that has not edited`() {
        assertEquals(PackageStatus.Newer, decision().status)
        assertEquals(PackageStatus.Newer, decision(pack(base = 150), CollectionClock(150, 100)).status)
    }
    @Test fun `U3 older wins even if the other collection is newer`() {
        assertEquals(PackageStatus.Older, decision(pack(99)).status)
        val p = pack().copy(settings = PackageSettings(PackageClock(99, 0), mapOf("mark" to "Fill")))
        assertEquals(PackageStatus.Older, decision(p, same = false).status)
    }
    @Test fun `U4 independent edits do not prove newer`() {
        assertEquals(PackageStatus.Unknown, decision(pack(), CollectionClock(150, 100)).status)
    }
    @Test fun `U5 equal clocks and look mean same`() {
        assertEquals(PackageStatus.Same, decision(pack(100)).status)
    }
    @Test fun `equal timestamps do not hide a different look`() {
        assertEquals(PackageStatus.Unknown, decision(pack(100), same = false).status)
    }
    @Test fun `U6 and U7 the question names only a changed look`() {
        assertTrue(decision(same = false).appearanceChanges)
        assertFalse(decision().appearanceChanges)
        assertFalse(decision(pack().copy(settings = null), same = false).appearanceChanges)
    }
    @Test fun `U12 future timestamps change newer into unknown after five minutes`() {
        assertEquals(PackageStatus.Newer, decision(pack().copy(createdAt = (now + 300_000) / 1000)).status)
        val d = decision(pack().copy(createdAt = (now + 301_000) / 1000))
        assertTrue(d.clockAhead)
        assertEquals(PackageStatus.Unknown, d.status)
        assertTrue(clockAhead(pack(now + 300_001), now))
        assertTrue(clockAhead(pack().copy(settings = PackageSettings(PackageClock(now + 300_001, 0), settings)), now))
    }
    @Test fun `U13 replacement contains only incoming habits and done days`() {
        val old = fromPackage(pack(), state())
        val next = fromPackage(pack(300).copy(habits = emptyList()), old)
        assertTrue(next.habits.isEmpty())
        assertTrue(next.done.isEmpty())
        assertEquals(CollectionClock(300, 300), next.habitsClock)
    }
    @Test fun `imported state is not a local edit and unknown values and dates survive`() {
        val imported = fromPackage(pack(), state())
        assertEquals(CollectionClock(200, 200), imported.habitsClock)
        assertEquals(0L, imported.habits.single().createdAt)
        assertEquals("future-icon", imported.habits.single().icon)
        assertEquals(setOf(EntryKey(habit.id, habit.done.single())), imported.done)
        assertTrue(entriesOf(imported).values.all { it.done && it.updatedAt == 200L })
        assertEquals(pack().habits, toPackage(imported, now).habits)
        assertEquals(PackageStatus.Newer, decision(pack(300, 200), imported.habitsClock).status)
    }
    @Test fun `H1 undo is a local edit preserves current bases and removes no raw settings`() {
        val current = fromPackage(pack(), state())
        val restored = fromPackage(pack(50).copy(settings = PackageSettings(PackageClock(50, 0), settings + ("mark" to "Future"))), current, 10)
        assertEquals(CollectionClock(201, 200), restored.habitsClock)
        assertEquals(CollectionClock(101, 100), restored.settingsClock)
        assertEquals("Future", restored.settings["mark"])
    }
    @Test fun `legacy package without settings leaves their values and clock alone`() {
        val local = state()
        val imported = fromPackage(pack().copy(settings = null), local)
        assertEquals(local.settings, imported.settings)
        assertEquals(local.settingsClock, imported.settingsClock)
    }
    @Test fun `U15 deciding and mapping never modify the local state`() {
        val local = state()
        val copy = local.copy()
        decision(); fromPackage(pack(), local)
        assertEquals(copy, local)
    }
}
