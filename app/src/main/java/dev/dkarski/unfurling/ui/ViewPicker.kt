package dev.dkarski.unfurling.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.theme.AppTheme

/**
 * Day or Week at the top of the menu, set apart from the list by the illustration language (DECISIONS, 26.11.2026):
 * one fern opening for a day, four at different stages for a week, the name under each. Only the chosen name is bold;
 * the journal itself shows which view is on. Each option takes half the width. A tap switches and goes back to the journal.
 */
@Composable
fun ViewPicker(view: JournalView, onView: (JournalView) -> Unit, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp).selectableGroup()) {
        JournalView.entries.forEach {
            val chosen = it == view
            val name = stringResource(if (it == JournalView.Day) R.string.view_day else R.string.view_week)
            Column(
                Modifier.weight(1f).selectable(chosen, interactionSource = null, indication = null, role = Role.RadioButton) { onView(it) }
                    .semantics(mergeDescendants = true) { contentDescription = name }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painterResource(if (it == JournalView.Day) R.drawable.ill_view_day else R.drawable.ill_view_week), null,
                    Modifier.height(56.dp), colorFilter = ColorFilter.tint(ink),
                )
                TextMMD(name, Modifier.padding(top = 8.dp), fontSize = 20.sp, lineHeight = 24.sp, fontWeight = if (chosen) FontWeight.Black else FontWeight.Normal)
            }
        }
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun ViewPickerPreview() {
    AppTheme { ViewPicker(JournalView.Week, {}) }
}
