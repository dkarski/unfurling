package dev.dkarski.unfurling.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R

/** As in Mudita's Alarm: a bold centred text over an outlined button, a little above the middle, with an illustration above the text. */
@Composable
fun EmptyState(onAdd: () -> Unit, modifier: Modifier = Modifier, text: String = stringResource(R.string.manage_empty), scene: Scene = Scene.Manage, description: String? = null, actionLabel: String = stringResource(R.string.habit_add)) = EmptyState(text, modifier, scene, description) {
    Spacer(Modifier.height(24.dp))
    AppOutlinedButton(actionLabel, onAdd, Modifier)
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier, scene: Scene? = null, description: String? = null, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.8f))
        if (scene != null) {
            Illustration(scene, Modifier.width(240.dp))
            Spacer(Modifier.height(16.dp))
        }
        TextMMD(
            text, style = MaterialTheme.typography.titleLarge, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        if (description != null) {
            Spacer(Modifier.height(12.dp))
            TextMMD(description, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        action()
        Spacer(Modifier.weight(1f))
    }
}
