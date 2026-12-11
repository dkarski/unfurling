package dev.dkarski.unfurling.print

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import dev.dkarski.unfurling.ui.style.DoneMark
import kotlin.math.min

/**
 * One day of one habit as WEB prints it (`DayMark.tsx`, itself the port of Kompakt's `drawMark`): a viewBox 100 wide and
 * 100 × aspect high, scaled to the box, so frames, marks and strokes are the same share of the box at any size. On paper
 * there is no future, so no dotted frames.
 */
object DayMarkPainter {
    private val INK = Color.rgb(0x40, 0x40, 0x40)
    private const val PAPER = Color.WHITE

    fun draw(canvas: Canvas, box: RectF, mark: DoneMark, done: Boolean, framed: Boolean, day: Int, font: Typeface, icon: Drawable?) {
        val scale = box.width() / 100f
        val w = 100f
        val h = box.height() / scale
        val unit = min(w, h)
        val cx = w / 2
        val cy = h / 2
        val round = mark == DoneMark.Dot || mark == DoneMark.Chain
        val light = mark == DoneMark.Hand || mark == DoneMark.Pencil
        val thin = if (light) 3.5f else 5.5f
        val radius = if (framed) 9f else 0f
        val pen = 10f
        val ring = unit * (if (framed) 1f else 0.6f) / 2
        fun at(x: Float, y: Float) = floatArrayOf(cx + x * unit, cy + y * unit)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
        fun line(width: Float, cap: Paint.Cap = Paint.Cap.BUTT, join: Paint.Join = Paint.Join.MITER, color: Int = INK) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = cap; strokeJoin = join }

        canvas.save()
        canvas.translate(box.left, box.top)
        canvas.scale(scale, scale)
        if (framed || round) {
            if (round) canvas.drawCircle(cx, cy, ring - thin / 2, line(thin, Paint.Cap.ROUND))
            else canvas.drawRoundRect(thin / 2, thin / 2, w - thin / 2, h - thin / 2, radius, radius, line(thin, Paint.Cap.ROUND))
        }
        if (done) {
            val fill = { canvas.drawRoundRect(0f, 0f, w, h, radius, radius, ink) }
            when (mark) {
                DoneMark.Check -> {
                    fill()
                    val a = at(-0.25f, 0f); val b = at(-0.07f, 0.18f); val c = at(0.25f, -0.18f)
                    val path = Path().apply { moveTo(a[0], a[1]); lineTo(b[0], b[1]); lineTo(c[0], c[1]) }
                    canvas.drawPath(path, line(8f, Paint.Cap.SQUARE, color = PAPER))
                }
                DoneMark.Fill, DoneMark.Icon, DoneMark.Date -> fill()
                DoneMark.Cross -> {
                    val a = at(-0.27f, -0.27f); val b = at(0.27f, 0.27f); val c = at(0.27f, -0.27f); val d = at(-0.27f, 0.27f)
                    val p = line(pen, Paint.Cap.ROUND)
                    canvas.drawLine(a[0], a[1], b[0], b[1], p)
                    canvas.drawLine(c[0], c[1], d[0], d[1], p)
                }
                DoneMark.Dot, DoneMark.Chain -> canvas.drawCircle(cx, cy, ring, ink)
                DoneMark.Pencil -> {
                    // Uneven hatching with a fixed jitter, so every redraw (and print) gives the same picture.
                    canvas.save()
                    canvas.clipRect(0f, 0f, w, h)
                    val p = line(4.6f)
                    var x = -h
                    var i = 0
                    while (x < w) {
                        val jitter = (((i * 7) % 5) - 2) * 1.7f
                        canvas.drawLine(x + jitter, h, x + h - jitter, 0f, p)
                        x += 10f
                        i++
                    }
                    canvas.restore()
                }
                DoneMark.Hand -> {
                    val a = at(-0.3f, -0.02f); val c1 = at(-0.16f, 0.1f); val b = at(-0.08f, 0.3f)
                    val c2 = at(0.1f, -0.15f); val e = if (framed) at(0.5f, -0.55f) else at(0.36f, -0.4f)
                    val path = Path().apply { moveTo(a[0], a[1]); quadTo(c1[0], c1[1], b[0], b[1]); quadTo(c2[0], c2[1], e[0], e[1]) }
                    canvas.drawPath(path, line(pen, Paint.Cap.ROUND, Paint.Join.ROUND))
                }
            }
            if (mark == DoneMark.Icon && icon != null) {
                val side = (if (framed) 0.7f else 0.5f) * unit
                icon.setBounds((cx - side / 2).toInt(), (cy - side / 2).toInt(), (cx + side / 2).toInt(), (cy + side / 2).toInt())
                icon.setTint(PAPER)
                icon.draw(canvas)
            }
        }
        if (mark == DoneMark.Date && day > 0) {
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (done) PAPER else INK; typeface = font; textSize = unit * 0.5f }
            val s = day.toString()
            canvas.drawText(s, cx - text.measureText(s) / 2, cy - (text.fontMetrics.ascent + text.fontMetrics.descent) / 2, text)
        }
        canvas.restore()
    }
}
