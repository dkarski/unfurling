package dev.dkarski.unfurling.ui.week

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.theme.AppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * One habit over [week] (seven days). Stateless; [isDone] is read inside each cell, so a tap redraws that cell only
 * (with [DoneMark.Chain] also its neighbours). [onToggle] is never called for days after [today].
 */
@Composable
fun HabitRow(
    name: String,
    @DrawableRes icon: Int?,
    week: List<LocalDate>,
    today: LocalDate,
    isDone: (LocalDate) -> Boolean,
    onToggle: (LocalDate) -> Unit,
    onHabit: () -> Unit,
    style: AppStyle = AppStyle(),
) {
    val layout = style.layout
    val metrics = style.week
    val colors = MaterialTheme.colorScheme
    Column {
        if (layout == HabitLayout.Named) {
            Row(
                Modifier.fillMaxWidth().height((metrics.icon + 16).dp).plainClick(onHabit).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HabitIcon(name, icon, metrics.icon, colors.onBackground)
                TextMMD(name, Modifier.padding(start = 10.dp), fontSize = (metrics.text + 1).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val band = RoundedCornerShape(8.dp)
        val row = Modifier.padding(start = style.week.margin, end = style.week.marginEnd)
        Row(if (layout == HabitLayout.Band) row.padding(vertical = 3.dp).clip(band).border(2.dp, colors.outline, band) else row) {
            if (layout != HabitLayout.Named) IconCell(style, name, icon, onHabit)
            week.forEachIndexed { i, _ -> Day(style, name, icon, week, i, today, isDone, onToggle) }
        }
        if (!layout.joined) DottedDivider()
    }
}

@Composable
private fun IconCell(style: AppStyle, name: String, icon: Int?, onHabit: () -> Unit) {
    val layout = style.layout
    val metrics = style.week
    val colors = MaterialTheme.colorScheme
    val inverted = layout == HabitLayout.Band
    Box(
        Modifier.size(style.week.iconColumn, metrics.row.dp)
            .background(if (inverted) colors.onBackground else colors.background)
            .drawBehind { if (layout == HabitLayout.Sheet) drawRect(colors.outline, Offset(0f, size.height - 2f), Size(size.width, 2f)) }
            .plainClick(onHabit).clearAndSetSemantics { contentDescription = name; role = Role.Button },
        contentAlignment = if (layout == HabitLayout.Boxes || layout == HabitLayout.Grid) Alignment.CenterStart else Alignment.Center,
    ) { HabitIcon(name, icon, metrics.icon, if (inverted) colors.background else colors.onBackground) }
}

/** A separate scope: the entry is read here, not in the row. */
@Composable
private fun RowScope.Day(
    style: AppStyle, name: String, icon: Int?, week: List<LocalDate>, index: Int, today: LocalDate,
    isDone: (LocalDate) -> Boolean, onToggle: (LocalDate) -> Unit,
) {
    val date = week[index]
    val done = isDone(date)
    val chained = style.mark == DoneMark.Chain && done
    val locale = LocalConfiguration.current.locales[0]
    val spoken = remember(date, locale) { date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)) }
    DayCell(
        style, name, icon, date.dayOfMonth, "$name, $spoken", done, future = date > today, first = index == 0,
        onToggle = { onToggle(date) }, modifier = Modifier.weight(1f),
        // The chain runs out of the week's edge when the series goes on beyond it.
        doneBefore = chained && isDone(date.minusDays(1)),
        doneAfter = chained && isDone(date.plusDays(1)),
    )
}

@Composable
private fun Modifier.plainClick(onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun HabitRowPreview() {
    val week = List(7) { LocalDate.of(2026, 11, 23).plusDays(it.toLong()) }
    AppTheme {
        Column {
            WeekHeader(week, week[2])
            listOf(R.drawable.ic_edit, null).forEach { icon ->
                HabitRow("Vitamins", icon, week, week[2], { it.dayOfMonth == 23 || it.dayOfMonth == 25 }, {}, {})
            }
        }
    }
}
