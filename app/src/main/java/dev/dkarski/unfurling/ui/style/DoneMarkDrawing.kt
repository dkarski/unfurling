package dev.dkarski.unfurling.ui.style

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import dev.dkarski.unfurling.ui.components.dottedStroke

/**
 * One day of one habit, for every screen and any [area]: the week, the month, a single mark in the day view.
 * [framed] = a separate box; in joined layouts the lines around the cell are the frame. [before] / [after] join
 * [DoneMark.Chain] where days follow each other; without them it is a single dot. [DoneMark.Icon] and [DoneMark.Date]
 * draw only the filled box: the caller puts the icon or the number on it.
 */
internal fun DrawScope.drawMark(
    mark: DoneMark, area: Rect, done: Boolean, framed: Boolean, future: Boolean, ink: Color, paper: Color, before: Boolean, after: Boolean,
) {
    val unit = area.minDimension
    val round = mark == DoneMark.Dot || mark == DoneMark.Chain
    val thin = if (future) 2f else if (mark == DoneMark.Hand || mark == DoneMark.Pencil) 1.5f else 2.dp.toPx()
    // A future box is of black dots: MMD avoids grey, and solid boxes were tapped in the E1 tests.
    val frame = if (future) dottedStroke(thin) else Stroke(thin)
    if (framed || round) {
        if (round) drawCircle(ink, (unit * (if (framed) 1f else 0.6f) - thin) / 2, area.center, style = frame)
        else drawRoundRect(
            ink, area.topLeft + Offset(thin / 2, thin / 2), Size(area.width - thin, area.height - thin),
            CornerRadius(3.dp.toPx()), style = frame,
        )
    }
    if (!done) return
    val fill = { drawRoundRect(ink, area.topLeft, area.size, CornerRadius(if (framed) 3.dp.toPx() else 0f)) }
    val c = area.center
    fun at(x: Float, y: Float) = Offset(c.x + x * unit, c.y + y * unit)
    fun path(points: List<Offset>) = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    val pen = Stroke((unit * 0.1f).coerceAtLeast(2.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (mark) {
        DoneMark.Check -> {
            fill()
            drawPath(path(listOf(at(-0.25f, 0f), at(-0.07f, 0.18f), at(0.25f, -0.18f))), paper, style = Stroke(unit * 0.08f, cap = StrokeCap.Square))
        }
        DoneMark.Fill, DoneMark.Icon, DoneMark.Date -> fill()
        DoneMark.Cross -> {
            drawPath(path(listOf(at(-0.27f, -0.27f), at(0.27f, 0.27f))), ink, style = pen)
            drawPath(path(listOf(at(0.27f, -0.27f), at(-0.27f, 0.27f))), ink, style = pen)
        }
        DoneMark.Dot, DoneMark.Chain -> {
            val r = unit * (if (framed) 1f else 0.6f) / 2
            if (before) drawRect(ink, Offset(0f, c.y - r * 0.45f), Size(c.x, r * 0.9f))
            if (after) drawRect(ink, Offset(c.x, c.y - r * 0.45f), Size(size.width - c.x, r * 0.9f))
            drawCircle(ink, r, c)
        }
        DoneMark.Pencil -> clipRect(area.left, area.top, area.right, area.bottom) {
            // Uneven pencil hatching; the jitter is fixed, so a redraw gives the same picture.
            val step = 3.5.dp.toPx()
            var x = area.left - area.height
            var i = 0
            while (x < area.right) {
                val jitter = ((i * 7) % 5 - 2) * 0.6f
                drawLine(ink, Offset(x + jitter, area.bottom), Offset(x + area.height - jitter, area.top), 1.6.dp.toPx())
                x += step
                i++
            }
        }
        DoneMark.Hand -> drawPath(
            Path().apply {
                val a = at(-0.3f, -0.02f); moveTo(a.x, a.y)
                val b = at(-0.08f, 0.3f); val b1 = at(-0.16f, 0.1f); quadraticTo(b1.x, b1.y, b.x, b.y)
                val e = if (framed) at(0.5f, -0.55f) else at(0.36f, -0.4f); val e1 = at(0.1f, -0.15f); quadraticTo(e1.x, e1.y, e.x, e.y)
            },
            ink, style = pen,
        )
    }
}
