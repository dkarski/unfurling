package dev.dkarski.unfurling.devtools

import android.app.Activity
import android.content.Context
import android.os.Bundle
import dev.dkarski.unfurling.HabitsApp
import dev.dkarski.unfurling.data.Entry
import dev.dkarski.unfurling.data.EntryKey
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.HabitDatabase
import dev.dkarski.unfurling.data.Migration
import dev.dkarski.unfurling.data.Migrations
import dev.dkarski.unfurling.data.SettingsStore
import dev.dkarski.unfurling.data.exchange.*
import dev.dkarski.unfurling.ui.style.*
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import kotlin.concurrent.thread

/**
 * Debug only, for adb. An activity, because MuditaOS skipped explicit broadcasts from the shell.
 * `--ez dbtest true`: the real SQLite on the real phone, in a file of its own; result in files/dbtest.txt (scripts/dbtest.sh).
 * `--el holdIoMs 30000`: hold the journal executor for delayed-I/O UI regression, .test only.
 * `--ei days 1 [--ez refresh false]`: shifts the app's clock, not the phone's; back with 0 or a restart of the app.
 */
class DevActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.hasExtra("holdIoMs")) {
            check(packageName == "dev.dkarski.unfurling.test")
            val app = application as HabitsApp
            val millis = intent.getLongExtra("holdIoMs", 0).coerceIn(0, 30_000)
            app.io.execute {
                val marker = File(app.filesDir, "io-hold.txt")
                marker.writeText("holding")
                try { Thread.sleep(millis) } finally { marker.writeText("ready") }
            }
        }
        if (intent.hasExtra("days")) {
            val journal = (application as HabitsApp).journal
            journal.clock = Clock.offset(Clock.systemDefaultZone(), Duration.ofDays(intent.getIntExtra("days", 0).toLong()))
            if (intent.getBooleanExtra("refresh", true)) journal.refreshToday()
        }
        intent.getStringExtra("exchange")?.let { action ->
            check(packageName == "dev.dkarski.unfurling.test") { "Exchange automation is only allowed in .test" }
            val app = application as HabitsApp
            app.io.execute {
                val result = runCatching {
                    val state = app.exchange.state()
                    when (action) {
                        "import" -> app.exchange.replace(packageFromFile(File(app.filesDir, "exchange-in.unfurling").readBytes()), state, "file", System.currentTimeMillis())
                        "undo" -> app.exchange.undo(state, checkNotNull(app.exchange.lastImport()), System.currentTimeMillis())
                        "export" -> Unit
                        else -> error("Unknown exchange test operation")
                    }
                    File(app.filesDir, "exchange-out.unfurling").writeBytes(packageToFile(toPackage(app.exchange.state(), System.currentTimeMillis())))
                }
                File(app.filesDir, "exchange-result.txt").writeText(result.fold({ "PASS" }, { "FAIL ${it.stackTraceToString()}" }))
            }
        }
        intent.getStringExtra("crashExchange")?.let { stage ->
            check(packageName == "dev.dkarski.unfurling.test")
            val app = application as HabitsApp
            app.io.execute {
                val name = "crash-exchange.db"
                val prefs = "crash-exchange"
                val expectation = File(app.filesDir, "crash-expected.unfurling")
                val result = File(app.filesDir, "crash-result.txt")
                if(stage == "verify") {
                    val checked = runCatching {
                        HabitDatabase(app, name).use { db ->
                            val exchange = JournalExchange(db, SettingsStore(app, db, prefs))
                            check(packageToFile(toPackage(exchange.state(), 1000)).contentEquals(expectation.readBytes())) { "state differs after process death" }
                            check((exchange.lastImport() != null) == File(app.filesDir, "crash-copy-expected.txt").readText().toBoolean()) { "copy differs after process death" }
                        }
                    }
                    result.writeText(checked.fold({ "PASS" }, { "FAIL ${it.stackTraceToString()}" }))
                } else {
                    app.deleteDatabase(name)
                    app.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().commit()
                    HabitDatabase(app, name).use { db ->
                        val settings = SettingsStore(app, db, prefs)
                        val exchange = JournalExchange(db, settings)
                        exchange.state()
                        db.save(listOf(Habit("00000000-0000-0000-0000-000000000001", "Before", "walk", 0, false, 1, 10)), 10)
                        val before = exchange.state()
                        val incoming = toPackage(before, 1000).copy(habits = toPackage(before, 1000).habits.map { it.copy(name = "After") },
                            habitsClock = PackageClock(30, 0), settings = PackageSettings(PackageClock(40, 0), mapOf("mark" to "Chain", "scale" to "L", "layout" to "Boxes")))
                        val expected = if(stage == "before") before else fromPackage(incoming, before)
                        expectation.writeBytes(packageToFile(toPackage(expected, 1000)))
                        File(app.filesDir, "crash-copy-expected.txt").writeText((stage != "before").toString())
                        result.writeText("armed")
                        if(stage == "before") db.beforeCommit = { Runtime.getRuntime().halt(0) }
                        exchange.replace(incoming, before, "file", 1000)
                        Runtime.getRuntime().halt(0)
                    }
                }
            }
        }
        if (intent.getBooleanExtra("dbtest", false)) {
            val app = applicationContext
            thread {
                val result = runCatching { test(app) }
                app.deleteDatabase(FILE)
                File(app.filesDir, "dbtest.txt").writeText(result.fold({ "PASS $it" }, { "FAIL ${it.stackTraceToString()}" }))
            }
        }
        finish()
    }

    private fun test(context: Context): String {
        fun open(migrations: List<Migration> = Migrations) = HabitDatabase(context, FILE, migrations)
        val file = context.getDatabasePath(FILE)
        context.deleteDatabase(FILE)
        val habit = Habit("id-1", "Żółw „x'y”", "walk", 0, archived = false, createdAt = 10, updatedAt = 20, positionUpdatedAt = 30)
        val key = EntryKey(habit.id, LocalDate.of(2028, 2, 29))
        val entry = Entry(done = false, updatedAt = 1_795_000_000_123)

        // The first released structure (version 1), filled the way that version did it.
        open(emptyList()).use { db ->
            db.writableDatabase.execSQL("INSERT INTO habit (id, name, icon, position, archived, created_at, updated_at) VALUES ('id-1', 'Old', NULL, 0, 0, 10, 20)")
            db.writableDatabase.execSQL("INSERT INTO entry VALUES (?, ?, 1, 5)", arrayOf(key.habitId, key.date.toString()))
        }
        open().use { db ->
            check(db.habits() == listOf(Habit("id-1", "Old", null, 0, false, 10, 20, positionUpdatedAt = 10))) { "upgrade 1-2: ${db.habits()}" }
            check(db.entries() == mapOf(key to Entry(true, 5))) { "upgrade 1-2: ${db.entries()}" }
            db.save(key, entry)
            db.save(listOf(habit.copy(createdAt = 99))) // the entry must survive, createdAt must not change
            check(runCatching { db.save(key.copy(habitId = "unknown"), entry) }.isFailure) { "entry without a habit" }
        }
        fun HabitDatabase.checkData(step: String) {
            check(habits() == listOf(habit)) { "$step: ${habits()}" }
            check(entries() == mapOf(key to entry)) { "$step: ${entries()}" }
        }
        open().use { db ->
            db.checkData("reopen")
            val other = habit.copy(id = "id-2")
            db.save(listOf(other, habit.copy(id = "id-3")))
            db.save(key.copy(habitId = other.id), entry)
            db.delete(listOf("id-2", "id-3"))
            db.checkData("delete of other habits")
        }

        val newer = Migrations + listOf<Migration>({ it.execSQL("ALTER TABLE habit ADD COLUMN goal TEXT") }, { it.execSQL("ALTER TABLE entry ADD COLUMN note TEXT") })
        open(newer.dropLast(1)).use { it.checkData("next upgrade") }
        open(newer).use {
            it.checkData("upgrade after it")
            check(it.readableDatabase.version == newer.size + 1) { "version" }
            it.readableDatabase.rawQuery("SELECT goal FROM habit", null).close()
            it.readableDatabase.rawQuery("SELECT note FROM entry", null).close()
        }
        open().use { db -> check(runCatching { db.habits() }.isFailure) { "older app opened a newer file" } }
        open(newer).use { it.checkData("after refused downgrade") }
        context.deleteDatabase(FILE)
        open(newer).use { it.readableDatabase.rawQuery("SELECT goal, position_updated_at FROM habit", null).close() } // fresh install at the newest version
        context.deleteDatabase(FILE)

        testExchange(context)
        testSelectiveExchange(context)
        val rows = 10 * 365 * 5
        open().use { db ->
            db.save(List(10) { habit.copy(id = "h$it", position = it) })
            db.writableDatabase.beginTransaction()
            repeat(rows) { db.save(EntryKey("h${it % 10}", LocalDate.of(2026, 1, 1).plusDays(it / 10L)), entry) }
            db.writableDatabase.setTransactionSuccessful()
            db.writableDatabase.endTransaction()
        }
        val start = System.nanoTime()
        val loaded = open().use { it.habits(); it.entries().size }
        check(loaded == rows) { "loaded $loaded" }
        val ms = (System.nanoTime() - start) / 1_000_000
        val writeStart = System.nanoTime()
        open().use { db -> repeat(10) { db.save(key.copy(habitId = "h1", date = key.date.plusDays(it.toLong())), entry.copy(updatedAt = it.toLong())) } }
        val writeUs = (System.nanoTime() - writeStart) / 10_000
        fun pragma(name: String) = open().use { db -> db.writableDatabase.rawQuery("PRAGMA $name", null).use { it.moveToFirst(); it.getString(0) } }
        val modes = "journal_mode ${pragma("journal_mode")}, synchronous ${pragma("synchronous")}"

        file.outputStream().use { it.write(ByteArray(8192) { 7 }) }
        check(runCatching { open().use { it.habits() } }.isFailure) { "a damaged file was read" }
        check(file.length() == 8192L) { "a damaged file was replaced" }
        return "load of $rows rows $ms ms, one write $writeUs us, $modes"
    }

    private fun testExchange(context: Context) {
        val name = "exchange-test.db"
        val prefs = "exchange-test"
        context.deleteDatabase(name)
        context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().commit()
        // Upgrade an existing v2 journal: undone entries count as edits too.
        HabitDatabase(context, name, Migrations.take(1)).use { db ->
            db.writableDatabase.execSQL("INSERT INTO habit VALUES ('00000000-0000-0000-0000-000000000001', 'Before', NULL, 0, 0, 10, 20, 30)")
            db.writableDatabase.execSQL("INSERT INTO entry VALUES ('00000000-0000-0000-0000-000000000001', '2026-11-01', 0, 50)")
        }
        HabitDatabase(context, name).use { db ->
            val settings = SettingsStore(context, db, prefs)
            val exchange = JournalExchange(db, settings)
            val original = exchange.state()
            check(original.habitsClock == CollectionClock(50, 0)) { "migration clocks" }
            check(original.settingsClock == CollectionClock())
            val id = original.habits.single().id
            val key = EntryKey(id, LocalDate.of(2026, 11, 1))
            db.save(key, Entry(true, 51), 1)
            check(exchange.state().habitsClock.lastEdit == 51L) { "backward clock" }
            val before = exchange.state()
            db.writableDatabase.execSQL("CREATE TRIGGER fail_entry BEFORE INSERT ON entry BEGIN SELECT RAISE(ABORT, 'test'); END")
            check(runCatching { db.save(key, Entry(false, 52), 52) }.isFailure)
            check(exchange.state() == before) { "failed write moved the clock" }
            db.writableDatabase.execSQL("DROP TRIGGER fail_entry")
            val p = toPackage(before, 1000).copy(habitsClock = PackageClock(200, 0),
                habits = listOf(PackageHabit("00000000-0000-0000-0000-000000000002", "After", "future-icon", true, 0, listOf(key.date))),
                settings = PackageSettings(PackageClock(300, 0), mapOf("mark" to "Future", "scale" to "M", "layout" to "Sheet")))
            val raw = settings.rawExchangeValues()
            db.writableDatabase.execSQL("CREATE TRIGGER fail_copy BEFORE INSERT ON last_import BEGIN SELECT RAISE(ABORT, 'test'); END")
            check(runCatching { exchange.replace(p, before, "file", 1000) }.isFailure)
            check(exchange.state() == before && exchange.lastImport() == null) { "H2 partial replacement" }
            check(settings.rawExchangeValues() == raw) { "look not rolled back" }
            db.writableDatabase.execSQL("DROP TRIGGER fail_copy")
            db.writableDatabase.execSQL("CREATE TRIGGER fail_appearance BEFORE INSERT ON appearance BEGIN SELECT RAISE(ABORT, 'test'); END")
            check(runCatching { exchange.replace(p, before, "file", 1000) }.isFailure)
            check(exchange.state() == before) { "appearance failure changed database" }
            db.writableDatabase.execSQL("DROP TRIGGER fail_appearance")
            db.save(key, Entry(false, 52), 1)
            val newer = exchange.state()
            check(runCatching { exchange.replace(p, before, "file", 1000) }.exceptionOrNull() is StaleJournalException)
            check(exchange.state() == newer && settings.rawExchangeValues() == raw) { "stale replacement" }
            exchange.replace(p, newer, "file", 1000)
            val imported = exchange.state()
            check(imported.habitsClock == CollectionClock(200, 200))
            check(imported.settingsClock == CollectionClock(300, 300))
            check(imported.habits.single().createdAt == 0L && imported.habits.single().icon == "future-icon")
            check(db.entries().values.all { it.done && it.updatedAt == 200L })
            check(settings.style == AppStyle(HabitLayout.Sheet, Scale.M, DoneMark.Fill)) { "unknown setting fallback" }
            check(settings.rawExchangeValues()["mark"] == "Future")
            check(exchange.lastImport()!!.source == "file")
            check(packageFromFile(exchange.lastImport()!!.bytes).habits.single().id == id)
            // A second import replaces the one copy, undo consumes it and is a local edit.
            exchange.replace(p.copy(habitsClock = PackageClock(400, 200)), imported, "qr", 2000)
            val second = exchange.state()
            val copy = exchange.lastImport()!!
            check(copy.source == "qr" && copy.at == 2000L)
            exchange.undo(second, copy, 10)
            val restored = exchange.state()
            check(restored.habits == imported.habits.map { it.copy(updatedAt = 200, positionUpdatedAt = 200) })
            check(restored.habitsClock == CollectionClock(401, 400))
            check(restored.settingsClock == CollectionClock(301, 300))
            check(exchange.lastImport() == null)
            val styleClock = restored.settingsClock.lastEdit
            settings.style = AppStyle()
            check(exchange.state().settingsClock.lastEdit > styleClock)
            val same = exchange.state()
            settings.style = settings.style
            check(exchange.state() == same) { "unchanged look moved clock" }
            val h = same.habits.single()
            db.delete(listOf(h.id), 1)
            check(exchange.state().habits.isEmpty() && exchange.state().habitsClock.lastEdit == 402L)
        }
        context.deleteDatabase(name)
        context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** Real SQLite: selection, migration, rollback, unknown values and stale undo identity. */
    private fun testSelectiveExchange(context: Context) {
        for(scope in listOf(ImportScope(true, false), ImportScope(false, true), ImportScope())) {
            val name = "selective-test.db"
            val prefs = "selective-test"
            context.deleteDatabase(name)
            context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().putString("style_mark", "FutureMark").commit()
            // Persist a v3 copy to exercise the real migration rather than constructing only a new schema.
            HabitDatabase(context, name, Migrations.take(2)).use { db ->
                db.writableDatabase.execSQL("INSERT INTO habit VALUES ('00000000-0000-0000-0000-000000000001', 'Before', 'walk', 0, 0, 1, 10, 10)")
                db.writableDatabase.execSQL("UPDATE clock SET last_edit = 10 WHERE collection = 'habits'")
                db.writableDatabase.execSQL("INSERT INTO entry VALUES ('00000000-0000-0000-0000-000000000001', '2026-11-01', 0, 10)")
                val snapshot = db.journalState { mapOf("mark" to "FutureMark") }
                db.writableDatabase.execSQL("INSERT INTO last_import VALUES (1, 'file', 1, 10, ?)", arrayOf(packageToFile(toPackage(snapshot, 1000))))
            }
            HabitDatabase(context, name).use { db ->
                val settings = SettingsStore(context, db, prefs)
                val exchange = JournalExchange(db, settings)
                var before = exchange.state()
                val legacyCopy = exchange.lastImport()!!
                check(legacyCopy.scope == ImportScope() && legacyCopy.token == null)
                exchange.undo(before, legacyCopy, 0)
                before = exchange.state()
                check(exchange.lastImport() == null && before.habits.single().name == "Before")
                // Undo restores wire semantics; reinsert an undone row to check preservation by appearance-only import.
                db.writableDatabase.execSQL("INSERT OR REPLACE INTO entry VALUES ('00000000-0000-0000-0000-000000000001', '2026-11-01', 0, 10)")
                check(before.settings["mark"] == "FutureMark") { "unknown legacy value lost" }
                check(before.settingsClock == CollectionClock(1, 0)) { "legacy undo clock" }
                val incoming = toPackage(before, 1000).copy(habits = toPackage(before, 1000).habits.map { it.copy(name = "Incoming") },
                    habitsClock = PackageClock(30, 0), settings = PackageSettings(PackageClock(40, 0), mapOf("mark" to "Chain", "scale" to "M", "layout" to "Boxes")))
                check(exchange.replace(incoming, before, "file", 1000, scope))
                val imported = exchange.state()
                check(imported.habits.single().name == if(scope.habits) "Incoming" else "Before")
                if(!scope.habits) check(db.entries().values.single().done == false) { "unselected undone row was rewritten" }
                check(imported.settings["mark"] == if(scope.settings) "Chain" else "FutureMark")
                val copy = exchange.lastImport()!!
                check(!exchange.replace(toPackage(imported, 1100), imported, "file", 1100, scope)) { "same selection wrote a copy" }
                check(sameImport(exchange.lastImport(), copy)) { "same selection consumed undo" }
                if(!scope.habits) db.save(imported.habits.map { it.copy(name = "Later") }, 60)
                if(!scope.settings) settings.style = AppStyle(mark = DoneMark.Date)
                val edited = exchange.state()
                check(!changedSince(edited, copy)) { "unselected edit warned about lost changes" }
                exchange.undo(edited, copy, 1)
                val restored = exchange.state()
                check(restored.habits.single().name == if(scope.habits) "Before" else "Later")
                check(restored.settings["mark"] == if(scope.settings) "FutureMark" else "Date")
                check(exchange.lastImport() == null)
                // A changed copy must be refused even if neither collection clock changed.
                exchange.replace(incoming, restored, "file", 2000, scope)
                val current = exchange.state(); val currentCopy = exchange.lastImport()!!
                db.writableDatabase.execSQL("UPDATE last_import SET token = 'another-operation'")
                check(runCatching { exchange.undo(current, currentCopy, 3000) }.exceptionOrNull() is StaleJournalException)
                check(exchange.state() == current)
                val savedCopy = exchange.lastImport()!!
                db.writableDatabase.execSQL("CREATE TRIGGER fail_copy_scope BEFORE INSERT ON last_import BEGIN SELECT RAISE(ABORT, 'test'); END")
                check(runCatching { exchange.replace(incoming.copy(habitsClock = PackageClock(100, 30), settings = incoming.settings!!.copy(clock = PackageClock(100, 40), values = mapOf("mark" to "Date", "scale" to "L", "layout" to "Grid"))), current, "file", 4000, scope) }.isFailure)
                check(exchange.state() == current && sameImport(exchange.lastImport(), savedCopy)) { "scope transaction partially committed" }
            }
            // The canonical appearance survives reopening independently of stale legacy preferences.
            HabitDatabase(context, name).use { db ->
                val settings = SettingsStore(context, db, prefs)
                val state = JournalExchange(db, settings).state()
                check(settings.rawExchangeValues()["mark"] == state.settings["mark"])
            }
            context.deleteDatabase(name)
            context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private companion object { const val FILE = "dbtest.db" }
}
