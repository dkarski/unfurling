package dev.dkarski.unfurling.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import dev.dkarski.unfurling.ui.components.DottedDivider
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.saveable.rememberSaveable
import com.mudita.mmd.components.checkbox.CheckboxMMD
import com.mudita.mmd.components.lazy.LazyColumnMMD
import dev.dkarski.unfurling.ui.components.AppButton
import dev.dkarski.unfurling.ui.components.HeaderOutlinedButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.HabitsApp
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.Journal
import dev.dkarski.unfurling.data.appearanceOf
import dev.dkarski.unfurling.data.exchange.*
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.theme.AppTheme
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal data class ImportQuestion(val incoming: ExchangePackage, val local: JournalState, val decision: Decision, val source: String)
private data class UndoQuestion(val local: JournalState, val copy: LastImport) {
    val changed get() = changedSince(local, copy)
}

/** Bounded reading even when a document provider does not report a file size. */
internal fun readExchangeFile(input: InputStream): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (out.size() + count > MAX_FILE_BYTES) throw ExchangeException(ExchangeProblem.Foreign)
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

/** Data flow uses the same executor as taps and style changes, never blocking the UI thread. */
@Composable
fun DataRoute(journal: Journal, onJournalReplaced: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as HabitsApp
    var panel by rememberSaveable { mutableStateOf("main") }
    var last by remember { mutableStateOf<LastImport?>(null) }
    var pending by remember { mutableStateOf<ImportQuestion?>(null) }
    var undo by remember { mutableStateOf<UndoQuestion?>(null) }
    var message by remember { mutableIntStateOf(0) }
    var inFlight by remember { mutableIntStateOf(0) }
    val busy by remember { derivedStateOf { inFlight > 0 } }
    var scanning by remember { mutableStateOf(false) }
    var showing by remember { mutableStateOf<ByteArray?>(null) }
    var export by remember { mutableStateOf<ByteArray?>(null) }

    fun failure(error: Throwable) = when (error) {
        is ExchangeException -> when (error.problem) {
            ExchangeProblem.Foreign -> R.string.data_result_foreign
            ExchangeProblem.Newer -> R.string.data_result_newer
            ExchangeProblem.Corrupt -> R.string.data_result_corrupt
        }
        is StaleJournalException -> R.string.data_result_changed
        else -> R.string.data_result_failed
    }
    // One-shot system results and initialization must queue even when another read is pending.
    fun <T> enqueue(task: () -> T, done: (T) -> Unit, failed: (Throwable) -> Unit = { message = failure(it) }, operation: Boolean = true) {
        if (operation) inFlight++
        app.io.execute {
            val result = runCatching(task)
            app.mainExecutor.execute {
                if (operation) inFlight--
                result.fold(done, failed)
            }
        }
    }
    fun <T> run(task: () -> T, done: (T) -> Unit, failed: (Throwable) -> Unit = { message = failure(it) }) {
        if (!busy) enqueue(task, done, failed)
    }
    // Only the last-import label is needed on entry, never the full journal.
    fun refresh() = enqueue({ app.exchange.lastImport() }, { last = it }, operation = false)
    LaunchedEffect(Unit) { refresh() }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val bytes = export
        export = null
        if (uri != null) enqueue({
            // A document picker can outlive this activity/process. Rebuild instead of leaving an empty document.
            val content = bytes ?: packageToFile(toPackage(app.exchange.state(), System.currentTimeMillis()))
            checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(content) }
        }, { }, { message = R.string.data_result_saveFailed })
    }
    fun prepareQuestion(incoming: ExchangePackage, source: String): ImportQuestion {
        val state = app.exchange.state()
        val decision = decide(incoming, state.habitsClock, state.settingsClock, state.habits.isNotEmpty(),
            incoming.settings?.let { appearanceOf(it.values) == appearanceOf(state.settings) } ?: true, System.currentTimeMillis())
        return ImportQuestion(incoming, state, decision, source)
    }
    fun received(question: ImportQuestion) {
        if (question.decision.status == PackageStatus.Same) message = R.string.data_result_same
        else { message = 0; pending = question }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) enqueue({
            val incoming = checkNotNull(context.contentResolver.openInputStream(uri)).use { packageFromFile(readExchangeFile(it)) }
            prepareQuestion(incoming, "file")
        }, ::received)
    }
    val cancel = { pending = null; undo = null; showing = null; scanning = false }
    BackHandler(scanning || showing != null || pending != null || undo != null, onBack = cancel)
    val question = pending
    val undoQuestion = undo
    val body = showing
    if (body != null) {
        ShowCodeRoute(body, app.settings.qrLarge, { app.settings.qrLarge = it }, { showing = null })
    } else if (scanning) {
        ScanCodeRoute(onPayload = { bytes ->
            scanning = false
            enqueue({ prepareQuestion(decodePayload(bytes), "qr") }, ::received)
        }, onFile = { scanning = false; open.launch(arrayOf("*/*")) }, onBack = { scanning = false })
    } else if (question != null) {
        ImportConfirm(question, onCancel = cancel, onConfirm = { scope ->
            if (!busy) {
                journal.beginReplacement()
                run({
                app.exchange.replace(question.incoming, question.local, question.source, System.currentTimeMillis(), scope)
            }, {
                pending = null; message = if (it) R.string.data_result_loaded else R.string.data_result_same
                journal.reload(); onJournalReplaced(); refresh()
            }, { pending = null; message = failure(it); journal.reload(); refresh() })
            }
        })
    } else if (undoQuestion != null) {
        val text = stringResource(if (undoQuestion.copy.scope.habits) { if (undoQuestion.copy.scope.settings) R.string.flow_undoBoth else R.string.flow_undoHabits } else R.string.flow_undoLook) + if (undoQuestion.changed) "\n\n" + stringResource(R.string.data_undoChanged) else ""
        ConfirmScreen(stringResource(R.string.data_undoTitle), emptyList(), text, null,
            stringResource(R.string.data_undoConfirm), undoQuestion.changed, {
                if (!busy) {
                    journal.beginReplacement()
                    run({ app.exchange.undo(undoQuestion.local, undoQuestion.copy, System.currentTimeMillis()) }, {
                    undo = null; message = R.string.data_result_undone
                    journal.reload(); onJournalReplaced(); refresh()
                }, { undo = null; message = failure(it); journal.reload(); refresh() })
                }
            }, cancel)
    } else {
        val parent = { if (panel == "main") onBack() else panel = if (panel == "help-more") "help" else "main" }
        BackHandler(panel != "main") { parent() }
        val title = when(panel) { "export" -> R.string.flow_export; "import" -> R.string.flow_import; "help" -> R.string.flow_helpTitle; "help-more" -> R.string.flow_helpSafetyTitle; else -> R.string.data_title }
        SecondaryLayout(stringResource(title), parent, actions = {
            if (panel == "main") IconButton(onClick = { panel = "help" }) { Icon(painterResource(R.drawable.ic_data_info), stringResource(R.string.flow_helpTitle), Modifier.size(28.dp)) }
        }) {
            val hasHabits = journal.habits?.let { it.isNotEmpty() || journal.archived.isNotEmpty() }
            DataScreen(hasHabits, last, message, busy, panel = panel, onPanel = { panel = it },
                onScan = { message = 0; scanning = true },
                onShow = {
                    message = 0
                    run({ deflate(encodePayload(toPackage(app.exchange.state(), System.currentTimeMillis()))) }, { showing = it })
                },
                onSave = {
                    message = 0
                    run({ packageToFile(toPackage(app.exchange.state(), System.currentTimeMillis())) }, {
                        export = it
                        save.launch(exportFileName(LocalDateTime.now()))
                    }, { message = R.string.data_result_saveFailed })
                },
                onLoad = { message = 0; open.launch(arrayOf("*/*")) },
                onUndo = {
                    message = 0
                    run({ app.exchange.state() to app.exchange.lastImport() }, { (state, copy) ->
                        if (copy != null) undo = UndoQuestion(state, copy)
                    })
                })
        }
    }
}

private fun dateTime(at: Long): String = if (at == 0L) "—" else DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
    .format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

@Composable
internal fun ImportConfirm(question: ImportQuestion, onConfirm: (ImportScope) -> Unit, onCancel: () -> Unit) {
    var habits by remember { mutableStateOf(true) }
    var look by remember { mutableStateOf(question.incoming.settings != null) }
    val scope = ImportScope(habits, look)
    val p = question.incoming
    val local = question.local
    val opened = remember { System.currentTimeMillis() }
    val guard = remember { android.os.SystemClock.uptimeMillis() }
    val selected = p.copy(habitsClock = if(habits) p.habitsClock else PackageClock(0,0), settings = if(look) p.settings else null)
    val ahead = clockAhead(selected, opened)
    val hs = collectionStatus(local.habitsClock, p.habitsClock, ahead)
    val ss = p.settings?.let { collectionStatus(local.settingsClock, it.clock, ahead, appearanceOf(it.values) == appearanceOf(local.settings)) } ?: PackageStatus.Same
    val statuses = listOfNotNull(if(habits) hs else null, if(look) ss else null)
    val same = statuses.isNotEmpty() && statuses.all { it == PackageStatus.Same }
    val first = habits && local.habits.isEmpty()
    val status = statuses.maxOrNull() ?: PackageStatus.Same
    val risk = !first && !same && (ahead || status == PackageStatus.Older || status == PackageStatus.Unknown)
    val title = if(!habits && look) R.string.flow_lookTitle else if(first) R.string.flow_loadTitle else R.string.flow_replaceTitle
    @Composable fun option(checked: Boolean, enabled: Boolean, title: Int, body: Int, change: (Boolean) -> Unit) {
                    Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = change).padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                        CheckboxMMD(checked = checked, onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp)) { TextMMD(stringResource(title)); TextMMD(stringResource(body), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
    SecondaryLayout(stringResource(title), onCancel) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            LazyColumnMMD(Modifier.weight(1f), scrollStep = 3) {
                fun block(content: @Composable () -> Unit) = item { Box(Modifier.padding(bottom = 12.dp)) { content() } }
                block { TextMMD(stringResource(R.string.flow_choose)) }
                block { option(habits, true, R.string.flow_habits, R.string.flow_habitsBody) { habits = it } }
                block { option(look, p.settings != null, R.string.flow_look, R.string.flow_lookBody) { look = it } }
                if(p.settings == null) block { TextMMD(stringResource(R.string.flow_missing)) }
                block { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if(statuses.isEmpty()) TextMMD(stringResource(R.string.flow_none))
                else if(same) TextMMD(stringResource(R.string.flow_same))
                else {
                    if(ahead || !first) TextMMD(stringResource(if(ahead) R.string.flow_clock else when(status) {
                        PackageStatus.Older -> if(habits) R.string.flow_older else R.string.flow_olderLook
                        PackageStatus.Unknown -> R.string.flow_unknown
                        else -> R.string.flow_newer
                    }))
                    if(!first) {
                        TextMMD(stringResource(R.string.flow_incomingDate) + ": " + dateTime(maxOf(if(habits) p.habitsClock.lastEdit else 0, if(look) p.settings?.clock?.lastEdit ?: 0 else 0)), style = MaterialTheme.typography.bodyMedium)
                        TextMMD(stringResource(R.string.flow_localDate) + ": " + dateTime(maxOf(if(habits) local.habitsClock.lastEdit else 0, if(look) local.settingsClock.lastEdit else 0)), style = MaterialTheme.typography.bodyMedium)
                    }
                    TextMMD(stringResource(if(!habits) R.string.flow_lookEffect else if(first) { if(look) R.string.flow_firstBoth else R.string.flow_firstHabits } else { if(look) R.string.flow_effectBoth else R.string.flow_effectHabits }))
                }
                } }
            }
            Spacer(Modifier.height(12.dp))
            val answer = { if(android.os.SystemClock.uptimeMillis() - guard > 700) onConfirm(scope) }
            val label = stringResource(if(first || !habits) R.string.flow_load else R.string.flow_replace)
            if(risk) AppOutlinedButton(label, answer, enabled = !same && statuses.isNotEmpty()) else AppButton(label, answer, enabled = !same && statuses.isNotEmpty())
            Spacer(Modifier.height(12.dp))
            if(risk) AppButton(stringResource(R.string.cancel), onCancel) else AppOutlinedButton(stringResource(R.string.cancel), onCancel)
        }
    }
}

/** Stateless contents; questions use the existing full-screen ConfirmScreen. */
@Composable
fun DataScreen(hasHabits: Boolean?, last: LastImport?, message: Int, busy: Boolean,
    onSave: () -> Unit, onLoad: () -> Unit, onUndo: () -> Unit, onShow: (() -> Unit)? = null, onScan: (() -> Unit)? = null,
    panel: String = "main", onPanel: (String) -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when(panel) {
            "help" -> {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ill_data_exchange), null, Modifier.fillMaxWidth().height(100.dp))
                DataParagraph(R.string.flow_helpDevicesTitle, R.string.flow_helpDevices)
                DataParagraph(R.string.flow_helpTransferTitle, R.string.flow_helpTransfer)
                DataParagraph(R.string.flow_helpPrivacyTitle, R.string.flow_helpPrivacy)
                AppOutlinedButton(stringResource(R.string.flow_helpSafetyTitle), { onPanel("help-more") })
            }
            "help-more" -> { TextMMD(stringResource(R.string.flow_helpSafety)); TextMMD(stringResource(R.string.flow_helpBackup)) }
            "export", "import" -> {
                val incoming = panel == "import"
                TextMMD(stringResource(if(incoming) R.string.flow_importBody else R.string.flow_exportBody))
                DataParagraph(R.string.flow_qrMethod, if(incoming) R.string.flow_qrImportBody else R.string.flow_qrExportBody)
                AppOutlinedButton(stringResource(if(incoming) R.string.data_scan else R.string.data_show), { if(incoming) onScan?.invoke() else onShow?.invoke() }, enabled = !busy && (incoming || hasHabits != false))
                DottedDivider()
                DataParagraph(R.string.flow_fileMethod, if(incoming) R.string.flow_fileImportBody else R.string.flow_fileExportBody)
                AppOutlinedButton(stringResource(if(incoming) R.string.data_load else R.string.data_save), if(incoming) onLoad else onSave, enabled = !busy && (incoming || hasHabits != false))
                if(!incoming && hasHabits == false) TextMMD(stringResource(R.string.data_nothingToSave))
            }
            else -> {
                TextMMD(stringResource(R.string.flow_intro))
                DataDirection(false) { onPanel("export") }
                DottedDivider()
                DataDirection(true) { onPanel("import") }
                DottedDivider()
                if(last != null) {
                    TextMMD(stringResource(R.string.data_lastImport), fontWeight = FontWeight.Bold)
                    TextMMD(stringResource(if(last.source == "qr") R.string.data_source_qr else R.string.data_source_file) + " · " + dateTime(last.at), style = MaterialTheme.typography.bodyMedium)
                    AppOutlinedButton(stringResource(R.string.data_undo), onUndo, enabled = !busy)
                }
            }
        }
        if(message != 0 || busy) TextMMD(stringResource(if(message != 0) message else R.string.data_working_reading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun DataParagraph(title: Int, body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextMMD(stringResource(title), fontWeight = FontWeight.Bold)
        val message = stringResource(body)
        if (body == R.string.flow_helpDevices) {
            val address = "unfurling.life"
            val text = buildAnnotatedString {
                append(message)
                val start = message.indexOf(address)
                if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline), start, start + address.length)
            }
            TextMMD(text, style = MaterialTheme.typography.bodyMedium)
        } else TextMMD(message, style = MaterialTheme.typography.bodyMedium)
    }
}
@Composable
private fun DataDirection(incoming: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick, role = Role.Button, interactionSource = null, indication = null).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(if(incoming) R.drawable.ic_data_import else R.drawable.ic_data_export), null, Modifier.size(28.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TextMMD(stringResource(if(incoming) R.string.flow_import else R.string.flow_export), fontWeight = FontWeight.Bold)
            TextMMD(stringResource(if(incoming) R.string.flow_importShort else R.string.flow_exportShort), style = MaterialTheme.typography.bodyMedium)
        }
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(28.dp))
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun DataPreview() { AppTheme { DataScreen(true, LastImport("file", 1_795_000_000_000, 0, byteArrayOf()), 0, false, {}, {}, {}, onShow = {}, onScan = {}) } }
