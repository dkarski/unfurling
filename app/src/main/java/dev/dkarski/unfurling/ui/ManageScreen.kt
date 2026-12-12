package dev.dkarski.unfurling.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.checkbox.TriStateCheckboxMMD
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.lazy.LazyColumnMMD
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.ui.components.AppButton
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.components.EmptyState
import dev.dkarski.unfurling.ui.components.Scene
import dev.dkarski.unfurling.ui.components.HeaderIcon
import dev.dkarski.unfurling.ui.components.HeaderOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme

/** The same items in the same places, whatever the lists hold. */
@Composable
fun MenuScreen(view: JournalView, onView: (JournalView) -> Unit, onManage: () -> Unit, onArchived: () -> Unit, onPrint: () -> Unit, onSettings: () -> Unit, onBack: () -> Unit) {
    SecondaryLayout(stringResource(R.string.menu_title), onBack) {
        Column {
            ViewPicker(view, onView)
            HorizontalDividerMMD()
            Column(Modifier.padding(start = 16.dp)) {
                SettingsRow(stringResource(R.string.manage_title), onManage)
                DottedDivider()
                SettingsRow(stringResource(R.string.archived_menu), onArchived)
                DottedDivider()
                SettingsRow(stringResource(R.string.menu_print), onPrint)
                DottedDivider()
                SettingsRow(stringResource(R.string.settings_title), onSettings)
                DottedDivider()
            }
        }
    }
}

/** [selected] not null = the mode of selecting many, entered by Select or by holding a habit. */
@Composable
fun ManageScreen(
    habits: List<Habit>,
    selected: List<String>?,
    onEdit: (Habit) -> Unit,
    onSelect: (Habit?) -> Unit,
    onSelectAll: () -> Unit,
    onReorder: () -> Unit,
    onArchive: () -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    message: String? = null,
) {
    SelectableLayout(
        stringResource(R.string.habits_title), habits, selected, onSelect, onSelectAll, onBack,
        actions = {
            if (habits.size > 1) IconButton(onClick = onReorder) { Icon(painterResource(R.drawable.ic_reorder), stringResource(R.string.reorder), Modifier.size(HeaderIcon)) }
        },
    ) {
        val list = rememberLazyListState()
        Message(message)
        if (habits.isEmpty()) EmptyState(onAdd, Modifier.weight(1f))
        else HabitList(habits, list, selected, R.drawable.ic_edit, onTap = onEdit, onSelect, Modifier.weight(1f))
        if (selected != null) BottomBar(list) { AppButton(stringResource(R.string.archive), onArchive, enabled = selected.isNotEmpty()) }
        else if (habits.isNotEmpty()) BottomBar(list) { AppButton(stringResource(R.string.habit_add), onAdd) }
    }
}

/**
 * An archived habit has nothing to open, so a tap selects it just like holding does: one and many are handled the same way.
 * Emptying the archive is selecting all: a delete-all button in sight all the time would be one slip away from everything.
 */
@Composable
fun ArchivedScreen(
    habits: List<Habit>,
    selected: List<String>?,
    onSelect: (Habit?) -> Unit,
    onSelectAll: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    message: String? = null,
) {
    SelectableLayout(stringResource(R.string.archived_title), habits, selected, onSelect, onSelectAll, onBack) {
        val list = rememberLazyListState()
        Message(message)
        if (habits.isEmpty()) EmptyState(stringResource(R.string.archive_empty), Modifier.weight(1f), Scene.Archive)
        else HabitList(habits, list, selected, null, onTap = onSelect, onSelect, Modifier.weight(1f))
        if (selected != null) BottomBar(list) {
            val any = selected.isNotEmpty()
            AppOutlinedButton(stringResource(R.string.delete), onDelete, Modifier.weight(1f), any)
            AppButton(stringResource(R.string.restore), onRestore, Modifier.weight(1f), any)
        }
    }
}

/**
 * A list with a mode of selecting many. MMD: whatever can be held must also have a control in sight, so Select is in the
 * top bar; in the mode All takes its place (a second tap clears). [onSelect] null = start with nothing selected.
 */
@Composable
private fun SelectableLayout(
    title: String,
    habits: List<Habit>,
    selected: List<String>?,
    onSelect: (Habit?) -> Unit,
    onSelectAll: () -> Unit,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    SecondaryLayout(
        if (selected != null) stringResource(R.string.selected_count, selected.size) else title, onBack, close = selected != null,
        actions = {
            if (selected != null) {
                if (habits.size > 1) HeaderOutlinedButton(stringResource(R.string.select_all), onSelectAll)
            } else {
                actions()
                if (habits.isNotEmpty()) HeaderOutlinedButton(stringResource(R.string.select)) { onSelect(null) }
            }
        },
    ) { Column(Modifier.fillMaxSize(), content = content) }
}

/** Habits by icon and name. While selecting, checkboxes replace the icons in the same place, so the names do not move. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitList(
    habits: List<Habit>,
    list: LazyListState,
    selected: List<String>?,
    @DrawableRes trailing: Int?,
    onTap: (Habit) -> Unit,
    onSelect: (Habit) -> Unit,
    modifier: Modifier,
) {
    LazyColumnMMD(modifier.fillMaxWidth(), state = list, scrollStep = 5) {
        items(habits, key = { it.id }) { habit ->
            val checked = selected != null && habit.id in selected
            val touch = if (selected != null) {
                Modifier.toggleable(checked, interactionSource = null, indication = null, role = Role.Checkbox) { onSelect(habit) }
                    .clearAndSetSemantics { contentDescription = habit.name } // one checkbox, not the row and the box inside
            } else {
                Modifier.combinedClickable(
                    interactionSource = null, indication = null, role = Role.Button, onLongClickLabel = stringResource(R.string.select),
                    onLongClick = { onSelect(habit) }, onClick = { onTap(habit) },
                )
            }
            Column {
                // One height for every row: scrolling leaves the lines where they were (MMD Follow the lines).
                Row(touch.fillMaxWidth().height(ListRowHeight).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        // MMD 1.0.2 CheckboxMMD wraps a null callback in a clickable no-op.
                        // Use its passive renderer so the whole row owns touch and semantics.
                        if (selected != null) TriStateCheckboxMMD(state = ToggleableState(checked), onClick = null)
                        else HabitIcon(habit.name, habitIconRes(habit.icon), 28, MaterialTheme.colorScheme.onBackground)
                    }
                    RowName(habit.name, Modifier.weight(1f).padding(horizontal = 16.dp))
                    if (selected == null && trailing != null) {
                        Icon(painterResource(trailing), null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
                DottedDivider(Modifier.padding(start = 60.dp)) // under the text, to the edge
            }
        }
    }
}

/** Two lines at most: they fit in a row of [ListRowHeight]. */
@Composable
fun RowName(name: String, modifier: Modifier, weight: FontWeight = FontWeight.Normal) = TextMMD(
    name, modifier, style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp, fontWeight = weight, maxLines = 2, overflow = TextOverflow.Ellipsis,
)

/** Actions under a list. The line above them appears when rows are hidden behind (MMD List); its place is always there. */
@Composable
fun BottomBar(list: LazyListState, content: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(3.dp)) { if (list.canScrollForward || list.canScrollBackward) HorizontalDividerMMD() }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp), content = content)
}

/** A problem to show above a list. */
@Composable
fun Message(text: String?) {
    if (text == null) return
    TextMMD(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
    DottedDivider()
}

@Preview(widthDp = 360, heightDp = 600, showBackground = true)
@Composable
private fun ManagePreview() {
    AppTheme { ManageScreen(listOf(Habit("1", "Reading", "book-open", 0, false, 0, 0)), null, {}, {}, {}, {}, {}, {}, {}) }
}
