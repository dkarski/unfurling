package dev.dkarski.unfurling.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import dev.dkarski.unfurling.data.exchange.*

/** Blocking; [Journal] calls it off the main thread. */
interface HabitStorage {
    fun habits(): List<Habit>
    fun entries(): Map<EntryKey, Entry>

    /** All or none. */
    fun save(habits: List<Habit>, now: Long = System.currentTimeMillis())
    fun save(key: EntryKey, entry: Entry, now: Long = System.currentTimeMillis())

    /** The habits with all their entries, all or none. */
    fun delete(habitIds: List<String>, now: Long = System.currentTimeMillis())
}

/** Takes the database from version index + 1 to index + 2. Never edit or remove one after a release. */
typealias Migration = (SQLiteDatabase) -> Unit

val Migrations: List<Migration> = listOf(
    { db -> // 2: order of habits
        db.execSQL("ALTER TABLE habit ADD COLUMN position_updated_at INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE habit SET position_updated_at = created_at")
    },
    { db -> // 3: exchange clocks and the single safety copy
        db.execSQL("CREATE TABLE clock (collection TEXT NOT NULL PRIMARY KEY, last_edit INTEGER NOT NULL, base_edit INTEGER NOT NULL)")
        db.execSQL("""INSERT INTO clock VALUES ('habits', MAX(
            COALESCE((SELECT MAX(updated_at) FROM habit), 0),
            COALESCE((SELECT MAX(position_updated_at) FROM habit), 0),
            COALESCE((SELECT MAX(updated_at) FROM entry), 0)), 0)""")
        db.execSQL("INSERT INTO clock VALUES ('settings', 0, 0)")
        db.execSQL("""CREATE TABLE last_import (id INTEGER PRIMARY KEY CHECK (id = 1), source TEXT NOT NULL,
            at INTEGER NOT NULL, imported_edit INTEGER NOT NULL, bytes BLOB NOT NULL)""")
    },
    { db -> // 4: local import scope, identity and crash-atomic appearance values
        db.execSQL("ALTER TABLE last_import ADD COLUMN scope INTEGER NOT NULL DEFAULT 3")
        db.execSQL("ALTER TABLE last_import ADD COLUMN imported_habits INTEGER")
        db.execSQL("ALTER TABLE last_import ADD COLUMN imported_settings INTEGER")
        db.execSQL("ALTER TABLE last_import ADD COLUMN token TEXT")
        db.execSQL("CREATE TABLE appearance (key TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL)")
    },
)

class HabitDatabase(context: Context, name: String = "habits.db", private val migrations: List<Migration> = Migrations) :
    SQLiteOpenHelper(
        context, name, null, 1 + migrations.size,
        // The default handler deletes a damaged file. Keep it: loading then fails with a message.
        { it.close() },
    ), HabitStorage {

    init {
        setWriteAheadLoggingEnabled(false) // one file: simple backups; writes are tiny
    }

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE habit (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, icon TEXT, position INTEGER NOT NULL,
            archived INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE entry (habit_id TEXT NOT NULL REFERENCES habit(id), date TEXT NOT NULL, done INTEGER NOT NULL,
            updated_at INTEGER NOT NULL, PRIMARY KEY (habit_id, date)) WITHOUT ROWID""",
        )
        migrations.forEach { it(db) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        migrations.drop(oldVersion - 1).forEach { it(db) }

    override fun habits(): List<Habit> =
        readableDatabase.rawQuery("SELECT id, name, icon, position, archived, created_at, updated_at, position_updated_at FROM habit ORDER BY position, created_at, id", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Habit(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4) != 0, c.getLong(5), c.getLong(6), c.getLong(7)))
                }
            }
        }

    override fun entries(): Map<EntryKey, Entry> =
        readableDatabase.rawQuery("SELECT habit_id, date, done, updated_at FROM entry", null).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    put(EntryKey(c.getString(0), LocalDate.parse(c.getString(1))), Entry(c.getInt(2) != 0, c.getLong(3)))
                }
            }
        }

    // Upserts, not REPLACE: that deletes the row first and would break the references to it.
    override fun save(habits: List<Habit>, now: Long) = transaction { db ->
        habits.forEach { habit ->
            db.execSQL(
                """INSERT INTO habit (id, name, icon, position, archived, created_at, updated_at, position_updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET name = excluded.name, icon = excluded.icon, position = excluded.position,
                archived = excluded.archived, updated_at = excluded.updated_at, position_updated_at = excluded.position_updated_at""",
                arrayOf<Any?>(
                    habit.id, habit.name, habit.icon, habit.position, if (habit.archived) 1 else 0,
                    habit.createdAt, habit.updatedAt, habit.positionUpdatedAt,
                ),
            )
        }
        tick(db, "habits", now)
    }

    override fun save(key: EntryKey, entry: Entry, now: Long) = transaction { db ->
        db.execSQL(
            """INSERT INTO entry (habit_id, date, done, updated_at) VALUES (?, ?, ?, ?)
            ON CONFLICT (habit_id, date) DO UPDATE SET done = excluded.done, updated_at = excluded.updated_at""",
            arrayOf<Any?>(key.habitId, key.date.toString(), if (entry.done) 1 else 0, entry.updatedAt),
        )
        tick(db, "habits", now)
    }

    override fun delete(habitIds: List<String>, now: Long) = transaction { db ->
        habitIds.forEach { id ->
            db.delete("entry", "habit_id = ?", arrayOf(id))
            db.delete("habit", "id = ?", arrayOf(id))
        }
        tick(db, "habits", now)
    }

    private fun clock(db: SQLiteDatabase, collection: String): CollectionClock =
        db.rawQuery("SELECT last_edit, base_edit FROM clock WHERE collection = ?", arrayOf(collection)).use {
            check(it.moveToFirst()); CollectionClock(it.getLong(0), it.getLong(1))
        }

    private fun tick(db: SQLiteDatabase, collection: String, now: Long) {
        val old = clock(db, collection)
        putClock(db, collection, old.copy(lastEdit = editTime(now, old.lastEdit)))
    }

    private fun putClock(db: SQLiteDatabase, collection: String, value: CollectionClock) = db.execSQL(
        "UPDATE clock SET last_edit = ?, base_edit = ? WHERE collection = ?",
        arrayOf(value.lastEdit, value.baseEdit, collection),
    )

    /** Settings are read inside the same critical section as the journal and clocks. */
    fun journalState(settings: () -> Map<String, String>): JournalState = transaction { db ->
        JournalState(habits(), entries().filterValues { it.done }.keys, settings(), clock(db, "habits"), clock(db, "settings"))
    }

    fun lastImport(): LastImport? = synchronized(this) {
        readableDatabase.rawQuery("SELECT source, at, imported_edit, bytes, scope, imported_habits, imported_settings, token FROM last_import WHERE id = 1", null).use {
            if (it.moveToFirst()) LastImport(it.getString(0), it.getLong(1), it.getLong(2), it.getBlob(3), ImportScope.fromMask(it.getInt(4)), if (it.isNull(5)) null else it.getLong(5), if (it.isNull(6)) null else it.getLong(6), it.getString(7)) else null
        }
    }

    /** Imported settings and their clocks share SQLite's durability boundary. */
    fun initializeAppearance(legacy: Map<String, String>): Map<String, String> = transaction { db ->
        val initialized = db.rawQuery("SELECT value FROM appearance WHERE key = '__initialized'", null).use { it.moveToFirst() }
        if (!initialized) putAppearance(db, legacy)
        appearance(db)
    }
    private fun appearance(db: SQLiteDatabase): Map<String, String> =
        db.rawQuery("SELECT key, value FROM appearance WHERE key != '__initialized'", null).use { c ->
            buildMap { while(c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }
    private fun putAppearance(db: SQLiteDatabase, values: Map<String, String>) {
        db.delete("appearance", null, null)
        db.execSQL("INSERT INTO appearance VALUES ('__initialized', '1')")
        values.forEach { (key, value) -> db.execSQL("INSERT INTO appearance VALUES (?, ?)", arrayOf(key, value)) }
    }
    fun changeStyle(now: Long, values: Map<String, String>) = transaction { db ->
        putAppearance(db, values)
        tick(db, "settings", now)
    }
    fun replaceJournal(next: JournalState, expected: JournalState, copy: LastImport?,
        scope: ImportScope = ImportScope(), expectedUndo: LastImport? = null) = transaction { db ->
        if (clock(db, "habits").lastEdit != expected.habitsClock.lastEdit ||
            clock(db, "settings").lastEdit != expected.settingsClock.lastEdit) throw StaleJournalException()
        if (expectedUndo != null && !sameImport(lastImport(), expectedUndo)) throw StaleJournalException()
        db.delete("last_import", null, null)
        copy?.let {
            db.execSQL("INSERT INTO last_import VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf(it.source, it.at, it.importedEdit, it.bytes, it.scope.mask, it.importedHabits, it.importedSettings, it.token))
        }
        if (scope.habits) {
            db.delete("entry", null, null)
            db.delete("habit", null, null)
            for (h in next.habits) db.execSQL(
                "INSERT INTO habit (id, name, icon, position, archived, created_at, updated_at, position_updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf(h.id, h.name, h.icon, h.position, if (h.archived) 1 else 0, h.createdAt, h.updatedAt, h.positionUpdatedAt),
            )
            for ((key, entry) in entriesOf(next)) db.execSQL("INSERT INTO entry VALUES (?, ?, 1, ?)", arrayOf(key.habitId, key.date.toString(), entry.updatedAt))
            putClock(db, "habits", next.habitsClock)
        }
        if (scope.settings) {
            putAppearance(db, next.settings)
            putClock(db, "settings", next.settingsClock)
        }
    }

    /** Fault injection for the disposable debug database; production leaves this unset. */
    internal var beforeCommit: (() -> Unit)? = null

    private fun <T> transaction(block: (SQLiteDatabase) -> T): T = synchronized(this) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = block(db)
            beforeCommit?.invoke()
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }
}
