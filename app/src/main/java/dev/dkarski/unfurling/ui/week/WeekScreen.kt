package dev.dkarski.unfurling.ui.week

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.mmd.components.lazy.LazyColumnMMD
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.weekFrom
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme
import java.time.LocalDate

/** The week of [monday]: one row per habit under day headers that stay in place. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WeekList(
    habits: List<Habit>,
    monday: LocalDate,
    today: LocalDate,
    isDone: (String, LocalDate) -> Boolean,
    onToggle: (String, LocalDate) -> Unit,
    onHabit: (Habit) -> Unit,
    style: AppStyle,
    modifier: Modifier = Modifier,
    tip: (@Composable () -> Unit)? = null,
) {
    val week = remember(monday) { weekFrom(monday) }
    LazyColumnMMD(modifier.fillMaxWidth(), scrollStep = SCROLL_STEP) {
        stickyHeader { WeekHeader(week, today, style) }
        items(habits, key = { it.id }) { habit ->
            HabitRow(
                habit.name, habitIconRes(habit.icon), week, today,
                isDone = { isDone(habit.id, it) }, onToggle = { onToggle(habit.id, it) },
                onHabit = { onHabit(habit) }, style = style,
            )
            if (habit.id == habits.firstOrNull()?.id) tip?.invoke()
        }
    }
}

/** Less than one screen of rows per swipe (E Ink jump scrolling). */
const val SCROLL_STEP = 6

@Preview(widthDp = 360, heightDp = 600, showBackground = true)
@Composable
private fun WeekListPreview() {
    val monday = LocalDate.of(2026, 11, 23)
    val habits = listOf("Reading", "Walk").mapIndexed { i, name -> Habit(name, name, null, i, false, 0, 0) }
    AppTheme { WeekList(habits, monday, monday.plusDays(2), { _, d -> d.dayOfMonth % 2 == 1 }, { _, _ -> }, {}, AppStyle()) }
}
