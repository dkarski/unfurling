package dev.dkarski.unfurling.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.ui.components.AppButton
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme

/** Long enough for the second tap of a double tap on the previous screen, too short to notice. */
private const val DOUBLE_TAP_MILLIS = 700L

private const val NAMES_SHOWN = 5

@Composable
fun ArchiveConfirm(habits: List<Habit>, onArchive: () -> Unit, onCancel: () -> Unit) {
    ConfirmScreen(
        stringResource(R.string.archive_title), habits, stringResource(R.string.archive_text), null,
        stringResource(R.string.archive), destructive = false, onArchive, onCancel,
    )
}

/** [wholeArchive]: nothing will be left there, which must be said. */
@Composable
fun DeleteConfirm(habits: List<Habit>, wholeArchive: Boolean, onDelete: () -> Unit, onCancel: () -> Unit) {
    ConfirmScreen(
        stringResource(if (wholeArchive) R.string.delete_all_title else R.string.delete_title), habits,
        stringResource(R.string.delete_text), stringResource(R.string.delete_warning),
        stringResource(R.string.delete), destructive = true, onDelete, onCancel,
    )
}

/**
 * One question about one action, for one or many habits: what, the consequence in a line, yes or no.
 * Cancel is always at the bottom. The black button is the expected choice, so it is never the destructive one.
 * Right after opening it confirms nothing: a double tap on the previous screen must not answer the question.
 */
@Composable
fun ConfirmScreen(
    title: String,
    habits: List<Habit>,
    text: String,
    warning: String?,
    confirm: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val openedAt = remember { SystemClock.uptimeMillis() }
    val answer = { if (SystemClock.uptimeMillis() - openedAt > DOUBLE_TAP_MILLIS) onConfirm() }
    SecondaryLayout(title, onCancel) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                habits.take(NAMES_SHOWN).forEach { habit ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        HabitIcon(habit.name, habitIconRes(habit.icon), 28, MaterialTheme.colorScheme.onBackground)
                        TextMMD(
                            habit.name, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            maxLines = if (habits.size == 1) 3 else 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (habits.size > NAMES_SHOWN) {
                    TextMMD(stringResource(R.string.more_habits, habits.size - NAMES_SHOWN), Modifier.padding(start = 40.dp), style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.height(16.dp))
                if (warning == null) TextMMD(text, style = MaterialTheme.typography.bodyLarge)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    // MMD Dialog: a warning icon only where the action is irreversible.
                    Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(28.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        TextMMD(text, style = MaterialTheme.typography.bodyLarge)
                        TextMMD(warning, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (destructive) AppOutlinedButton(confirm, answer) else AppButton(confirm, answer)
            Spacer(Modifier.height(12.dp))
            if (destructive) AppButton(stringResource(R.string.cancel), onCancel) else AppOutlinedButton(stringResource(R.string.cancel), onCancel)
        }
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun DeletePreview() {
    AppTheme { DeleteConfirm(List(7) { Habit("$it", "Reading $it", "book-open", it, true, 0, 0) }, true, {}, {}) }
}
