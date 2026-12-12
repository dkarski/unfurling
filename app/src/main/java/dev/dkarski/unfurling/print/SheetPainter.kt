package dev.dkarski.unfurling.print

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import dev.dkarski.unfurling.data.SheetMetrics
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitLayout
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The fonts of the sheet: Lato, like WEB (MMD ships it). */
class SheetFonts(val regular: Typeface, val bold: Typeface)

/**
 * Draws one [SheetPage] the way WEB prints it (the desktop sheet is the standard, TASK-35): the same page, the same
 * proportions, in the same units. WEB measures the page in `cqw` (1/100 of the page width) and prints in CSS pixels
 * (96 per inch); the numbers here are those of `Paper.tsx` (PAGE, the layouts), `DayMark.tsx` and `printColumns.ts`
 * (sizes in [SheetMetrics]), so a change there is a change here, and `scripts/sheet_diff.py` shows the difference.
 */
object SheetPainter {
    private const val PX_PER_MM = 96f / 25.4f
    private const val MARGIN_MM = 12f
    private val INK = Color.rgb(0x40, 0x40, 0x40)      // journal-ink: marks, frames, the band
    private val TEXT = Color.rgb(0x0a, 0x0a, 0x0a)     // content: names, numbers and the ruled lines of Sheet
    private val RULE = Color.rgb(0xd4, 0xd4, 0xd4)     // journal-rule: the dashed lines of Boxes and Named
    private const val PAPER = Color.WHITE

    /** The page's own sizes (WEB `PAGE`), in cqw. */
    private class Page(
        val widthMm: Float, val heightMm: Float, val titleHeight: Float, val titleSize: Float, val titleGap: Float,
        val nameColumn: Float, val weekday: Float, val day: Float, val edgeName: Float, val edgeEnd: Float,
        val bandPad: Float, val bandRadius: Float, val line: Float, val singleColumn: Float,
    )

    private val LANDSCAPE = Page(297f, 210f, 3f, 2f, 1.2f, 15f, 0.8f, 1.1f, 19.04f, 4.04f, 0.35f, 0.5f, 0.12f, 14f)
    private val PORTRAIT = Page(210f, 297f, 4.4f, 3f, 2f, 30f, 1.6f, 2.6f, 35.71f, 5.71f, 0.7f, 1f, 0.2f, 14f)

    fun draw(canvas: Canvas, page: SheetPage, fonts: SheetFonts, icon: (String) -> Drawable?) = Drawing(canvas, page, fonts, icon).draw()

    private class Drawing(val canvas: Canvas, val sheet: SheetPage, val fonts: SheetFonts, val icon: (String) -> Drawable?) {
        val style = sheet.style
        val layout = style.layout
        val p = if (sheet.landscape) LANDSCAPE else PORTRAIT
        val m = SheetMetrics.of(sheet.landscape, style.scale)
        val pageW = p.widthMm * PX_PER_MM
        val pageH = p.heightMm * PX_PER_MM
        val cqw = pageW / 100f
        val margin = MARGIN_MM * PX_PER_MM
        val tableW = pageW - 2 * margin
        val nDays = sheet.columns.size
        val cols = if (sheet.landscape) 31 else nDays
        val single = cols == 1
        val joined = layout >= HabitLayout.Grid
        val rowH = m.row * cqw

        // Columns (printColumns.ts): every day column a whole number of pixels, the name column takes the rest.
        var tableLeft = margin
        var nameW = 0f
        var dayW = 0f
        var endW = 0f
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT }

        init {
            when (layout) {
                HabitLayout.Named -> {
                    dayW = if (single) tableW else floor(tableW / cqw / cols * cqw + 1e-6f)
                    tableLeft = if (single) margin else (pageW - dayW * cols) / 2
                }
                HabitLayout.Sheet -> {
                    endW = p.edgeEnd * cqw
                    dayW = if (single) p.singleColumn * cqw else ((100f - p.edgeName - p.edgeEnd) / cols * cqw).roundToInt().toFloat()
                    tableLeft = 0f
                    nameW = pageW - dayW * cols - endW
                }
                else -> {
                    dayW = if (single) p.singleColumn * cqw else ((tableW / cqw - p.nameColumn) / cols * cqw).roundToInt().toFloat()
                    nameW = tableW - dayW * cols
                }
            }
        }

        /** The baseline of text whose line box (height [lineHeight]) starts at [top]. */
        fun Paint.baseline(top: Float, lineHeight: Float) = top + (lineHeight - (fontMetrics.descent - fontMetrics.ascent)) / 2 - fontMetrics.ascent
        fun Paint.centered(mid: Float) = mid - (fontMetrics.ascent + fontMetrics.descent) / 2
        fun stroke(color: Int, width: Float, dashed: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = width
            if (dashed) pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        }

        fun dayCenter(i: Int) = tableLeft + nameW + dayW * (i + 0.5f)

        fun draw() {
            canvas.save()
            canvas.scale(canvas.width / pageW, canvas.height / pageH)
            val top = margin
            text.typeface = fonts.bold
            text.textSize = p.titleSize * cqw
            canvas.drawText(sheet.title, margin, text.baseline(top, p.titleHeight * cqw), text)
            var y = top + (p.titleHeight + p.titleGap) * cqw
            y = header(y)
            when (layout) {
                HabitLayout.Named -> sheet.rows.forEach { y = named(it, y) }
                else -> sheet.rows.forEach { y = row(it, y) }
            }
            canvas.restore()
        }

        /** Weekday above the day number, centred over each column; the table's header. Returns where the rows begin. */
        fun header(top: Float): Float {
            val weekdaySize = p.weekday * cqw
            val daySize = p.day * cqw
            val weekdayLine = if (sheet.columns.any { it.top.isNotEmpty() }) weekdaySize * 1.25f else 0f
            val dayLine = if (sheet.columns.any { it.bottom.isNotEmpty() }) daySize * 1.25f else 0f
            text.typeface = fonts.regular
            sheet.columns.forEachIndexed { i, c ->
                val cx = dayCenter(i)
                if (c.top.isNotEmpty()) {
                    text.textSize = weekdaySize
                    canvas.drawText(c.top, cx - text.measureText(c.top) / 2, text.baseline(top, weekdayLine), text)
                }
                if (c.bottom.isNotEmpty()) {
                    text.textSize = daySize
                    canvas.drawText(c.bottom, cx - text.measureText(c.bottom) / 2, text.baseline(top + weekdayLine, dayLine), text)
                }
            }
            return top + weekdayLine + dayLine + 0.6f * cqw
        }

        /** Named: a line with the name above, dashed above it, then the row of boxes. */
        fun named(row: SheetRow, top: Float): Float {
            val line = m.nameLine * cqw
            canvas.drawLine(tableLeft, top + 0.5f, tableLeft + tableW.coerceAtMost(dayW * cols), top + 0.5f, stroke(RULE, 1f, dashed = true))
            name(row, tableLeft, top + line / 2, dayW * cols, dark = false)
            marks(row, top + line)
            return top + line + rowH
        }

        /** One habit's row in the other layouts. Returns the top of the next. */
        fun row(row: SheetRow, top: Float): Float {
            val mid = top + rowH / 2
            when (layout) {
                HabitLayout.Boxes -> {
                    canvas.drawLine(tableLeft, top + 0.5f, tableLeft + tableW, top + 0.5f, stroke(RULE, 1f, dashed = true))
                    name(row, tableLeft, mid, nameW, dark = false)
                }
                HabitLayout.Grid -> {
                    val width = nameW + dayW * nDays
                    canvas.drawLine(tableLeft, top, tableLeft + width, top, stroke(INK, 1f))
                    canvas.drawLine(tableLeft, top + rowH, tableLeft + width, top + rowH, stroke(INK, 1f))
                    for (i in 0..nDays) {
                        val x = tableLeft + nameW + dayW * i
                        canvas.drawLine(x, top, x, top + rowH, stroke(INK, 1f))
                    }
                    canvas.drawLine(tableLeft, top, tableLeft, top + rowH, stroke(INK, 1f))
                    name(row, tableLeft + 1f + 8f, mid, nameW - 2f - 16f, dark = false)
                }
                HabitLayout.Sheet -> {
                    canvas.drawLine(0f, top + rowH, pageW, top + rowH, stroke(TEXT, 1f))
                    for (i in 0 until nDays) {
                        val x = tableLeft + nameW + dayW * i
                        canvas.drawLine(x, top, x, top + rowH, stroke(TEXT, 1f, dashed = i > 0).apply { if (i > 0) pathEffect = DashPathEffect(floatArrayOf(1f, 2f), 0f) })
                    }
                    name(row, margin, mid, nameW - margin, dark = false)
                }
                HabitLayout.Band -> band(row, top)
                HabitLayout.Named -> Unit
            }
            marks(row, top)
            return top + rowH
        }

        /** The band: a black name on the left, a rounded outline round the days. */
        fun band(row: SheetRow, top: Float) {
            val pad = p.bandPad * cqw
            val h = m.band * cqw
            val y0 = top + pad
            val r = p.bandRadius * cqw
            val x0 = tableLeft
            val xDays = tableLeft + nameW
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
            val nameShape = Path().apply {
                addRoundRect(RectF(x0, y0, xDays, y0 + h), floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r), Path.Direction.CW)
            }
            canvas.drawPath(nameShape, ink)
            val line = p.line * cqw
            val outline = Path().apply {
                val xEnd = xDays + dayW * nDays
                val half = line / 2
                moveTo(xDays, y0 + half); lineTo(xEnd - r, y0 + half)
                arcTo(RectF(xEnd - 2 * r + half, y0 + half, xEnd - half, y0 + half + 2 * r), -90f, 90f)
                lineTo(xEnd - half, y0 + h - r - half)
                arcTo(RectF(xEnd - 2 * r + half, y0 + h - 2 * r - half, xEnd - half, y0 + h - half), 0f, 90f)
                lineTo(xDays, y0 + h - half)
            }
            canvas.drawPath(outline, stroke(INK, line))
            val sep = stroke(Color.argb(179, 0x40, 0x40, 0x40), 1f)
            for (i in 1 until nDays) canvas.drawLine(xDays + dayW * i + 0.5f, y0, xDays + dayW * i + 0.5f, y0 + h, sep)
            name(row, x0 + 9.6f, y0 + h / 2, nameW - 19.2f, dark = true)
        }

        /** The icon (a monogram in a ring when the habit has none) and the name, vertically centred on [mid]. */
        fun name(row: SheetRow, left: Float, mid: Float, width: Float, dark: Boolean) {
            val color = if (dark) PAPER else INK
            val nameSize = m.name * cqw
            if (row.name.isEmpty()) {
                if (dark) return
                // A blank row of a template: a line to write the name on, 85 % of the cell, 1.2 em high.
                canvas.drawLine(left, mid + 9.6f, left + width * 0.85f, mid + 9.6f, stroke(Color.argb(128, 0x40, 0x40, 0x40), 1f))
                return
            }
            val size = m.icon * cqw
            val top = mid - size / 2
            val drawable = row.icon?.let(icon)
            if (drawable != null) {
                drawable.setBounds(left.roundToInt(), top.roundToInt(), (left + size).roundToInt(), (top + size).roundToInt())
                drawable.setTint(if (dark) PAPER else TEXT)
                drawable.draw(canvas)
            } else {
                canvas.drawCircle(left + size / 2, mid, size / 2 - 0.75f, stroke(color, 1.5f))
                val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; typeface = fonts.regular; textSize = 0.6f * nameSize }
                val monogram = dev.dkarski.unfurling.data.monogram(row.name)
                canvas.drawText(monogram, left + size / 2 - letters.measureText(monogram) / 2, letters.centered(mid), letters)
            }
            text.typeface = fonts.regular
            text.textSize = nameSize
            val label = TextPaint(text).apply { this.color = if (dark) PAPER else TEXT }
            val x = left + size + m.gap * cqw
            val room = max(0f, width - (x - left))
            canvas.drawText(TextUtils.ellipsize(row.name, label, room, TextUtils.TruncateAt.END).toString(), x, label.centered(mid), label)
        }

        /** The marks of one row; [top] is the top of the row of boxes. */
        fun marks(row: SheetRow, top: Float) {
            val mark = style.mark
            for (i in 0 until nDays) {
                val col = tableLeft + nameW + dayW * i
                // The cell the marks and chain links belong to: the column, or in Band the band.
                val cell = if (layout == HabitLayout.Band) {
                    val pad = p.bandPad * cqw
                    RectF(col, top + pad, col + dayW, top + pad + m.band * cqw)
                } else RectF(col, top, col + dayW, top + rowH)
                if (mark == DoneMark.Chain && row.done[i]) {
                    val link = m.link * cqw
                    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
                    val cy = cell.centerY()
                    if (row.before.getOrElse(i) { false }) canvas.drawRect(cell.left, cy - link / 2, cell.centerX(), cy + link / 2, ink)
                    if (row.after.getOrElse(i) { false }) canvas.drawRect(cell.centerX(), cy - link / 2, cell.right, cy + link / 2, ink)
                }
                val box = if (joined) {
                    val side = min(0.72f * cell.height(), 0.9f * cell.width())
                    RectF(cell.centerX() - side / 2, cell.centerY() - side / 2, cell.centerX() + side / 2, cell.centerY() + side / 2)
                } else {
                    val w = m.cellWidth * cqw
                    val h = m.cellHeight * cqw
                    RectF(cell.centerX() - w / 2, cell.centerY() - h / 2, cell.centerX() + w / 2, cell.centerY() + h / 2)
                }
                val day = sheet.columns[i].bottom.toIntOrNull() ?: 0
                DayMarkPainter.draw(canvas, box, mark, row.done[i], framed = !joined, day, fonts.regular, icon = row.icon?.let(icon))
            }
        }
    }
}
