package dev.dkarski.unfurling.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.buttons.ButtonDefaultsMMD
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.data.PrintSettings
import dev.dkarski.unfurling.ui.components.AppButton
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.components.drawDottedBox
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.theme.AppTheme
import dev.dkarski.unfurling.ui.theme.outlineBorder
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import dev.dkarski.unfurling.data.monday
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

private enum class Setting { Dates, Start, Count, Habits, Rows, Entries }

/**
 * Print settings on one screen (G5): the format at the top, then rows that are edited in place. A tap on a row puts its
 * control in the row; only one row is open, and a choice of one of two ends the edit. Rows keep their height, so nothing
 * moves while editing (E Ink). The list ends in the number of sheets and the Print button.
 */
@Composable
fun PrintScreen(
    settings: PrintSettings,
    today: LocalDate,
    habitCount: Int,
    style: AppStyle,
    onChange: (PrintSettings) -> Unit,
    onPrint: () -> Unit,
    onBack: () -> Unit,
) {
    var active by rememberSaveable { mutableStateOf<Setting?>(null) }
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val noHabits = habitCount == 0
    // With no habit to print, only blank rows make sense.
    val blank = settings.blank || noHabits
    val capacity = PrintSettings.rowsPerPage(settings.kind, style)
    val rows = minOf(settings.rows, capacity)
    val toggle = { setting: Setting -> active = if (active == setting) null else setting }
    val choose = { change: PrintSettings -> onChange(change); active = null }
    val countLabel = stringResource(
        if (!settings.dated) R.string.print_count_copies else when (settings.kind) {
            PrintKind.Month -> R.string.print_count_month
            PrintKind.Week -> R.string.print_count_week
            PrintKind.Day -> R.string.print_count_day
        },
    )

    SecondaryLayout(stringResource(R.string.print_title), onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Choice(
                    stringResource(R.string.print_format), settings.kind,
                    PrintKind.entries.map { it to stringResource(kindName(it)) },
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) { active = null; onChange(settings.withKind(it, today)) }
                DottedDivider()
                Column(Modifier.padding(start = 16.dp)) {
                    PrintRow(
                        stringResource(R.string.print_dates),
                        stringResource(if (settings.dated) R.string.print_dated else R.string.print_universal),
                        active == Setting.Dates, { toggle(Setting.Dates) }, whole = true,
                    ) {
                        Choice(
                            stringResource(R.string.print_dates), settings.dated,
                            listOf(true to stringResource(R.string.print_dated), false to stringResource(R.string.print_universal)),
                        ) { choose(settings.copy(dated = it)) }
                    }
                    if (settings.dated) {
                        val label = periodLabel(settings.kind, settings.start, locale)
                        PrintRow(stringResource(R.string.print_period), label, active == Setting.Start, { toggle(Setting.Start) }, whole = true) {
                            Row(
                                Modifier.fillMaxWidth().semantics(mergeDescendants = false) { contentDescription = label },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StepButton(R.drawable.ic_chevron_left, stringResource(R.string.print_earlier), true) {
                                    onChange(settings.copy(start = PrintSettings.step(settings.kind, settings.start, -1)))
                                }
                                TextMMD(
                                    label, Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                StepButton(R.drawable.ic_chevron_right, stringResource(R.string.print_later), true) {
                                    onChange(settings.copy(start = PrintSettings.step(settings.kind, settings.start, 1)))
                                }
                            }
                        }
                    }
                    PrintRow(countLabel, settings.count.toString(), active == Setting.Count, { toggle(Setting.Count) }) {
                        Counter(countLabel, settings.count, 1, PrintSettings.MAX_COUNT) { onChange(settings.copy(count = it)) }
                    }
                    PrintRow(
                        stringResource(R.string.print_habits),
                        stringResource(if (blank) R.string.print_blank_rows else R.string.print_current),
                        active == Setting.Habits, { toggle(Setting.Habits) }, whole = true,
                    ) {
                        Choice(
                            stringResource(R.string.print_habits), blank,
                            listOf(false to stringResource(R.string.print_current), true to stringResource(R.string.print_blank_rows)),
                            enabled = { !(it == false && noHabits) },
                        ) { choose(settings.copy(blank = it)) }
                    }
                    if (blank) {
                        PrintRow(stringResource(R.string.print_rows), rows.toString(), active == Setting.Rows, { toggle(Setting.Rows) }) {
                            Counter(stringResource(R.string.print_rows), rows, 1, capacity) { onChange(settings.copy(rows = it)) }
                        }
                    }
                    if (settings.dated && !blank) {
                        PrintRow(
                            stringResource(R.string.print_entries),
                            stringResource(if (settings.history) R.string.print_history else R.string.print_empty),
                            active == Setting.Entries, { toggle(Setting.Entries) }, whole = true,
                        ) {
                            Choice(
                                stringResource(R.string.print_entries), settings.history,
                                listOf(false to stringResource(R.string.print_empty), true to stringResource(R.string.print_history)),
                            ) { choose(settings.copy(history = it)) }
                        }
                    }
                }
            }
            DottedDivider()
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
                val pages = settings.copy(blank = blank, rows = rows).pageCount(habitCount, style)
                TextMMD(
                    pluralStringResource(R.plurals.print_pages, pages, pages),
                    Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                AppButton(stringResource(R.string.print_action), onPrint)
            }
        }
    }
}

@androidx.annotation.StringRes
private fun kindName(kind: PrintKind) = when (kind) {
    PrintKind.Day -> R.string.view_day
    PrintKind.Week -> R.string.view_week
    PrintKind.Month -> R.string.print_view_month
}

/** The period with its year, in the words of the language (ICU skeletons). */
internal fun periodLabel(kind: PrintKind, start: LocalDate, locale: Locale): String = when (kind) {
    PrintKind.Month -> formatDate(start, "yMMMM", locale)
    PrintKind.Day -> formatDate(start, "yMMMEd", locale)
    PrintKind.Week -> {
        val first = start.monday()
        val format = DateIntervalFormat.getInstance("yMMMd", locale).apply { timeZone = TimeZone.GMT_ZONE }
        format.format(DateInterval(first.millis(), first.plusDays(6).millis()))
    }
}

private fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/**
 * One row of 64 dp. Resting: the name, the value in bold and the pencil; the whole row is the target. Edited: a control
 * that names itself ([whole]) takes the whole row, the name hidden; a counter keeps the name, and a tap on it ends the edit.
 */
@Composable
private fun PrintRow(
    label: String,
    value: String,
    active: Boolean,
    onToggle: () -> Unit,
    whole: Boolean = false,
    control: @Composable () -> Unit,
) {
    Column {
        if (!active) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = ListRowHeight)
                    .clickable(onClick = onToggle, role = Role.Button, interactionSource = null, indication = null)
                    .semantics { contentDescription = "$label: $value" }
                    .padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextMMD(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextMMD(value, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        } else if (whole) {
            Box(Modifier.fillMaxWidth().heightIn(min = ListRowHeight).padding(end = 16.dp), contentAlignment = Alignment.Center) { control() }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = ListRowHeight).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TextMMD(
                    label,
                    Modifier.weight(1f).clickable(onClick = onToggle, role = Role.Button, interactionSource = null, indication = null),
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                control()
            }
        }
        DottedDivider()
    }
}

/** A choice of a few options side by side: the chosen one is the black button, the others are outlined. */
@Composable
private fun <T> Choice(
    label: String,
    value: T,
    options: List<Pair<T, String>>,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    onSelect: (T) -> Unit,
) {
    Row(
        modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (option, name) ->
            val on = enabled(option)
            Box(
                Modifier.weight(1f).selectable(selected = option == value, enabled = on, role = Role.RadioButton, interactionSource = null, indication = null, onClick = { onSelect(option) }),
            ) {
                if (option == value) AppButton(name, {}, Modifier.fillMaxWidth(), true)
                else AppOutlinedButton(name, {}, Modifier.fillMaxWidth(), on)
            }
        }
    }
}

/** − and + around the value; a button at its limit is dotted. */
@Composable
private fun Counter(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(null, stringResource(R.string.print_fewer, label), value > min, "−") { onChange(value - 1) }
        TextMMD(value.toString(), Modifier.widthIn(min = 40.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
        StepButton(null, stringResource(R.string.print_more, label), value < max, "+") { onChange(value + 1) }
    }
}

/** A 48 dp square button with an icon or a sign; not available = dotted, no grey. */
@Composable
private fun StepButton(@DrawableRes icon: Int?, description: String, enabled: Boolean, sign: String? = null, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val radius = ButtonDefaultsMMD.buttonCornerRadius
    val base = Modifier.size(48.dp)
    Box(
        (if (enabled) base.border(outlineBorder(), RoundedCornerShape(radius)) else base.drawBehind { drawDottedBox(ink, Offset.Zero, size, radius) })
            .clickable(enabled = enabled, onClickLabel = description, role = Role.Button, interactionSource = null, indication = null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(28.dp), tint = ink)
        else TextMMD(sign.orEmpty(), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
    }
}

@Preview(widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun PrintPreview() {
    val today = LocalDate.of(2026, 12, 10)
    AppTheme { PrintScreen(PrintSettings.initial(today), today, 5, AppStyle(), {}, {}, {}) }
}
