package dev.dkarski.unfurling.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.week.week

/** Static E Ink callouts, below the first real row. No panel, overlay or animation. */
@Composable
fun FirstHabitTip(style: AppStyle, weekDay: Int?, onDismiss: () -> Unit) {
    val metrics = style.week
    val ink = MaterialTheme.colorScheme.onBackground
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Canvas(Modifier.fillMaxWidth().height(52.dp)) {
            val joined = style.layout.joined
            val outer = if (style.layout == HabitLayout.Grid || style.layout == HabitLayout.Band) 8.dp.toPx() else 0f
            val icon = if (weekDay == null) outer + (metrics.iconColumn + if (joined) 0.dp else 12.dp).toPx() / 2
                else if (style.layout == HabitLayout.Named) 16.dp.toPx() + metrics.icon.dp.toPx()/2
                else metrics.margin.toPx() + if (style.layout == HabitLayout.Boxes || style.layout == HabitLayout.Grid) metrics.icon.dp.toPx()/2 else metrics.iconColumn.toPx()/2
            val field = if (weekDay == null) size.width - outer - (metrics.boxW.dp.toPx() + (if (joined) 20.dp else 28.dp).toPx())/2
                else {
                    val start = metrics.margin.toPx() + if (style.layout == HabitLayout.Named) 0f else metrics.iconColumn.toPx()
                    start + (size.width - start - metrics.marginEnd.toPx()) / 7 * (weekDay + 0.5f)
                }
            fun leader(x: Float, direction: Float) {
                val path = Path().apply {
                    moveTo(x, 0f)
                    lineTo(x, 32.dp.toPx())
                    quadraticTo(x, 43.dp.toPx(), x + direction * 11.dp.toPx(), 43.dp.toPx())
                    lineTo(x + direction * 24.dp.toPx(), 43.dp.toPx())
                }
                drawPath(path, ink, style = Stroke(1.dp.toPx()))
            }
            if (weekDay == null) {
                leader(icon, 1f)
                leader(field, -1f)
            } else {
                // The first day can be close to the icon. Keep the curves ordered as they fan out to the captions.
                fun weekLeader(start: Float, end: Float) {
                    val path = Path().apply {
                        moveTo(start, 0f)
                        cubicTo(start, 22.dp.toPx(), end, 21.dp.toPx(), end, 43.dp.toPx())
                    }
                    drawPath(path, ink, style = Stroke(1.dp.toPx()))
                }
                val iconStart = if (style.layout == HabitLayout.Named) {
                    minOf(icon, field - 8.dp.toPx()).coerceAtLeast(16.dp.toPx())
                } else icon
                weekLeader(iconStart, size.width * 0.24f)
                weekLeader(field, size.width * 0.76f)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            TextMMD(stringResource(R.string.first_use_history), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextMMD(stringResource(R.string.first_use_mark), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
        }
        Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Box(Modifier.heightIn(min = 48.dp).clickable(null, null, role = Role.Button, onClick = onDismiss).padding(horizontal = 20.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                TextMMD(stringResource(R.string.first_use_dismiss), color = ink, fontWeight = FontWeight.Black)
            }
        }
    }
}
