package dev.dkarski.unfurling.ui.week

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import dev.dkarski.unfurling.ui.components.dottedStroke
import dev.dkarski.unfurling.ui.style.HabitLayout

/** Sheet lines: solid after the icons, dotted between days. */
internal fun DrawScope.columnLine(color: Color, first: Boolean) {
    val w = if (first) 2.dp.toPx() else 1.5f
    val dots = if (first) null else PathEffect.dashPathEffect(floatArrayOf(3f, 4f))
    drawLine(color, Offset(w / 2, 0f), Offset(w / 2, size.height), w, pathEffect = dots)
}

/** Grid: all lines. Sheet: rows ruled, days dotted. Band: only separators inside. [future] = dotted: cannot be used yet. */
internal fun DrawScope.cellLines(layout: HabitLayout, color: Color, first: Boolean, future: Boolean) {
    fun line(from: Offset, to: Offset) {
        if (future) drawLine(color, from, to, 2f, StrokeCap.Round, dottedStroke(2f).pathEffect) else drawLine(color, from, to, 2f)
    }
    val w = size.width
    val h = size.height
    when (layout) {
        HabitLayout.Grid -> {
            line(Offset(w - 1f, 0f), Offset(w - 1f, h))
            line(Offset(0f, h - 1f), Offset(w, h - 1f))
            if (first) line(Offset(1f, 0f), Offset(1f, h))
        }
        HabitLayout.Sheet -> {
            line(Offset(0f, h - 1f), Offset(w, h - 1f))
            columnLine(color, first)
        }
        else -> if (!first) line(Offset(1f, 0f), Offset(1f, h))
    }
}

internal fun DrawScope.joinedArea(layout: HabitLayout): Rect {
    val gap = if (layout == HabitLayout.Band) 5f else 4f
    return Rect(gap, gap, size.width - gap, size.height - gap)
}

internal fun DrawScope.boxArea(week: WeekMetrics): Rect {
    // The scroll bar narrows the cells: keep a gap between boxes, and squares square.
    val w = minOf(week.boxW.dp.toPx(), size.width - 3.dp.toPx())
    val h = if (week.boxW == week.boxH) w else week.boxH.dp.toPx()
    return Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h))
}
