package dev.dkarski.unfurling.data.exchange

/*
 * The receiver's decision (contract/EXCHANGE.md §2): reading is automatic, importing always confirmed with one
 * question about the whole package. "Newer" only when the clocks prove the sender knows everything here; an edit time
 * alone is never taken as proof.
 */

/** The two times of one collection on this device (§1). 0 = never. */
data class CollectionClock(val lastEdit: Long = 0, val baseEdit: Long = 0)

/** In the order of worry: the worst collection names the package (§2). */
enum class PackageStatus { Same, First, Newer, Unknown, Older }

/** A sender more than 5 minutes ahead makes its dates unreliable (U12). */
private const val CLOCK_SLACK_MS = 5 * 60_000L

fun collectionStatus(
    local: CollectionClock,
    incoming: PackageClock,
    clockAhead: Boolean = false,
    valuesEqual: Boolean? = null,
): PackageStatus = when {
    (incoming.lastEdit == local.lastEdit && valuesEqual != false) || valuesEqual == true -> PackageStatus.Same
    !clockAhead && incoming.lastEdit > local.lastEdit &&
        (local.lastEdit == local.baseEdit || incoming.baseEdit == local.lastEdit) -> PackageStatus.Newer
    incoming.lastEdit < local.lastEdit -> PackageStatus.Older
    else -> PackageStatus.Unknown
}

fun clockAhead(p: ExchangePackage, now: Long): Boolean {
    val limit = now + CLOCK_SLACK_MS
    return p.createdAt * 1000 > limit || p.habitsClock.lastEdit > limit || (p.settings?.clock?.lastEdit ?: 0) > limit
}

data class Decision(
    val status: PackageStatus,
    /** The journal's look differs, so the question names it in what will be replaced. */
    val appearanceChanges: Boolean,
    val clockAhead: Boolean,
    /** For the question's dates: the newer of the two collections' edits on each side (0 = never). */
    val incomingEdit: Long,
    val localEdit: Long,
)

/**
 * [appearanceEqual]: the received look draws the same as this one (unknown values read as defaults, W5). A package
 * without settings (an older sender) leaves the look as it is.
 */
fun decide(
    incoming: ExchangePackage,
    habitsClock: CollectionClock,
    settingsClock: CollectionClock,
    hasHabits: Boolean,
    appearanceEqual: Boolean,
    now: Long,
): Decision {
    val ahead = clockAhead(incoming, now)
    val habits = collectionStatus(habitsClock, incoming.habitsClock, ahead)
    val settings = incoming.settings?.let { collectionStatus(settingsClock, it.clock, ahead, appearanceEqual) } ?: PackageStatus.Same
    return Decision(
        status = if (!hasHabits) PackageStatus.First else maxOf(habits, settings),
        appearanceChanges = incoming.settings != null && !appearanceEqual,
        clockAhead = ahead,
        incomingEdit = maxOf(incoming.habitsClock.lastEdit, incoming.settings?.clock?.lastEdit ?: 0),
        localEdit = maxOf(habitsClock.lastEdit, settingsClock.lastEdit),
    )
}
