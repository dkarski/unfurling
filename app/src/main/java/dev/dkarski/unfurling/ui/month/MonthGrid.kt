package dev.dkarski.unfurling.ui.month

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.components.HeaderIcon
import dev.dkarski.unfurling.ui.monthLabel
import dev.dkarski.unfurling.ui.week.DayNames
import java.time.LocalDate
import java.time.YearMonth

/**
 * A month from Monday, used by the calendar (to go to a day) and by a habit's month (to fill in entries).
 * [cell] draws one day and must take `Modifier.weight(1f)`; [column] and [row] help to draw lines.
 */
@Composable
fun MonthGrid(
    month: YearMonth,
    cellHeight: Dp,
    modifier: Modifier = Modifier,
    cell: @Composable RowScope.(date: LocalDate, column: Int, row: Int) -> Unit,
) {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.ordinal
    val length = month.lengthOfMonth()
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            DayNames.forEach { TextMMD(stringResource(it), Modifier.weight(1f), fontSize = 15.sp, textAlign = TextAlign.Center) }
        }
        repeat((offset + length + 6) / 7) { row ->
            Row(Modifier.fillMaxWidth().height(cellHeight)) {
                repeat(7) { column ->
                    val day = row * 7 + column - offset
                    if (day in 0 until length) cell(first.plusDays(day.toLong()), column, row) else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** "‹ November 2026 ›". No arrow where there is nothing to go to; its place stays. */
@Composable
fun MonthNav(month: YearMonth, canNext: Boolean, onMonth: (YearMonth) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
            Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.month_previous), Modifier.size(HeaderIcon))
        }
        TextMMD(monthLabel(month, locale), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (canNext) IconButton(onClick = { onMonth(month.plusMonths(1)) }) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.month_next), Modifier.size(HeaderIcon))
        } else Spacer(Modifier.size(48.dp))
    }
}

/** A month saved as one number, for rememberSaveable. */
fun YearMonth.index(): Int = year * 12 + monthValue - 1
fun monthOf(index: Int): YearMonth = YearMonth.of(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1)
