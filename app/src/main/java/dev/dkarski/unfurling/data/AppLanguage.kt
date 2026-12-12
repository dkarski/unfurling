package dev.dkarski.unfurling.data

import java.text.Normalizer
import java.util.Locale

/**
 * A language the app is translated into.
 *
 * [tag] is the BCP 47 tag used to build the [Locale]; Android maps it to the matching `values-*` folder
 * (e.g. "he" -> values-iw, "id" -> values-in, "zh-Hans" -> values-b+zh+Hans).
 * [nativeName] is the language's own name, shown in the list: every speaker can read their own language,
 * whatever language the app is currently in. [englishName] is used only for search.
 */
data class AppLanguage(val tag: String, val nativeName: String, val englishName: String) {
    val locale: Locale get() = Locale.forLanguageTag(tag)
}

object AppLanguages {
    /** Languages of the app until 1.0 (docs/DECISIONS.md), in the order of the system Settings > System Language screen. */
    val system: List<AppLanguage> = listOf(
        AppLanguage("en", "English", "English"),
        AppLanguage("it", "Italiano", "Italian"),
        AppLanguage("pl", "Polski", "Polish"),
        AppLanguage("cs", "Čeština", "Czech"),
        AppLanguage("pt", "Português", "Portuguese"),
        AppLanguage("es", "Español", "Spanish"),
        AppLanguage("de", "Deutsch", "German"),
        AppLanguage("fr", "Français", "French"),
        AppLanguage("nl", "Nederlands", "Dutch"),
    )

    /** Further languages, shown under "More languages". While empty, the heading and the search are hidden. */
    val more: List<AppLanguage> = listOf(
        AppLanguage("da", "Dansk", "Danish"),
        AppLanguage("nb", "Norsk bokmål", "Norwegian"),
        AppLanguage("fi", "Suomi", "Finnish"),
        AppLanguage("sv", "Svenska", "Swedish"),
    )

    val all: List<AppLanguage> = system + more

    fun find(tag: String?): AppLanguage? = tag?.let { t -> all.firstOrNull { it.tag == t } }

    /**
     * Languages matching [query] by native name, English name, name in [uiLocale] or tag.
     * Case- and accent-insensitive ("cestina" finds "Čeština"). Runs only while the user types a query.
     */
    fun search(query: String, uiLocale: Locale): List<AppLanguage> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()
        return all.filter { lang ->
            listOf(lang.nativeName, lang.englishName, lang.locale.getDisplayName(uiLocale), lang.tag)
                .any { fold(it).contains(q) }
        }
    }

    private fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "")

    private val MARKS = Regex("\\p{Mn}+")
}
