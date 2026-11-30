package dev.dkarski.unfurling

import android.app.Application
import dev.dkarski.unfurling.data.HabitDatabase
import dev.dkarski.unfurling.data.Journal
import dev.dkarski.unfurling.data.SettingsStore
import dev.dkarski.unfurling.data.exchange.JournalExchange
import java.time.Clock
import java.time.ZoneId
import java.util.concurrent.Executors

class HabitsApp : Application() {
    /** One per process: it outlives the activity recreated on a language change. */
    val io = Executors.newSingleThreadExecutor()
    val database by lazy { HabitDatabase(this) }
    val settings by lazy { SettingsStore(this, database) }
    val exchange by lazy { JournalExchange(database, settings) }
    val journal by lazy { Journal(database, io, mainExecutor, LocalClock, settings.firstUse) }
}

/** The system time in the phone's current time zone, also after it changes while the app runs. */
private object LocalClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = system(zone)
    override fun instant() = java.time.Instant.now()
}
