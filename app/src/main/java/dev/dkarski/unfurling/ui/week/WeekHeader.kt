package dev.dkarski.unfurling.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitLayout
import java.time.LocalDate

internal val DayNames = listOf(
    R.string.day_mon, R.string.day_tue, R.string.day_wed, R.string.day_thu, R.string.day_fri, R.string.day_sat, R.string.day_sun,
)

/** Use as a sticky header inside the list: then columns stay above the cells when the scroll bar takes width. */
@Composable
fun WeekHeader(week: List<LocalDate>, today: LocalDate, style: AppStyle = AppStyle()) {
    val layout = style.layout
    val mark = style.mark
    val metrics = style.week
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        Row(Modifier.padding(start = style.week.margin, end = style.week.marginEnd)) {
            if (layout != HabitLayout.Named) Spacer(Modifier.width(style.week.iconColumn))
            week.forEachIndexed { i, date ->
                Column(
                    Modifier.weight(1f)
                        .drawBehind { if (layout == HabitLayout.Sheet) columnLine(colors.outline, first = i == 0) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val numbers = mark != DoneMark.Date // otherwise they are in the boxes
                    val small = if (numbers) metrics.text - 4 else metrics.text - 1
                    val color = colors.onBackground
                    val weight = if (date == today) FontWeight.Bold else FontWeight.Normal
                    TextMMD(
                        stringResource(DayNames[date.dayOfWeek.ordinal]), fontSize = small.sp, lineHeight = (small + 3).sp,
                        color = color, fontWeight = weight,
                    )
                    if (numbers) TextMMD(
                        "${date.dayOfMonth}", fontSize = metrics.text.sp, lineHeight = (metrics.text + 5).sp,
                        color = color, fontWeight = weight,
                    )
                }
            }
        }
        when (layout) {
            HabitLayout.Grid -> Row(Modifier.padding(start = style.week.margin, end = style.week.marginEnd)) {
                Spacer(Modifier.width(style.week.iconColumn))
                Box(Modifier.weight(1f).height(1.5.dp).background(colors.outline))
            }
            HabitLayout.Sheet -> Box(Modifier.fillMaxWidth().height(2.dp).background(colors.outline))
            HabitLayout.Band -> Unit
            else -> DottedDivider()
        }
    }
}
