package dev.dkarski.unfurling.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.exchange.QR_CAPACITY
import dev.dkarski.unfurling.data.exchange.QR_CAPACITY_LARGE
import dev.dkarski.unfurling.data.exchange.toParts
import dev.dkarski.unfurling.ui.components.AppButton
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** E Ink: a deliberate change every two seconds, no transitions, no progress animation or numbering. */
const val QR_FRAME_MS = 2000L

@Composable
fun ShowCodeRoute(body: ByteArray, initialLarge: Boolean, onLarge: (Boolean) -> Unit, onBack: () -> Unit) {
    val canSimplify = remember(body) {
        val standard = toParts(body, QR_CAPACITY); val simple = toParts(body, QR_CAPACITY_LARGE)
        standard.size != simple.size || standard.indices.any { !standard[it].contentEquals(simple[it]) }
    }
    var large by remember { mutableStateOf(initialLarge && canSimplify) }
    var rows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var active by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val view = LocalView.current
    DisposableEffect(view, lifecycle) {
        val keptAwake = view.keepScreenOn
        view.keepScreenOn = true
        val observer = LifecycleEventObserver { _, _ -> active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { view.keepScreenOn = keptAwake; lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(body, large) {
        rows = emptyList()
        failed = false
        index = 0
        runCatching {
            withContext(Dispatchers.Default) {
                toParts(body, if (large) QR_CAPACITY_LARGE else QR_CAPACITY).map { exchangeQrRows(it, large) }
            }
        }.onSuccess { rows = it }.onFailure { failed = true }
    }
    LaunchedEffect(rows, active) {
        if (active && rows.size > 1) while (true) {
            delay(QR_FRAME_MS)
            index = (index + 1) % rows.size
        }
    }
    SecondaryLayout(stringResource(R.string.data_show), onBack) {
        ShowCodeScreen(rows.getOrNull(index).orEmpty(), large, failed,
            onResize = { large = !large; onLarge(large) }, onDone = onBack, canSimplify = canSimplify)
    }
}

@Composable
fun ShowCodeScreen(rows: List<String>, large: Boolean, failed: Boolean, onResize: () -> Unit, onDone: () -> Unit, canSimplify: Boolean = true) {
    val label = stringResource(R.string.data_show)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        TextMMD(stringResource(R.string.data_showHint), style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (rows.isNotEmpty()) QrCode(rows, Modifier.fillMaxSize().semantics { contentDescription = label })
            else TextMMD(stringResource(if (failed) R.string.data_result_saveFailed else R.string.data_working_preparing), style = MaterialTheme.typography.bodyMedium)
        }
        if(canSimplify) {
            TextMMD(stringResource(if(large) R.string.flow_qrSimplified else R.string.flow_qrHint) + " " + stringResource(R.string.flow_qrSlower), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
        if(canSimplify) AppOutlinedButton(stringResource(if (large) R.string.data_normalCode else R.string.data_largerCode), onResize)
        Spacer(Modifier.height(12.dp))
        AppButton(stringResource(R.string.data_done), onDone)
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun ShowCodePreview() { AppTheme { ShowCodeScreen(emptyList(), false, false, {}, {}) } }
