package dev.dkarski.unfurling.data

import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.style.Scale

/**
 * Sizes of the printed sheet per orientation and size, in `cqw` (1/100 of the page width), copied from WEB's `METRICS`
 * (`Paper.tsx`): WEB is the standard of the sheet (TASK-35), so a change there is a change here. [namedRows] is what
 * one page holds when the name takes its own line (Named); [aspect] is the box's height over its width.
 */
class SheetMetrics(
    val rows: Int, val namedRows: Int, val row: Float, val band: Float, val nameLine: Float,
    val cellWidth: Float, val cellHeight: Float, val link: Float, val name: Float, val gap: Float, val icon: Float,
) {
    val aspect get() = cellHeight / cellWidth

    companion object {
        private val LANDSCAPE = mapOf(
            Scale.S to SheetMetrics(24, 13, 2.25f, 1.55f, 1.7f, 1.75f, 1.75f, 0.79f, 0.9f, 0.5f, 1.4f),
            Scale.M to SheetMetrics(20, 11, 2.75f, 2.05f, 2f, 2.05f, 2.05f, 0.92f, 1.05f, 0.6f, 1.6f),
            Scale.L to SheetMetrics(16, 9, 3.4f, 2.7f, 2.2f, 2.3f, 2.3f, 1.04f, 1.15f, 0.7f, 1.8f),
            Scale.Max to SheetMetrics(12, 7, 4.5f, 3.8f, 2.5f, 2.3f, 3.5f, 1.04f, 1.3f, 0.8f, 2.2f),
        )
        private val PORTRAIT = mapOf(
            Scale.S to SheetMetrics(24, 14, 4.85f, 3.45f, 3.3f, 3.7f, 3.7f, 1.67f, 1.75f, 1f, 2.6f),
            Scale.M to SheetMetrics(21, 12, 5.55f, 4.15f, 3.8f, 4.3f, 4.3f, 1.94f, 2f, 1.1f, 3f),
            Scale.L to SheetMetrics(18, 10, 6.5f, 5.1f, 4.2f, 5f, 5f, 2.25f, 2.2f, 1.2f, 3.4f),
            Scale.Max to SheetMetrics(14, 8, 8.3f, 6.9f, 4.9f, 6.4f, 6.4f, 2.88f, 2.6f, 1.4f, 4f),
        )

        fun of(landscape: Boolean, scale: Scale): SheetMetrics = (if (landscape) LANDSCAPE else PORTRAIT).getValue(scale)

        /** Habits on one page: fewer when the name takes its own line (Named). */
        fun rowsPerPage(landscape: Boolean, scale: Scale, layout: HabitLayout): Int =
            of(landscape, scale).let { if (layout == HabitLayout.Named) it.namedRows else it.rows }
    }
}
