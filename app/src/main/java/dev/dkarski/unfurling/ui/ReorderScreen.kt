package dev.dkarski.unfurling.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.lazy.LazyColumnMMD
import com.mudita.mmd.components.radio_button.RadioButtonMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.components.HeaderButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme

/**
 * The first habit is chosen at the start, which shows how it works without words. The chosen one moves with buttons that stay in place: arrows in the rows would move away from under the finger,
 * and dragging redraws an E Ink panel all the time. Every step is saved at once, so leaving in any way keeps the order.
 */
@Composable
fun ReorderScreen(habits: List<Habit>, onMove: (String, Int) -> Unit, onDone: () -> Unit, message: String? = null) {
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = habits.indexOfFirst { it.id == chosenId }.coerceAtLeast(0)
    val list = rememberLazyListState()
    LaunchedEffect(chosen) {
        // Keep the moved habit fully visible, without animated scrolling.
        val info = list.layoutInfo
        val fits = info.visibleItemsInfo.any { it.index == chosen && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
        if (!fits) list.scrollToItem((chosen - 2).coerceAtLeast(0))
    }
    SecondaryLayout(
        stringResource(R.string.reorder_title), onDone,
        actions = { HeaderButton(stringResource(R.string.done), onDone) },
    ) {
        Column(Modifier.fillMaxSize()) {
            Message(message)
            LazyColumnMMD(Modifier.fillMaxWidth().weight(1f), state = list, scrollStep = 5) {
                itemsIndexed(habits, key = { _, habit -> habit.id }) { index, habit ->
                    val selected = index == chosen
                    Column {
                        Row(
                            Modifier.fillMaxWidth().height(ListRowHeight)
                                .selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton) { chosenId = habit.id }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { RadioButtonMMD(selected = selected, onClick = null) }
                            Spacer(Modifier.width(16.dp))
                            HabitIcon(habit.name, habitIconRes(habit.icon), 28, MaterialTheme.colorScheme.onBackground)
                            RowName(habit.name, Modifier.weight(1f).padding(start = 16.dp), if (selected) FontWeight.Bold else FontWeight.Normal)
                        }
                        DottedDivider(Modifier.padding(start = 60.dp))
                    }
                }
            }
            BottomBar(list) {
                val move = { by: Int -> habits.getOrNull(chosen)?.let { chosenId = it.id; onMove(it.id, by) } }
                val half = Modifier.weight(1f)
                AppOutlinedButton(stringResource(R.string.move_up), { move(-1) }, half, chosen > 0, R.drawable.ic_chevron_up)
                AppOutlinedButton(stringResource(R.string.move_down), { move(1) }, half, chosen < habits.lastIndex, R.drawable.ic_chevron_down)
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun ReorderPreview() {
    AppTheme { ReorderScreen(List(3) { Habit("$it", "Reading $it", "book-open", it, false, 0, 0) }, { _, _ -> }, {}) }
}
