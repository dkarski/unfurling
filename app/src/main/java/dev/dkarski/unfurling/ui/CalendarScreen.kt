package dev.dkarski.unfurling.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.month.MonthGrid
import dev.dkarski.unfurling.ui.month.MonthNav
import dev.dkarski.unfurling.ui.month.index
import dev.dkarski.unfurling.ui.month.monthOf
import dev.dkarski.unfurling.ui.theme.AppTheme
import java.time.LocalDate
import java.time.YearMonth

/**
 * Going to a day, nothing else: no marks and no numbers of entries (ROADMAP K3). "Today" lives only here.
 * Plain numbers, as a calendar and not a form (26.11.2026): today bold, the chosen day bold with a short line under it,
 * future days in a thinner cut and not selectable. No boxes, frames or dotted fields.
 * Own grid instead of DatePickerMMD: that one scrolls months smoothly, draws unavailable days grey and has a text input mode.
 */
@Composable
fun CalendarScreen(selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onBack: () -> Unit) {
    var shown by rememberSaveable { mutableIntStateOf(YearMonth.from(selected).index()) }
    val month = monthOf(shown)
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    SecondaryLayout(stringResource(R.string.calendar_title), onBack) {
        Column(Modifier.fillMaxSize()) {
            MonthNav(month, canNext = month < YearMonth.from(today)) { shown = it.index() }
            val todayWord = stringResource(R.string.calendar_today)
            MonthGrid(month, 50.dp, Modifier.padding(horizontal = 8.dp)) { date, _, _ ->
                val future = date > today
                val chosen = date == selected
                val spoken = formatDate(date, "yMMMMEEEEd", locale).let { if (date == today) "$todayWord, $it" else it }
                val ink = colors.onBackground
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(chosen, enabled = !future, interactionSource = null, indication = null, role = Role.RadioButton) { onPick(date) }
                        .clearAndSetSemantics { contentDescription = spoken },
                    contentAlignment = Alignment.Center,
                ) {
                    TextMMD(
                        "${date.dayOfMonth}", fontSize = 19.sp, color = ink,
                        fontWeight = when { chosen || date == today -> FontWeight.Black; future -> FontWeight.Light; else -> FontWeight.Normal },
                        modifier = if (chosen) Modifier.drawBehind {
                            val w = 22.dp.toPx()
                            drawRect(ink, Offset((size.width - w) / 2, size.height + 2.dp.toPx()), Size(w, 3.dp.toPx()))
                        } else Modifier,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            AppOutlinedButton(stringResource(R.string.calendar_today), { onPick(today) }, Modifier.fillMaxWidth().padding(16.dp))
        }
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun CalendarPreview() {
    val today = LocalDate.of(2026, 11, 25)
    AppTheme { CalendarScreen(today.minusDays(3), today, {}, {}) }
}
