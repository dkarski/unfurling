package dev.dkarski.unfurling.print

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.min

/**
 * Draws one [SheetPage] on a page of any size, in points, in black on white (F0: Z1, Z5). The page is measured in
 * fractions of its sides, so A4 landscape and portrait, and any other paper chosen in the print dialog, keep the layout:
 * the name column on the left, one box per column, rows of a fixed height. A first, plain layout: the appearance
 * choices of the WEB sheet (layouts, sizes, marks, icons) come later.
 */
object SheetPainter {
    private const val MARGIN = 34f // 12 mm, as in WEB

    fun draw(canvas: Canvas, page: SheetPage) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val left = MARGIN
        val right = w - MARGIN
        val top = MARGIN
        val bottom = h - MARGIN
        val unit = min(w, h) / 595f // 1 for A4's short side

        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 0.8f * unit }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }

        // Title, and the page number at the right when there is more than one page.
        text.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        text.textSize = 16f * unit
        val titleBase = top + 16f * unit
        canvas.drawText(TextUtils.ellipsize(page.title, text, (right - left) * 0.75f, TextUtils.TruncateAt.END).toString(), left, titleBase, text)
        if (page.pageCount > 1) {
            text.typeface = Typeface.SANS_SERIF
            text.textSize = 9f * unit
            val label = "${page.page} / ${page.pageCount}"
            canvas.drawText(label, right - text.measureText(label), titleBase, text)
        }

        val columns = page.columns.size
        val header = (if (page.columns.any { it.top.isNotEmpty() }) 34f else 22f) * unit
        val gridTop = titleBase + 14f * unit
        val rowsTop = gridTop + header
        val rowHeight = (bottom - rowsTop) / page.rowsPerPage
        val nameWidth = (right - left) * (if (page.landscape) 0.22f else 0.28f)
        val boxArea = right - left - nameWidth
        val colWidth = boxArea / maxOf(columns, 1)
        val boxSide = min(colWidth - 3f * unit, rowHeight - 7f * unit).coerceAtLeast(4f)
        val boxesLeft = left + nameWidth

        // Header: weekday above the day number, centred over each box.
        text.typeface = Typeface.SANS_SERIF
        text.textSize = (if (columns > 20) 7.5f else 9f) * unit
        page.columns.forEachIndexed { i, c ->
            val cx = boxesLeft + colWidth * (i + 0.5f)
            if (c.top.isNotEmpty()) canvas.drawText(c.top, cx - text.measureText(c.top) / 2, gridTop + 12f * unit, text)
            if (c.bottom.isNotEmpty()) canvas.drawText(c.bottom, cx - text.measureText(c.bottom) / 2, rowsTop - 6f * unit, text)
        }
        canvas.drawLine(left, rowsTop, right, rowsTop, line)

        // Rows: the name, a ruled line under the row and a box per column, filled when done.
        text.textSize = (if (page.landscape) 10f else 12f) * unit
        val nameLimit = nameWidth - 8f * unit
        page.rows.forEachIndexed { r, row ->
            val y = rowsTop + rowHeight * r
            val mid = y + rowHeight / 2
            if (row.name.isNotEmpty()) {
                val name = TextUtils.ellipsize(row.name, text, nameLimit, TextUtils.TruncateAt.END).toString()
                canvas.drawText(name, left, mid - (text.ascent() + text.descent()) / 2, text)
            }
            row.done.forEachIndexed { i, done ->
                val cx = boxesLeft + colWidth * (i + 0.5f)
                val box = RectF(cx - boxSide / 2, mid - boxSide / 2, cx + boxSide / 2, mid + boxSide / 2)
                canvas.drawRect(box, line)
                if (done) canvas.drawRect(box.apply { inset(boxSide * 0.22f, boxSide * 0.22f) }, fill)
            }
            canvas.drawLine(left, y + rowHeight, right, y + rowHeight, line)
        }
    }
}
