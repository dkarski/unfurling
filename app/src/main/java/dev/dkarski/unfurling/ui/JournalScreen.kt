package dev.dkarski.unfurling.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.top_app_bar.TopAppBarMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.monday
import dev.dkarski.unfurling.ui.components.EmptyState
import dev.dkarski.unfurling.ui.components.Scene
import dev.dkarski.unfurling.ui.components.HeaderIcon
import dev.dkarski.unfurling.ui.day.DayList
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.theme.AppTheme
import dev.dkarski.unfurling.ui.week.WeekList
import java.time.LocalDate

/** The two ways to look at the journal. The names are saved keys. */
enum class JournalView { Day, Week }

/**
 * The main screen: the date with arrows (a tap on it opens the calendar) and the habits. Day or Week is chosen in the menu,
 * so the screen keeps its room for habits (BACKLOG: no switch on the Kompakt's main screen).
 * [habits] null = not loaded yet: nothing is drawn, so the empty start does not flash. Nothing lies after [today].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(
    habits: List<Habit>?,
    view: JournalView,
    date: LocalDate,
    today: LocalDate,
    isDone: (String, LocalDate) -> Boolean,
    onToggle: (String, LocalDate) -> Unit,
    onDate: (LocalDate) -> Unit,
    onCalendar: () -> Unit,
    onHabit: (Habit) -> Unit,
    onAddFirst: () -> Unit,
    onMenu: () -> Unit,
    message: String? = null,
    firstHabit: Boolean = false,
    showTip: Boolean = false,
    onDismissTip: () -> Unit = {},
    style: AppStyle = AppStyle(),
) {
    val locale = LocalConfiguration.current.locales[0]
    val empty = habits?.isEmpty() == true
    // Until the journal is read the header shows nothing, so the first frame does not jump from a date to the app name.
    val browse = habits?.isNotEmpty() == true
    val week = view == JournalView.Week
    val step = if (week) 7L else 1L
    val canNext = if (week) date.monday() < today.monday() else date < today
    val title = when {
        week -> weekLabel(date.monday(), today, locale)
        date == today -> stringResource(R.string.today_label, formatDate(date, "MMMd", locale))
        else -> dayLabel(date, today, locale)
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBarMMD(
            showDivider = false, // as in SecondaryLayout
            navigationIcon = {
                if (browse) IconButton(onClick = { onDate(date.minusDays(step)) }) {
                    Icon(painterResource(R.drawable.ic_chevron_left), stringResource(if (week) R.string.week_previous else R.string.day_previous), Modifier.size(HeaderIcon))
                }
            },
            title = {
                // Without habits there is nothing to browse: the name of the app, as in Mudita's own apps.
                if (empty) TextMMD(stringResource(R.string.app_name), fontWeight = FontWeight.Black)
                else if (browse) Row(
                    Modifier.clickable(null, null, onClickLabel = stringResource(R.string.calendar_title), role = Role.Button, onClick = onCalendar),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextMMD(title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(painterResource(R.drawable.ic_chevron_down), null, Modifier.padding(start = 2.dp).size(22.dp))
                }
            },
            actions = {
                // No control where there is nothing to go to; its place stays, so the menu does not move.
                if (browse && canNext) IconButton(onClick = { onDate(minOf(date.plusDays(step), today)) }) {
                    Icon(painterResource(R.drawable.ic_chevron_right), stringResource(if (week) R.string.week_next else R.string.day_next), Modifier.size(HeaderIcon))
                } else Spacer(Modifier.size(48.dp))
                IconButton(onClick = onMenu) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.menu_title), Modifier.size(HeaderIcon)) }
            },
        )
        HorizontalDividerMMD()
        Message(message)
        when {
            habits == null -> Unit
            // The first start says what the app is about; the button says what to do (no repeating it in the title).
            empty -> EmptyState(onAddFirst, text = stringResource(R.string.journal_empty), scene = Scene.Empty, description = stringResource(R.string.first_use_explain), actionLabel = stringResource(if (firstHabit) R.string.first_habit_add else R.string.habit_add))
            week -> WeekList(habits, date.monday(), today, isDone, onToggle, onHabit, style, Modifier.weight(1f), tip = if (showTip) ({ dev.dkarski.unfurling.ui.components.FirstHabitTip(style, if (week) date.dayOfWeek.value - 1 else null, onDismissTip) }) else null)
            else -> DayList(habits, date, isDone, onToggle, onHabit, style, Modifier.weight(1f), tip = if (showTip) ({ dev.dkarski.unfurling.ui.components.FirstHabitTip(style, if (week) date.dayOfWeek.value - 1 else null, onDismissTip) }) else null)
        }
    }
}

@Preview(widthDp = 360, heightDp = 600, showBackground = true)
@Composable
private fun JournalPreview() {
    val today = LocalDate.of(2026, 11, 25)
    val habits = listOf("Reading", "Walk").mapIndexed { i, name -> Habit(name, name, null, i, false, 0, 0) }
    AppTheme { JournalScreen(habits, JournalView.Day, today, today, { _, d -> d.dayOfMonth % 2 == 1 }, { _, _ -> }, {}, {}, {}, {}, {}) }
}
