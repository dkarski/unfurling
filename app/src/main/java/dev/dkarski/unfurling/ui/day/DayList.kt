package dev.dkarski.unfurling.ui.day

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.lazy.LazyColumnMMD
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.formatDate
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.style.drawMark
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme
import dev.dkarski.unfurling.ui.week.SCROLL_STEP
import dev.dkarski.unfurling.ui.week.week
import java.time.LocalDate

/** All habits on [date]: the habit row of the week (height, icon, text) with the name and one mark. */
@Composable
fun DayList(
    habits: List<Habit>,
    date: LocalDate,
    isDone: (String, LocalDate) -> Boolean,
    onToggle: (String, LocalDate) -> Unit,
    onHabit: (Habit) -> Unit,
    style: AppStyle,
    modifier: Modifier = Modifier,
    tip: (@Composable () -> Unit)? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val spoken = remember(date, locale) { formatDate(date, "MMMMEEEEd", locale) }
    LazyColumnMMD(modifier.fillMaxWidth(), scrollStep = SCROLL_STEP) {
        itemsIndexed(habits, key = { _, habit -> habit.id }) { i, habit ->
            DayRow(
                habit.name, habitIconRes(habit.icon), "${habit.name}, $spoken", date.dayOfMonth, isDone(habit.id, date),
                onToggle = { onToggle(habit.id, date) }, onHabit = { onHabit(habit) }, style, first = i == 0,
            )
            if (i == 0) tip?.invoke()
        }
    }
}

/**
 * The layouts keep what makes them recognisable: separate boxes under dotted lines (A, B), a table (C),
 * a ruled sheet to the edges (D), a band with a black icon (E). The row toggles; the icon opens the habit.
 */
@Composable
fun DayRow(
    name: String, @DrawableRes icon: Int?, description: String, dayNumber: Int, done: Boolean,
    onToggle: () -> Unit, onHabit: () -> Unit, style: AppStyle, first: Boolean,
) {
    val layout = style.layout
    val metrics = style.week
    val colors = MaterialTheme.colorScheme
    val ink = colors.onBackground
    val paper = colors.background
    val joined = layout.joined
    val band = RoundedCornerShape(8.dp)
    val outer = when (layout) {
        HabitLayout.Band -> Modifier.padding(horizontal = 8.dp, vertical = 3.dp).clip(band).border(2.dp, colors.outline, band)
        HabitLayout.Grid -> Modifier.padding(horizontal = 8.dp)
        // Plain lists keep the margin of the week rows, so an icon never touches the screen edge (Sheet runs to it on purpose).
        else -> Modifier.padding(start = if (joined) 0.dp else metrics.margin)
    }
    val lines = 1.5.dp
    Column {
        Row(
            outer.fillMaxWidth().height(metrics.row.dp).drawBehind {
                if (layout == HabitLayout.Grid || layout == HabitLayout.Sheet) {
                    val w = lines.toPx()
                    if (first) drawRect(ink, Offset.Zero, Size(size.width, w))
                    drawRect(ink, Offset(0f, size.height - w), Size(size.width, w))
                    if (layout == HabitLayout.Grid) {
                        drawRect(ink, Offset.Zero, Size(w, size.height))
                        drawRect(ink, Offset(size.width - w, 0f), Size(w, size.height))
                    }
                }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val inverted = layout == HabitLayout.Band
            Box(
                Modifier.width(metrics.iconColumn + if (joined) 0.dp else 12.dp).fillMaxHeight()
                    .background(if (inverted) ink else paper)
                    .drawBehind { if (layout == HabitLayout.Sheet || layout == HabitLayout.Grid) drawRect(ink, Offset(size.width - lines.toPx(), 0f), Size(lines.toPx(), size.height)) }
                    .clickable(null, null, role = Role.Button, onClick = onHabit).clearAndSetSemantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { HabitIcon(name, icon, metrics.icon, if (inverted) paper else ink) }
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .toggleable(done, interactionSource = null, indication = null, role = Role.Checkbox) { onToggle() }
                    .clearAndSetSemantics { contentDescription = description },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextMMD(
                    name, Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = (metrics.text + 1).sp, lineHeight = (metrics.text + 5).sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier.width((metrics.boxW + if (joined) 20 else 28).dp).fillMaxHeight().drawBehind {
                        val w = lines.toPx()
                        if (joined) drawRect(ink, Offset.Zero, Size(w, size.height))
                        val area = if (joined) Rect(w + 4.dp.toPx(), 4.dp.toPx(), size.width - 4.dp.toPx(), size.height - 4.dp.toPx())
                        else Rect(Offset((size.width - metrics.boxW.dp.toPx()) / 2, (size.height - metrics.boxH.dp.toPx()) / 2), Size(metrics.boxW.dp.toPx(), metrics.boxH.dp.toPx()))
                        drawMark(style.mark, area, done, framed = !joined, future = false, ink, paper, before = false, after = false)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    val content = if (done) paper else ink
                    if (style.mark == DoneMark.Date) TextMMD("$dayNumber", fontSize = (metrics.text - 3).sp, lineHeight = metrics.text.sp, color = content)
                    if (style.mark == DoneMark.Icon && done) HabitIcon(name, icon, (minOf(metrics.boxW, metrics.boxH) * 0.7f).toInt(), content)
                }
            }
        }
        // MMD lists: the separator runs from the text to the edge.
        if (!joined) DottedDivider(Modifier.padding(start = metrics.margin + metrics.iconColumn + 22.dp))
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun DayRowPreview() {
    AppTheme { DayRow("Reading", null, "", 25, true, {}, {}, AppStyle(), first = true) }
}
