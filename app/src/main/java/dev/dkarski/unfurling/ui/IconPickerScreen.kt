package dev.dkarski.unfurling.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.HabitIcons
import dev.dkarski.unfurling.ui.theme.AppTheme

const val ICON_COLUMNS = 6
private const val ROWS = 9
internal val IconRowHeight = 49.7.dp

/** One tap chooses. The first cell is "no icon": the letters of [name]. Everything fits on one screen, nothing scrolls. */
@Composable
fun IconPickerScreen(name: String, selected: String?, onPick: (String?) -> Unit, onBack: () -> Unit) {
    val options = listOf(null) + HabitIcons.keys
    SecondaryLayout(stringResource(R.string.icon_title), onBack) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp)) {
            repeat(ROWS) { row ->
                Row(Modifier.fillMaxWidth().height(IconRowHeight)) {
                    repeat(ICON_COLUMNS) { column ->
                        val index = row * ICON_COLUMNS + column
                        if (index < options.size) {
                            IconOption(name, options[index], options[index] == selected, Modifier.weight(1f).fillMaxSize()) { onPick(options[index]) }
                        } else {
                            Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** [key] null = no icon. */
@Composable
fun IconOption(name: String, key: String?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = if (key == null) stringResource(R.string.icon_none) else stringResource(R.string.icon_number, HabitIcons.keys.indexOf(key) + 1)
    Box(
        modifier
            .selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
,
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(45.7.dp).background(if (selected) colors.onBackground else colors.background, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            HabitIcon(name.ifBlank { "Aa" }, key?.let { HabitIcons[it] }, 32, if (selected) colors.background else colors.onBackground)
        }
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun IconPickerPreview() { AppTheme { IconPickerScreen("Reading", "book-open", {}, {}) } }
