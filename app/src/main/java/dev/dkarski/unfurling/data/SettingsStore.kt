package dev.dkarski.unfurling.data

import android.content.Context
import dev.dkarski.unfurling.ui.JournalView
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.savedOr

/** App preferences: language, vibration and the look. */
class SettingsStore(context: Context, private val database: HabitDatabase? = null, name: String = "settings") {
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    val firstUse = FirstUse({ prefs.getString("first_use", null) }, { prefs.edit().putString("first_use", it).apply() })

    /** Vibration on app interactions (also off when touch vibration is off in the phone settings). */
    var vibration: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, true)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATION, value).apply()

    /** BCP 47 tag of the chosen app language (see [AppLanguages]); null = follow the system language. */
    var languageTag: String?
        get() = prefs.getString(KEY_LANGUAGE, null)?.takeIf { AppLanguages.find(it) != null }
        set(value) = prefs.edit().apply { if (value == null) remove(KEY_LANGUAGE) else putString(KEY_LANGUAGE, value) }.apply()

    @Volatile private var rawStyle = legacyValues()
    /** Called on the journal executor before the UI or exchange reads the appearance. */
    fun initialize() { database?.let { rawStyle = it.initializeAppearance(legacyValues()) } }
    var style: AppStyle
        get() = appearanceOf(rawStyle)
        set(value) {
            if (style == value) return
            val next = mapOf("layout" to value.layout.name, "scale" to value.scale.name, "mark" to value.mark.name)
            if (database == null) writeExchangeValues(next)
            else { database.changeStyle(System.currentTimeMillis(), next); rawStyle = next }
        }
    private fun legacyValues(): Map<String, String> = mapOf("layout" to KEY_LAYOUT, "scale" to KEY_SCALE, "mark" to KEY_MARK)
        .mapNotNull { (key, pref) -> prefs.getString(pref, null)?.let { key to it } }.toMap()
    fun rawExchangeValues(): Map<String, String> = rawStyle.toMap()
    fun exchangeValues(): Map<String, String> = mapOf("layout" to AppStyle().layout.name, "scale" to AppStyle().scale.name,
        "mark" to AppStyle().mark.name) + rawExchangeValues()
    fun refreshAppearance() { initialize() }
    /** Standalone preferences stores are used only without a journal database. */
    fun writeExchangeValues(values: Map<String, String>) {
        check(database == null) { "Journal appearance must be written through SQLite" }
        val editor = prefs.edit()
        for ((key, pref) in mapOf("layout" to KEY_LAYOUT, "scale" to KEY_SCALE, "mark" to KEY_MARK)) {
            if (key in values) editor.putString(pref, values[key]) else editor.remove(pref)
        }
        check(editor.commit()) { "The journal look could not be saved" }
        rawStyle = values.toMap()
    }

    /** The last chosen view of the journal; the day when nothing is saved yet. */
    var view: JournalView
        get() = savedView(prefs.getString(KEY_VIEW, null))
        set(value) = prefs.edit().putString(KEY_VIEW, value.name).apply()

    /** Local QR readability preference, never part of the exchanged journal look. */
    var qrLarge: Boolean
        get() = prefs.getBoolean("qr_large", false)
        set(value) = prefs.edit().putBoolean("qr_large", value).apply()

    var dark: Boolean
        get() = prefs.getBoolean(KEY_DARK, false)
        set(value) = prefs.edit().putBoolean(KEY_DARK, value).apply()

    private companion object {
        const val KEY_LAYOUT = "style_layout"
        const val KEY_SCALE = "style_scale"
        const val KEY_MARK = "style_mark"
        const val KEY_DARK = "dark"
        const val KEY_VIEW = "view"
        const val KEY_LANGUAGE = "language"
        const val KEY_VIBRATION = "vibration"
    }
}

/** A saved journal view by name; the day when nothing (or an unknown name) is saved. */
internal fun savedView(name: String?): JournalView = savedOr(name, JournalView.Day)

/** Unknown names are kept on disk but drawn with the existing W5 defaults. */
fun appearanceOf(values: Map<String, String>): AppStyle = AppStyle().let {
    AppStyle(savedOr(values["layout"], it.layout), savedOr(values["scale"], it.scale), savedOr(values["mark"], it.mark))
}
