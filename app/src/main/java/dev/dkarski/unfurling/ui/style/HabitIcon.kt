package dev.dkarski.unfurling.ui.style

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.data.monogram

/** A habit may have no icon: two letters stand in. */
@Composable
internal fun HabitIcon(name: String, @DrawableRes icon: Int?, size: Int, color: Color) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(size.dp), tint = color)
    else Box(Modifier.size(size.dp).border(1.5.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        // The button or row around says the name; the letters are only a picture.
        TextMMD(monogram(name), Modifier.clearAndSetSemantics {}, fontSize = (size * 0.46f).sp, lineHeight = (size * 0.6f).sp, fontWeight = FontWeight.Bold, color = color)
    }
}
