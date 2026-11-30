package dev.dkarski.unfurling.data.exchange

import dev.dkarski.unfurling.data.HabitDatabase
import dev.dkarski.unfurling.data.SettingsStore
import java.util.UUID

class StaleJournalException : Exception("The journal changed after the question")
data class LastImport(val source: String, val at: Long, val importedEdit: Long, val bytes: ByteArray,
    val scope: ImportScope = ImportScope(), val importedHabits: Long? = null, val importedSettings: Long? = null, val token: String? = null)
fun sameImport(a: LastImport?, b: LastImport) = a != null && a.token == b.token && a.at == b.at &&
    a.source == b.source && a.importedEdit == b.importedEdit && a.bytes.contentEquals(b.bytes)
fun changedSince(state: JournalState, copy: LastImport) =
    (copy.scope.habits && copy.importedHabits == null) || (copy.scope.settings && copy.importedSettings == null) ||
    (copy.scope.habits && state.habitsClock.lastEdit > (copy.importedHabits ?: copy.importedEdit)) ||
    (copy.scope.settings && state.settingsClock.lastEdit > (copy.importedSettings ?: copy.importedEdit))

/** Blocking operations, serialized on the application's journal executor. */
class JournalExchange(private val database: HabitDatabase, private val settings: SettingsStore) {
    fun state(): JournalState { settings.initialize(); return database.journalState { settings.exchangeValues() } }
    fun lastImport() = database.lastImport()
    fun replace(incoming: ExchangePackage, expected: JournalState, source: String, now: Long, selected: ImportScope = ImportScope()): Boolean {
        val scope = selected.copy(settings = selected.settings && incoming.settings != null)
        if (scope.mask == 0) return false
        val sameHabits = !scope.habits || incoming.habitsClock.lastEdit == expected.habitsClock.lastEdit
        val sameSettings = !scope.settings || incoming.settings?.values == expected.settings
        if (sameHabits && sameSettings) return false
        val next = projectImport(fromPackage(incoming, expected), expected, scope)
        val copy = LastImport(source, now, maxOf(next.habitsClock.lastEdit, next.settingsClock.lastEdit),
            packageToFile(toPackage(expected, now)), scope, next.habitsClock.lastEdit, next.settingsClock.lastEdit, UUID.randomUUID().toString())
        database.replaceJournal(next, expected, copy, scope)
        settings.refreshAppearance()
        return true
    }
    fun undo(expected: JournalState, copy: LastImport, now: Long) {
        database.replaceJournal(projectImport(fromPackage(packageFromFile(copy.bytes), expected, now), expected, copy.scope), expected, null, copy.scope, copy)
        settings.refreshAppearance()
    }
}
