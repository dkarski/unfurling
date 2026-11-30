package dev.dkarski.unfurling.ui.week

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.style.Scale

/** How the week reads the common style, in dp (text in sp). Seven columns cap the box width, so [Scale.Max] grows upwards only. */
internal class WeekMetrics(
    val boxW: Int, val boxH: Int, val row: Int, val icon: Int, val text: Int,
    val margin: Dp, val iconColumn: Dp, val marginEnd: Dp,
)

internal val AppStyle.week: WeekMetrics
    get() {
        val margin = { dp: Int ->
            when (layout) {
                HabitLayout.Named -> 8.dp
                HabitLayout.Sheet -> 0.dp
                else -> dp.dp
            }
        }
        // Separate boxes leave space of their own at the end, so the cells get it: they are narrower than MMD's 48 dp.
        val end = { start: Dp -> if (layout == HabitLayout.Boxes) (start - 8.dp).coerceAtLeast(0.dp) else start }
        val column = { dp: Int -> if (layout == HabitLayout.Sheet) (dp + 8).dp else dp.dp }
        return when (scale) {
            Scale.S -> WeekMetrics(23, 23, 48, 24, 17, margin(16), column(40), end(margin(16)))
            Scale.M -> WeekMetrics(29, 29, 54, 26, 18, margin(12), column(40), end(margin(12)))
            Scale.L -> WeekMetrics(35, 35, 62, 30, 20, margin(8), column(36), end(margin(8)))
            Scale.Max -> WeekMetrics(43, 64, 72, 34, 22, margin(4), column(40), end(margin(4)))
        }
    }

/** For the preview in the appearance settings: the sizes the week really draws. */
internal val AppStyle.boxSize: DpSize get() = DpSize(week.boxW.dp, week.boxH.dp)

internal val AppStyle.headerHeight: Dp get() = (2 * week.text + 14).dp

internal val AppStyle.rowHeight: Dp
    get() = (week.row + when (layout) {
        HabitLayout.Named -> week.icon + 16 + 2
        HabitLayout.Band -> 6
        else -> 2
    }).dp
