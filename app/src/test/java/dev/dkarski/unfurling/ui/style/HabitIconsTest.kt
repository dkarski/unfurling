package dev.dkarski.unfurling.ui.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitIconsTest {
    private val all = HabitIcons.keys.toList()

    @Test fun `free icons first, in the order of the picker`() {
        val used = setOf("walk", "book-open")
        val shown = suggestedIcons(used, null, 23)
        assertEquals(23, shown.size)
        assertTrue(shown.none { it in used })
        assertEquals(shown.sortedBy { all.indexOf(it) }, shown)
    }

    @Test fun `the icon of the edited habit is always there`() {
        assertTrue("briefcase" in suggestedIcons(emptySet(), "briefcase", 23))
        assertTrue("walk" in suggestedIcons(setOf("walk"), "walk", 23)) // shared with another habit
        assertEquals(23, suggestedIcons(setOf("walk"), "walk", 23).size)
    }

    @Test fun `used icons fill the rest when there are too few free ones`() {
        val used = all.take(30).toSet()
        val shown = suggestedIcons(used, null, 23)
        assertEquals(23, shown.toSet().size)
        assertTrue(shown.containsAll(all - used))
        assertEquals(23, suggestedIcons(all.toSet(), null, 23).size)
    }

    @Test fun `an unknown key is not shown`() {
        assertFalse("from-the-future" in suggestedIcons(setOf("from-the-future"), "from-the-future", 23))
    }

    @Test fun `the picker holds every offered icon`() = assertTrue(all.size == 6 * 9 - 1) // one cell is "No icon"

    @Test fun `previously retired icons remain readable and are offered again`() {
        assertTrue("star" in all)
        assertTrue(habitIconRes("star") != null)
    }
}
