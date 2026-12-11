package dev.dkarski.unfurling.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    @Test fun `ordinary mobile returns keep the menu as the parent`() {
        listOf(Screen.Manage, Screen.Archived, Screen.Settings, Screen.Print).forEach {
            assertEquals(Screen.Menu, it.parent(Screen.Manage, Screen.Manage))
        }
        assertEquals(Screen.Week, Screen.Menu.parent(Screen.Manage, Screen.Manage))
    }
    @Test fun `forms return to their entry and picker returns to the draft`() {
        assertEquals(Screen.Week, Screen.HabitForm.parent(Screen.Week, Screen.Manage))
        assertEquals(Screen.Manage, Screen.HabitForm.parent(Screen.Manage, Screen.Manage))
        assertEquals(Screen.HabitForm, Screen.IconPicker.parent(Screen.Week, Screen.Manage))
        assertEquals(Screen.HabitForm, Screen.ConfirmArchive.parent(Screen.Week, Screen.HabitForm))
    }
}
