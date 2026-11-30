package dev.dkarski.unfurling.ui.components

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import dev.dkarski.unfurling.R

/** Where an illustration rests: the empty journal, the empty habit list, the empty archive, About. Never in the journal itself. */
enum class Scene { Empty, Manage, Archive, About }

/**
 * The fern in one thin line (style A, chosen 26.11.2026; DECISIONS "Ilustracje"). Drawn in the ink colour, so the dark theme
 * works; decoration only, so no description. Sources: private authoring workspace
 */
@Composable
fun Illustration(scene: Scene, modifier: Modifier = Modifier) {
    val res = when (scene) {
        Scene.Empty -> R.drawable.ill_empty
        Scene.Manage -> R.drawable.ill_manage
        Scene.Archive -> R.drawable.ill_archive
        Scene.About -> R.drawable.ill_about
    }
    Image(painterResource(res), null, modifier, colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground))
}
