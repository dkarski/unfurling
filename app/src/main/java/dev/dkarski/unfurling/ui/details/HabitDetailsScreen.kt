package dev.dkarski.unfurling.ui.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.monday
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.components.HeaderIcon
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.components.dottedStroke
import dev.dkarski.unfurling.ui.formatDate
import dev.dkarski.unfurling.ui.month.MonthGrid
import dev.dkarski.unfurling.ui.month.MonthNav
import dev.dkarski.unfurling.ui.month.index
import dev.dkarski.unfurling.ui.month.monthOf
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.drawMark
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.ZoneId

/**
 * One habit: its month to fill in (this habit only: a month of all would be 10 dp columns) and the last year under it,
 * on one screen without scrolling (BACKLOG). A tap on the year shows that month. The pencil edits the habit.
 */
@Composable
fun HabitDetailsScreen(
    habit: Habit,
    today: LocalDate,
    isDone: (LocalDate) -> Boolean,
    onToggle: (LocalDate) -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    style: AppStyle = AppStyle(),
) {
    var shown by rememberSaveable(habit.id) { mutableIntStateOf(YearMonth.from(today).index()) }
    val month = monthOf(shown)
    val locale = LocalConfiguration.current.locales[0]
    val ink = MaterialTheme.colorScheme.onBackground
    SecondaryLayout(
        habit.name, onBack,
        titleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitIcon(habit.name, habitIconRes(habit.icon), 28, ink)
                TextMMD(habit.name, Modifier.padding(start = 10.dp), fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        actions = {
            IconButton(onClick = onEdit) { Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.habit_edit_title), Modifier.size(HeaderIcon)) }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            MonthNav(month, canNext = month < YearMonth.from(today)) { shown = it.index() }
            MonthGrid(month, 44.dp, Modifier.padding(horizontal = 8.dp)) { date, column, row ->
                val done = isDone(date)
                val chain = style.mark == DoneMark.Chain && done
                val spoken = remember(date, locale) { "${habit.name}, ${formatDate(date, "MMMMEEEEd", locale)}" }
                MonthCell(
                    // A table closes on every side where no day of this month is next to the cell.
                    date, today, done, style, spoken, firstColumn = column == 0 || date.dayOfMonth == 1, firstRow = date.dayOfMonth <= 7, habit = habit,
                    // The chain runs out of the row's (and the month's) edge when the series goes on beyond it.
                    before = chain && isDone(date.minusDays(1)),
                    after = chain && isDone(date.plusDays(1)),
                    onToggle = { onToggle(date) },
                )
            }
            Spacer(Modifier.weight(1f))
            DottedDivider()
            YearGrid(today, month, style.mark, isDone) { shown = it.index() }
            val since = remember(habit.createdAt) { Instant.ofEpochMilli(habit.createdAt).atZone(ZoneId.systemDefault()).toLocalDate() }
            // A habit without a real creation time (imported or from tests) does not claim 1970.
            if (since.year >= 2020) TextMMD(
                stringResource(R.string.details_since, formatDate(since, "yMMMMd", locale)),
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Marks that fill the whole cell carry the day number in the paper colour; the others sit under the number. */
private val DoneMark.fillsCell get() = this == DoneMark.Fill || this == DoneMark.Date || this == DoneMark.Icon

/**
 * One day of the month in the chosen look: separate boxes, or a table in the joined layouts.
 * A future day is dotted and cannot be tapped, as in the week.
 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.MonthCell(
    date: LocalDate, today: LocalDate, done: Boolean, style: AppStyle, spoken: String, firstColumn: Boolean, firstRow: Boolean,
    habit: Habit, before: Boolean, after: Boolean, onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onBackground
    val paper = colors.background
    val future = date > today
    val joined = style.layout.joined
    val mark = style.mark
    val full = mark.fillsCell
    Box(
        Modifier.weight(1f).fillMaxHeight()
            .toggleable(done, enabled = !future, interactionSource = null, indication = null, role = Role.Checkbox) { onToggle() }
            .clearAndSetSemantics { contentDescription = spoken } // one node for TalkBack: label and state together
            .drawBehind {
                val line = 1.5.dp.toPx()
                val box = if (joined) Rect(Offset.Zero, size) else Rect(3.dp.toPx(), 3.dp.toPx(), size.width - 3.dp.toPx(), size.height - 3.dp.toPx())
                if (joined) {
                    val stroke = if (future) dottedStroke(2f) else Stroke(line)
                    drawLine(ink, Offset(size.width - line / 2, 0f), Offset(size.width - line / 2, size.height), line, pathEffect = stroke.pathEffect)
                    drawLine(ink, Offset(0f, size.height - line / 2), Offset(size.width, size.height - line / 2), line, pathEffect = stroke.pathEffect)
                    if (firstColumn) drawLine(ink, Offset(line / 2, 0f), Offset(line / 2, size.height), line, pathEffect = stroke.pathEffect)
                    if (firstRow) drawLine(ink, Offset(0f, line / 2), Offset(size.width, line / 2), line, pathEffect = stroke.pathEffect)
                } else {
                    drawRoundRect(
                        ink, box.topLeft + Offset(line / 2, line / 2), Size(box.width - line, box.height - line), CornerRadius(4.dp.toPx()),
                        style = if (future) dottedStroke(2f) else Stroke(line),
                    )
                }
                if (!done) return@drawBehind
                if (full) {
                    val inset = if (joined) 3.dp.toPx() else 0f
                    drawRoundRect(ink, box.topLeft + Offset(inset, inset), Size(box.width - 2 * inset, box.height - 2 * inset), CornerRadius(if (joined) 0f else 4.dp.toPx()))
                } else {
                    val side = 20.dp.toPx()
                    val center = Offset(size.width / 2, size.height - 4.dp.toPx() - side / 2)
                    drawMark(mark, Rect(center, side / 2), true, framed = false, future = false, ink, paper, before, after)
                }
            },
        contentAlignment = if (full) Alignment.Center else Alignment.TopCenter,
    ) {
        val content = if (done && full) paper else ink
        val bold = if (date == today) FontWeight.Black else FontWeight.Normal
        if (full && mark == DoneMark.Icon && done) HabitIcon(habit.name, habitIconRes(habit.icon), 22, content)
        else TextMMD(
            "${date.dayOfMonth}", if (full) Modifier else Modifier.padding(top = 3.dp),
            fontSize = if (full) 17.sp else 13.sp, lineHeight = if (full) 20.sp else 15.sp, color = content, fontWeight = bold,
        )
    }
}

/**
 * The days the year under the month shows: 12 months ending with the current month. A month older than that moves the window
 * back by whole steps of 3 months, so 9 months stay in place; the window depends only on the shown month (26.11, owner).
 */
internal data class YearSpan(val start: LocalDate, val end: LocalDate, val weeks: Int)

internal fun yearSpan(today: LocalDate, shown: YearMonth): YearSpan {
    val now = YearMonth.from(today)
    val back = ChronoUnit.MONTHS.between(shown, now).coerceAtLeast(0)
    val steps = (back - (WINDOW_MONTHS - 1) + STEP_MONTHS - 1).coerceAtLeast(0) / STEP_MONTHS
    val last = now.minusMonths(steps * STEP_MONTHS)
    val start = last.minusMonths(WINDOW_MONTHS - 1L).atDay(1)
    val end = minOf(last.atEndOfMonth(), today)
    return YearSpan(start, end, ((end.monday().toEpochDay() - start.monday().toEpochDay()) / 7 + 1).toInt())
}

/**
 * 12 months ([yearSpan]), one column per week from Monday: a filled square (or a dot) per day done, a pixel otherwise,
 * so the shape of the year shows. No heading: the dates under the grid give the range.
 * The shown month is underlined; a tap shows the tapped month.
 */
@Composable
private fun YearGrid(today: LocalDate, shown: YearMonth, mark: DoneMark, isDone: (LocalDate) -> Boolean, onMonth: (YearMonth) -> Unit) {
    val span = remember(today, shown) { yearSpan(today, shown) }
    val origin = span.start.monday()
    val weeks = span.weeks
    val locale = LocalConfiguration.current.locales[0]
    val ink = MaterialTheme.colorScheme.onBackground
    val round = mark == DoneMark.Dot || mark == DoneMark.Chain
    val columns = maxOf(weeks, WEEKS) // the grid keeps its size; a 54th week only narrows it
    val label = "${formatDate(span.start, "yMMMd", locale)} – ${formatDate(span.end, "yMMMd", locale)}"
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(WEEKS / 8f)
                .pointerInput(span) {
                    detectTapGestures { tap ->
                        val week = (tap.x / (size.width / columns.toFloat())).toInt().coerceIn(0, weeks - 1)
                        val day = origin.plusWeeks(week.toLong()).plusDays(3).coerceIn(span.start, span.end)
                        onMonth(YearMonth.from(day))
                    }
                }
                .semantics { contentDescription = label },
        ) {
            val cell = size.width / columns
            val side = cell - maxOf(1f, cell * 0.18f)
            for (week in 0 until weeks) for (day in 0..6) {
                val date = origin.plusDays(week * 7L + day)
                if (date < span.start || date > span.end || date > today) continue
                val topLeft = Offset(week * cell, day * cell)
                if (isDone(date)) {
                    if (round) drawCircle(ink, side / 2, topLeft + Offset(side / 2, side / 2)) else drawRect(ink, topLeft, Size(side, side))
                } else drawRect(ink, topLeft + Offset(side / 2 - 0.5f, side / 2 - 0.5f), Size(1f, 1f))
            }
            // The shown month: a line under its weeks.
            val under = (0 until weeks).filter { w -> (0..6).any { YearMonth.from(origin.plusDays(w * 7L + it)) == shown } }
            if (under.isNotEmpty()) drawRect(ink, Offset(under.first() * cell, 7 * cell + cell * 0.3f), Size((under.last() + 1) * cell - under.first() * cell - (cell - side), cell * 0.4f))
        }
        Row(Modifier.fillMaxWidth()) {
            TextMMD(formatDate(span.start, "yMMMd", locale), Modifier.weight(1f), fontSize = 13.sp)
            TextMMD(formatDate(span.end, "yMMMd", locale), fontSize = 13.sp)
        }
    }
}

private const val WEEKS = 53
private const val WINDOW_MONTHS = 12
private const val STEP_MONTHS = 3

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun DetailsPreview() {
    val today = LocalDate.of(2026, 11, 25)
    AppTheme { HabitDetailsScreen(Habit("1", "Walk", "walk", 0, false, 0, 0), today, { it.dayOfMonth % 3 != 0 }, {}, {}, {}) }
}
