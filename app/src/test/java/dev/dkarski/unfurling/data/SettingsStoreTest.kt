package dev.dkarski.unfurling.data

import dev.dkarski.unfurling.ui.JournalView
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsStoreTest {
    @Test fun nothingSavedOpensTheDay() = assertEquals(JournalView.Day, savedView(null))
    @Test fun unknownNameOpensTheDay() = assertEquals(JournalView.Day, savedView("Month"))
    @Test fun savedChoiceIsKept() = assertEquals(JournalView.Week, savedView("Week"))
}
