package dev.dkarski.unfurling.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.tabs.PrimaryTabRowMMD
import com.mudita.mmd.components.tabs.TabRowDefaultsMMD
import com.mudita.mmd.components.tabs.TabMMD
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.monday
import dev.dkarski.unfurling.data.weekFrom
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.components.HeaderOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.style.Scale
import dev.dkarski.unfurling.ui.style.drawMark
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme
import dev.dkarski.unfurling.ui.day.DayRow
import dev.dkarski.unfurling.ui.week.HabitRow
import dev.dkarski.unfurling.ui.week.week
import dev.dkarski.unfurling.ui.week.WeekHeader
import dev.dkarski.unfurling.ui.week.boxSize
import dev.dkarski.unfurling.ui.week.headerHeight
import dev.dkarski.unfurling.ui.week.rowHeight
import java.time.LocalDate

/** The look of the whole app on one screen that does not scroll: the week above, tabs with pictures instead of names below. A tap saves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(
    habits: List<Habit>,
    today: LocalDate,
    style: AppStyle,
    onStyle: (AppStyle) -> Unit,
    dark: Boolean,
    view: JournalView,
    onDark: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    SecondaryLayout(
        stringResource(R.string.appearance_title), onBack,
        actions = {
            // No control where there is nothing to restore.
            if (dark || style != AppStyle()) HeaderOutlinedButton(stringResource(R.string.appearance_default)) { onStyle(AppStyle()); onDark(false) }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            Preview(habits, today, style, view)
            HorizontalDividerMMD()
            PrimaryTabRowMMD(tab, divider = { DottedDivider() }, indicator = { TabRowDefaultsMMD.PrimaryIndicator(modifier = Modifier.tabIndicatorOffset(tab, matchContentSize = false), width = Dp.Unspecified) }) {
                Tabs.forEachIndexed { i, name ->
                    TabMMD(tab == i, { tab = i }, text = { TextMMD(stringResource(name), fontWeight = if (tab == i) FontWeight.Black else FontWeight.Normal, maxLines = 1) })
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
                when (tab) {
                    0 -> Tiles(DoneMark.entries, style.mark, R.string.appearance_mark, { onStyle(style.copy(mark = it)) }) { it, ink, paper -> MarkPicture(it, ink, paper) }
                    1 -> Tiles(Scale.entries, style.scale, R.string.appearance_scale, { onStyle(style.copy(scale = it)) }) { it, ink, paper -> ScalePicture(it, ink, paper) }
                    else -> Tiles(HabitLayout.entries, style.layout, R.string.appearance_layout, { onStyle(style.copy(layout = it)) }) { it, ink, _ -> LayoutPicture(it, ink) }
                }
            }
            DottedDivider()
            Column(Modifier.padding(start = 16.dp)) { SettingsSwitchRow(stringResource(R.string.appearance_dark), dark, onDark) }
        }
    }
}

private val Tabs = listOf(R.string.appearance_tab_mark, R.string.appearance_tab_scale, R.string.appearance_tab_layout)

private const val COLUMNS = 5
private val PreviewHeight = 232.dp
private val TileHeight = 60.dp

/** Days done in the preview, in a week whose Thursday is today. */
private val Sample = listOf(setOf(0, 1, 3), setOf(1, 2), setOf(0, 2, 3))

/** The real week components with sample entries; as many whole habits as fit, so the controls below never move. */
@Composable
private fun Preview(habits: List<Habit>, today: LocalDate, style: AppStyle, view: JournalView) {
    val week = remember(today) { weekFrom(today.monday()) }
    val samples = listOf(stringResource(R.string.sample_rest) to "crozier", stringResource(R.string.sample_stretch) to "frond",
        stringResource(R.string.sample_water) to "leaf-droplet")
    val shown = habits.take(Sample.size).map { it.name to it.icon }.ifEmpty { samples }
    val rows = ((PreviewHeight - style.headerHeight) / style.rowHeight).toInt().coerceIn(1, shown.size)
    Column(Modifier.fillMaxWidth().height(PreviewHeight).clipToBounds().clearAndSetSemantics {}) {
        // The view the person uses: the day shows its rows, with today's sample entries.
        if (view == JournalView.Day) {
            val dayRows = (PreviewHeight / (style.week.row + 1).dp).toInt().coerceIn(1, shown.size)
            shown.take(dayRows).forEachIndexed { i, (name, icon) ->
                DayRow(name, habitIconRes(icon), "", week[3].dayOfMonth, 3 in Sample[i], {}, {}, style, first = i == 0)
            }
            return@Column
        }
        WeekHeader(week, week[3], style)
        shown.take(rows).forEachIndexed { i, (name, icon) ->
            HabitRow(
                name, habitIconRes(icon), week, week[3],
                isDone = { (it.toEpochDay() - week[0].toEpochDay()).toInt() in Sample[i] }, onToggle = {}, onHabit = {}, style = style,
            )
        }
    }
}

/** Chosen = a frame: lighter than an inverted tile, and the picture keeps its colours. */
@Composable
private fun <T> Tiles(options: List<T>, selected: T, label: Int, onSelect: (T) -> Unit, picture: @Composable (T, Color, Color) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val columns = minOf(COLUMNS, options.size)
    options.chunked(columns).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            row.forEachIndexed { i, option ->
                val chosen = option == selected
                val text = stringResource(label, r * columns + i + 1)
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(chosen, interactionSource = null, indication = null, role = Role.RadioButton) { onSelect(option) }
                        .clearAndSetSemantics { contentDescription = text }
,
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(56.dp).border(3.dp, if (chosen) colors.outline else colors.background, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { picture(option, colors.onBackground, colors.background) } }
            }
            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun MarkPicture(mark: DoneMark, ink: Color, paper: Color) {
    val chain = mark == DoneMark.Chain
    Row(Modifier.clearAndSetSemantics {}) {
        repeat(if (chain) 2 else 1) { i ->
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(MARK)) {
                    // Smaller dots, so the link between them shows.
                    val area = Rect(Offset.Zero, size).deflate(if (chain) 5.dp.toPx() else 0f)
                    drawMark(mark, area, done = true, framed = true, future = false, ink, paper, before = chain && i == 1, after = chain && i == 0)
                }
                if (mark == DoneMark.Icon) HabitIcon("", habitIconRes("walk"), 20, paper)
                if (mark == DoneMark.Date) TextMMD("23", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = paper)
            }
        }
    }
}

private val MARK = 28.dp

private fun DrawScope.rule(color: Color, from: Offset, to: Offset) = drawLine(color, from, to, 1.5.dp.toPx())

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun AppearancePreview() { AppTheme { AppearanceScreen(emptyList(), LocalDate.of(2026, 11, 25), AppStyle(), {}, false, JournalView.Week, {}, {}) } }

/** Single-row symbols, rendered natively at 44dp. */
@Composable
private fun ScalePicture(scale: Scale, ink: Color, paper: Color) {
    val edge = 44.dp
    Canvas(Modifier.size(edge)) {
        withTransform({ scale(size.width / 44f, size.height / 44f, Offset.Zero) }) {
            val s = when (scale) { Scale.S -> 8f; Scale.M -> 10f; else -> 12f }
            val h = if (scale == Scale.Max) 18f else s
            val start = (44f - s * 3 - 6f) / 2
            repeat(3) { i ->
                drawRoundRect(ink, Offset(start + i * (s + 3) + .75f, (44 - h) / 2 + .75f),
                    Size(s - 1.5f, h - 1.5f), CornerRadius(1.5f), style = if (i == 0) androidx.compose.ui.graphics.drawscope.Fill else Stroke(1.5f))
            }
        }
    }
}

@Composable
private fun LayoutPicture(layout: HabitLayout, ink: Color) = Canvas(Modifier.size(44.dp)) {
    withTransform({ scale(size.width / 44f, size.height / 44f, Offset.Zero) }) {
        val pen = Stroke(1.5f)
        fun line(x: Float, y: Float, xx: Float, yy: Float, weight: Float = 1.5f) = drawLine(ink, Offset(x,y),Offset(xx,yy),weight)
        fun boxes(x: Float, y: Float, s: Float) { repeat(3) { i ->
            drawRoundRect(ink, Offset(x + i * (s + 3), y),Size(s,s),CornerRadius(1.5f),style=if(i==0) androidx.compose.ui.graphics.drawscope.Fill else pen)
        } }
        fun dotted(x: Float,y: Float,end: Float) { var at=x;while(at<end){drawCircle(ink,.65f,Offset(at,y));at+=3f} }
        when(layout) {
            HabitLayout.Named -> { line(6f,13f,24f,13f,2.5f);boxes(6f,18f,9f);dotted(2f,32f,42f) }
            HabitLayout.Boxes -> { drawCircle(ink,3.5f,Offset(6f,20f),style=pen);boxes(12f,15.5f,8f);dotted(2f,30f,42f) }
            HabitLayout.Grid -> {
                drawRect(ink,Offset(3f,13f),Size(38f,14f),style=pen);listOf(15f,24f,33f).forEach{line(it,13f,it,27f)}
                drawCircle(ink,3f,Offset(9f,20f),style=pen);drawRect(ink,Offset(17.5f,15.5f),Size(4f,9f))
            }
            HabitLayout.Sheet -> {
                line(0f,13f,44f,13f);line(0f,27f,44f,27f);line(15f,13f,15f,27f)
                listOf(24f,33f).forEach { x->listOf(13f,16f,19f,22f,25f).forEach{y->drawCircle(ink,.65f,Offset(x,y))} }
                drawCircle(ink,3f,Offset(8f,20f),style=pen);drawCircle(ink,2.5f,Offset(19.5f,20f))
            }
            HabitLayout.Band -> {
                drawRoundRect(ink,Offset(3f,13f),Size(38f,14f),CornerRadius(3.5f),style=pen)
                drawRoundRect(ink,Offset(3f,13f),Size(12f,14f),CornerRadius(3.5f));drawRect(ink,Offset(9f,13f),Size(6f,14f))
                listOf(24f,33f).forEach{line(it,13f,it,27f,1f)};drawRect(ink,Offset(17.5f,15.5f),Size(4f,9f))
            }
        }
    }
}
