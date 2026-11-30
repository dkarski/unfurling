package dev.dkarski.unfurling.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.text_field.TextFieldDefaultsMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.HABIT_NAME_MAX
import dev.dkarski.unfurling.data.cleanName
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.components.HeaderButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.HabitIcon
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.theme.AppTheme

/** Name and one compact icon preview. The full-screen picker preserves the form's saved draft. */
@Composable
fun HabitFormScreen(
    name: String?,
    icon: String?,
    onMoreIcons: (String) -> Unit,
    onSave: (String) -> Unit,
    onArchive: () -> Unit,
    onBack: () -> Unit,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(name.orEmpty(), TextRange(name.orEmpty().length))) }
    val valid = cleanName(text.text) != null
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // A new habit starts with typing (once, not again after the icon picker); an existing one may be opened only to read its name.
    var typing by rememberSaveable { mutableStateOf(name == null) }
    LaunchedEffect(Unit) { if (typing) focus.requestFocus(); typing = false }
    SecondaryLayout(
        stringResource(if (name == null) R.string.habit_new_title else R.string.habit_edit_title), onBack, close = true,
        actions = { HeaderButton(stringResource(R.string.save), { onSave(text.text) }, enabled = valid) },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The height without the keyboard: opening it must only cover the form, not lay it out again.
            val full = remember { FullHeight() }
            full.value = maxOf(full.value, maxHeight)
            Column(Modifier.verticalScroll(rememberScrollState()).height(full.value).padding(start = 16.dp)) {
                Spacer(Modifier.height(12.dp))
                Label(R.string.habit_name)
                // Done hides the keyboard without submitting the form.
                NameField(text, { text = it }, { focusManager.clearFocus() }, Modifier.padding(end = 16.dp).focusRequester(focus))
                Spacer(Modifier.height(16.dp))
                Label(R.string.icon_label)
                DottedDivider()
                Row(
                    Modifier.fillMaxWidth().height(64.dp).clickable { focusManager.clearFocus(); onMoreIcons(text.text) }.padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HabitIcon(text.text.ifBlank { "Aa" }, habitIconRes(icon), 32, MaterialTheme.colorScheme.onBackground)
                    TextMMD(stringResource(R.string.icon_title), Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(24.dp))
                }
                DottedDivider()
                if (name != null) {
                    SettingsRow(stringResource(R.string.archive), { focusManager.clearFocus(); onArchive() })
                }
            }
        }
    }
}

private class FullHeight { var value = 0.dp }

@Composable
private fun Label(text: Int) = TextMMD(stringResource(text), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

/**
 * The look of TextFieldMMD (its own decoration) around a plain field, because TextFieldMMD has a blinking cursor, which would
 * keep refreshing the E Ink panel: here it is off and a still one is drawn instead.
 * The field wraps instead of scrolling sideways, so the cursor position is the position in the layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NameField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val label = stringResource(R.string.habit_name)
    val ink = MaterialTheme.colorScheme.onSurface
    BasicTextField(
        value = value,
        onValueChange = { new ->
            // A line break is never part of a name; too long text is refused, not cut in the middle.
            val line = if ('\n' in new.text) new.copy(text = new.text.replace('\n', ' ')) else new
            if (line.text.length <= HABIT_NAME_MAX || line.text.length <= value.text.length) onChange(line)
        },
        textStyle = MaterialTheme.typography.titleLarge.copy(color = ink),
        cursorBrush = SolidColor(Color.Unspecified),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        onTextLayout = { layout = it },
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        decorationBox = { field ->
            TextFieldDefaultsMMD.DecorationBox(
                value = value.text,
                innerTextField = {
                    Box(
                        Modifier.drawWithContent {
                            drawContent()
                            val result = layout
                            // The layout may be one text change behind.
                            if (focused && value.selection.collapsed && result != null) {
                                val rect = result.getCursorRect(value.selection.end.coerceAtMost(result.layoutInput.text.length))
                                drawLine(ink, Offset(rect.left + 1f, rect.top), Offset(rect.left + 1f, rect.bottom), 2.dp.toPx())
                            }
                        },
                    ) { field() }
                },
                enabled = true,
                singleLine = false,
                visualTransformation = VisualTransformation.None,
                interactionSource = interaction,
                contentPadding = PaddingValues(vertical = 10.dp),
            )
        },
    )
}

@Preview(widthDp = 360, heightDp = 600, showBackground = true)
@Composable
private fun HabitFormPreview() { AppTheme { HabitFormScreen("Reading", "book-open", {}, {}, {}, {}) } }
