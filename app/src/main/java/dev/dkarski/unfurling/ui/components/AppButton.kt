package dev.dkarski.unfurling.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.buttons.ButtonDefaultsMMD
import com.mudita.mmd.components.buttons.ButtonMMD
import com.mudita.mmd.components.buttons.OutlinedButtonMMD
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.ui.theme.outlineBorder

/** MMD Button, size medium. ButtonMMD alone is only 38 dp high. */
val ButtonHeight = 48.dp

/** MMD Button, size small, for top bars. */
private val SmallButtonHeight = 36.dp

/** The black button: the expected choice, one on a screen. Not enabled: dotted instead of MMD's grey. */
@Composable
fun AppButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true) {
    if (enabled) ButtonMMD(onClick, modifier.height(ButtonHeight)) { Label(text) }
    else DottedButton(text, null, modifier.height(ButtonHeight))
}

/** The outlined button: every other choice. */
@Composable
fun AppOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    if (enabled) OutlinedButtonMMD(
        onClick = onClick, modifier = modifier.height(ButtonHeight), border = outlineBorder(),
    ) {
        if (icon != null) LeadingIcon(icon)
        Label(text)
    } else DottedButton(text, icon, modifier.height(ButtonHeight))
}

/** The main action of a screen in the top bar, like Create in Mudita's Alarm: it stays visible above the keyboard. */
@Composable
fun HeaderButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val modifier = Modifier.padding(end = HeaderEnd).height(SmallButtonHeight)
    if (enabled) ButtonMMD(onClick, modifier, contentPadding = SmallPadding) { Label(text) } else DottedButton(text, null, modifier, SmallPadding)
}

/** A lesser action in the top bar, for example selecting all. */
@Composable
fun HeaderOutlinedButton(text: String, onClick: () -> Unit) {
    OutlinedButtonMMD(
        onClick = onClick, modifier = Modifier.padding(end = HeaderEnd).height(SmallButtonHeight),
        border = outlineBorder(), contentPadding = SmallPadding,
    ) { Label(text) }
}

private val SmallPadding = PaddingValues(horizontal = 14.dp)

/** With the top bar's own padding the button ends 16 dp from the edge. */
private val HeaderEnd = 12.dp

/**
 * MMD draws buttons in Lato Black, in the button text style (labelLarge). The dotted button uses the same label, so a
 * button keeps its size when it becomes unavailable and nothing beside it moves.
 */
@Composable
private fun Label(text: String) =
    TextMMD(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun LeadingIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), null)
    Spacer(Modifier.width(8.dp))
}

/**
 * Takes the place of a button that cannot be used now: nothing moves, and no grey, which E Ink refreshes badly.
 * Same minimum size, padding and label as the MMD button it replaces.
 */
@Composable
private fun DottedButton(text: String, @DrawableRes icon: Int?, modifier: Modifier, padding: PaddingValues = PaddingValues(horizontal = 16.dp)) {
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        modifier.defaultMinSize(ButtonDefaultsMMD.minWidth, ButtonDefaultsMMD.minHeight)
            .drawBehind { drawDottedBox(ink, Offset.Zero, size, ButtonDefaultsMMD.buttonCornerRadius) }
            .clearAndSetSemantics { contentDescription = text; role = Role.Button; disabled() },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(padding), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) LeadingIcon(icon)
            Label(text)
        }
    }
}

/** Black dots for what cannot be used yet. */
fun dottedStroke(width: Float) = Stroke(width, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, width * 2.5f)))

fun DrawScope.drawDottedBox(color: Color, topLeft: Offset, size: Size, radius: Dp) {
    val stroke = dottedStroke(2f)
    val half = stroke.width / 2
    drawRoundRect(
        color, topLeft + Offset(half, half), Size(size.width - stroke.width, size.height - stroke.width),
        CornerRadius(radius.toPx()), style = stroke,
    )
}
