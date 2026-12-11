package dev.dkarski.unfurling.print

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.max
import kotlin.math.roundToInt

/** The fonts of the sheet: Lato, like WEB (MMD ships it). */
class SheetFonts(val regular: Typeface, val bold: Typeface)

/**
 * Draws one [SheetPage] the way WEB prints it (the desktop sheet is the standard, TASK-35): the same page, the same
 * proportions, in the same units. WEB measures the page in `cqw` (1/100 of the page width) and prints in CSS pixels
 * (96 per inch); the numbers here are those of `Paper.tsx` (PAGE, METRICS) and `printColumns.ts`, so a change there is a
 * change here, and `scripts/sheet_diff.py` shows the difference. This is the default look (Boxes, size L, filled mark);
 * other layouts, sizes and marks follow.
 */
object SheetPainter {
    private const val PX_PER_MM = 96f / 25.4f
    private const val MARGIN_MM = 12f
    private val INK = Color.rgb(0x40, 0x40, 0x40)      // journal-ink: marks and frames
    private val TEXT = Color.rgb(0x0a, 0x0a, 0x0a)     // content: names and numbers
    private val RULE = Color.rgb(0xd4, 0xd4, 0xd4)     // journal-rule: the ruled lines

    /** Sizes in cqw of the page width, per orientation (size L, Boxes). */
    private class Metrics(
        val widthMm: Float, val heightMm: Float, val titleHeight: Float, val titleSize: Float, val titleGap: Float,
        val nameColumn: Float, val weekday: Float, val day: Float, val row: Float, val cell: Float, val icon: Float,
        val name: Float, val nameGap: Float, val headerGap: Float, val singleColumn: Float,
    )

    private val LANDSCAPE = Metrics(297f, 210f, 3f, 2f, 1.2f, 15f, 0.8f, 1.1f, 3.4f, 2.3f, 1.8f, 1.15f, 0.7f, 0.6f, 14f)
    private val PORTRAIT = Metrics(210f, 297f, 4.4f, 3f, 2f, 30f, 1.6f, 2.6f, 6.5f, 5f, 3.4f, 2.2f, 1.2f, 0.6f, 14f)

    /** Lato's line box with `leading-tight` (1.25): the baseline of text whose line starts at [top]. */
    private fun Paint.baseline(top: Float, lineHeight: Float) =
        top + (lineHeight - (fontMetrics.descent - fontMetrics.ascent)) / 2 - fontMetrics.ascent

    fun draw(canvas: Canvas, page: SheetPage, fonts: SheetFonts, icon: (String) -> Drawable?) {
        val m = if (page.landscape) LANDSCAPE else PORTRAIT
        val pageW = m.widthMm * PX_PER_MM
        val pageH = m.heightMm * PX_PER_MM
        val cqw = pageW / 100f
        canvas.save()
        canvas.scale(canvas.width / pageW, canvas.height / pageH)

        val margin = MARGIN_MM * PX_PER_MM
        val tableW = pageW - 2 * margin
        val columns = if (page.landscape) 31 else page.columns.size
        val single = columns == 1
        // Every day column is one whole number of pixels (printColumns.ts); the name column takes the rest.
        val dayW = if (single) m.singleColumn * cqw else ((tableW / cqw - m.nameColumn) / columns * cqw).roundToInt().toFloat()
        val nameW = tableW - dayW * columns

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }

        // Title: a box of titleHeight, the text centred in it.
        text.typeface = fonts.bold
        text.textSize = m.titleSize * cqw
        val titleTop = margin
        canvas.drawText(page.title, margin, text.baseline(titleTop, m.titleHeight * cqw), text)

        // Header: weekday above the day number, centred over each column.
        var y = titleTop + (m.titleHeight + m.titleGap) * cqw
        val weekdaySize = m.weekday * cqw
        val daySize = m.day * cqw
        val hasWeekday = page.columns.any { it.top.isNotEmpty() }
        val hasDay = page.columns.any { it.bottom.isNotEmpty() }
        val weekdayLine = if (hasWeekday) weekdaySize * 1.25f else 0f
        val dayLine = if (hasDay) daySize * 1.25f else 0f
        text.typeface = fonts.regular
        page.columns.forEachIndexed { i, c ->
            val cx = margin + nameW + dayW * (i + 0.5f)
            if (c.top.isNotEmpty()) {
                text.textSize = weekdaySize
                canvas.drawText(c.top, cx - text.measureText(c.top) / 2, text.baseline(y, weekdayLine), text)
            }
            if (c.bottom.isNotEmpty()) {
                text.textSize = daySize
                canvas.drawText(c.bottom, cx - text.measureText(c.bottom) / 2, text.baseline(y + weekdayLine, dayLine), text)
            }
        }
        y += weekdayLine + dayLine + m.headerGap * cqw

        // Rows: a dashed rule above each, the icon and name, a framed box per day (filled when done).
        val rowH = m.row * cqw
        val cell = m.cell * cqw
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RULE; style = Paint.Style.STROKE; strokeWidth = 1f; pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        }
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; style = Paint.Style.STROKE; strokeWidth = 5.5f / 100f * cell }
        val radius = 9f / 100f * cell
        val nameSize = m.name * cqw
        page.rows.forEach { row ->
            canvas.drawLine(margin, y + 0.5f, margin + tableW, y + 0.5f, rule)
            val mid = y + rowH / 2
            if (row.name.isNotEmpty()) {
                drawName(canvas, row, margin, mid, nameW - 4f, m, cqw, fonts, text, ink, icon)
            } else {
                // A blank row of a template: a line to write the name on, 85 % of the column.
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(128, 0x40, 0x40, 0x40); strokeWidth = 1f }
                val base = mid + 0.6f * nameSize
                canvas.drawLine(margin, base, margin + nameW * 0.85f, base, line)
            }
            row.done.forEachIndexed { i, done ->
                val cx = margin + nameW + dayW * (i + 0.5f)
                val box = RectF(cx - cell / 2, mid - cell / 2, cx + cell / 2, mid + cell / 2)
                if (done) canvas.drawRoundRect(box, radius, radius, ink)
                val inset = frame.strokeWidth / 2
                canvas.drawRoundRect(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset, radius, radius, frame)
            }
            y += rowH
        }
        canvas.restore()
    }

    /** The icon (a monogram in a ring when the habit has none) and the name, vertically centred on [mid]. */
    private fun drawName(
        canvas: Canvas, row: SheetRow, left: Float, mid: Float, width: Float, m: Metrics, cqw: Float,
        fonts: SheetFonts, text: Paint, ink: Paint, icon: (String) -> Drawable?,
    ) {
        val size = m.icon * cqw
        val nameSize = m.name * cqw
        val top = mid - size / 2
        val drawable = row.icon?.let(icon)
        if (drawable != null) {
            drawable.setBounds(left.roundToInt(), top.roundToInt(), (left + size).roundToInt(), (top + size).roundToInt())
            drawable.setTint(INK)
            drawable.draw(canvas)
        } else {
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; style = Paint.Style.STROKE; strokeWidth = 1.5f }
            canvas.drawCircle(left + size / 2, mid, size / 2 - 0.75f, ring)
            val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = fonts.regular; textSize = 0.6f * nameSize }
            val monogram = dev.dkarski.unfurling.data.monogram(row.name)
            canvas.drawText(monogram, left + size / 2 - letters.measureText(monogram) / 2, mid - (letters.fontMetrics.ascent + letters.fontMetrics.descent) / 2, letters)
        }
        text.typeface = fonts.regular
        text.textSize = nameSize
        val x = left + size + m.nameGap * cqw
        val room = max(0f, width - (x - left))
        val label = android.text.TextUtils.ellipsize(row.name, android.text.TextPaint(text), room, android.text.TextUtils.TruncateAt.END).toString()
        canvas.drawText(label, x, mid - (text.fontMetrics.ascent + text.fontMetrics.descent) / 2, text)
    }
}
