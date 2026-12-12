package dev.dkarski.unfurling.ui.week

import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.style.Scale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The left margins the web app copies in `compact/Rows.tsx` (`sides`); the Day list of both uses the same values. */
class WeekMarginTest {
    private fun margin(layout: HabitLayout, scale: Scale) = AppStyle(layout, scale).week.margin.value

    @Test fun `plain layouts take the margin of the scale`() {
        assertEquals(listOf(16f, 12f, 8f, 4f), Scale.entries.map { margin(HabitLayout.Boxes, it) })
        assertEquals(listOf(16f, 12f, 8f, 4f), Scale.entries.map { margin(HabitLayout.Grid, it) })
        assertEquals(listOf(16f, 12f, 8f, 4f), Scale.entries.map { margin(HabitLayout.Band, it) })
    }

    @Test fun `named has a fixed margin and sheet runs to the edge`() {
        assertEquals(listOf(8f, 8f, 8f, 8f), Scale.entries.map { margin(HabitLayout.Named, it) })
        assertEquals(listOf(0f, 0f, 0f, 0f), Scale.entries.map { margin(HabitLayout.Sheet, it) })
    }
}
