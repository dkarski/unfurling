package dev.dkarski.unfurling.ui.style

/**
 * The one set of visual preferences for the whole app: how things are drawn, and nothing else. Entries, rules and taps
 * are the same for every style. Each screen interprets it in its own way and keeps its own sizes (docs/DECISIONS.md, E1).
 * The defaults are the default look of the app; the names are stable keys for saving.
 */
data class AppStyle(
    val layout: HabitLayout = HabitLayout.Boxes,
    val scale: Scale = Scale.L,
    val mark: DoneMark = DoneMark.Fill,
)

enum class HabitLayout {
    /** The name above separate boxes. */
    Named,

    /** The icon and separate boxes in one row. */
    Boxes,

    /** Boxes joined into a grid. */
    Grid,

    /** A ruled sheet reaching the screen edges: solid rows, dotted days. */
    Sheet,

    /** One rounded band per habit. */
    Band;

    /** Cells are parts of a table or a band: no separate boxes. */
    val joined get() = this >= Grid
}

/** A preference, not a size: every screen maps it to its own dimensions. */
enum class Scale { S, M, L, Max }

enum class DoneMark { Check, Fill, Cross, Dot, Pencil, Hand, Icon, Date, Chain }

/** A saved name; unknown (from another version) or missing = [default]. */
inline fun <reified T : Enum<T>> savedOr(name: String?, default: T): T = enumValues<T>().find { it.name == name } ?: default
