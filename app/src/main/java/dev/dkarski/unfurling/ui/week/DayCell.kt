package dev.dkarski.unfurling.ui.week

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.drawMark

/**
 * One habit on one day. The whole cell is the touch target; a future day is dotted and cannot be toggled.
 * [doneBefore] / [doneAfter] are used only by [DoneMark.Chain].
 */
@Composable
fun DayCell(
    style: AppStyle,
    habitName: String,
    habitIcon: Int?,
    dayNumber: Int,
    description: String,
    done: Boolean,
    future: Boolean,
    first: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    doneBefore: Boolean = false,
    doneAfter: Boolean = false,
) {
    val layout = style.layout
    val mark = style.mark
    val metrics = style.week
    val colors = MaterialTheme.colorScheme
    val ink = colors.onBackground
    Box(
        modifier
            .height(metrics.row.dp)
            // No indication: a ripple would flash on E Ink.
            .toggleable(
                value = done, enabled = !future, role = Role.Checkbox, indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = description }
            .drawBehind {
                if (layout.joined) cellLines(layout, ink, first, future)
                val area = if (layout.joined) joinedArea(layout) else boxArea(metrics)
                drawMark(mark, area, done, !layout.joined, future, ink, colors.background, doneBefore, doneAfter)
            },
        contentAlignment = Alignment.Center,
    ) {
        val content = if (done) colors.background else ink
        if (mark == DoneMark.Date) TextMMD("$dayNumber", fontSize = (metrics.text - 3).sp, lineHeight = metrics.text.sp, color = content)
        if (mark == DoneMark.Icon && done) HabitIcon(habitName, habitIcon, (minOf(metrics.boxW, metrics.boxH) * 0.7f).toInt(), content)
    }
}
