package dev.dkarski.unfurling.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import dev.dkarski.unfurling.ui.theme.AppTheme
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.progress_indicator.LinearProgressIndicatorMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.exchange.ExchangeProblem
import dev.dkarski.unfurling.ui.components.AppButton
import dev.dkarski.unfurling.ui.components.AppOutlinedButton
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ScanCodeRoute(onPayload: (ByteArray) -> Unit, onFile: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var cameraFailed by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    val view = LocalView.current
    DisposableEffect(view) {
        val old = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = old }
    }
    val session = remember { ScanSession(SystemClock.elapsedRealtime()) }
    val complete = remember { AtomicBoolean(false) }
    var payload by remember { mutableStateOf<ByteArray?>(null) }
    var progress by remember { mutableStateOf(session.progress(SystemClock.elapsedRealtime())) }
    LaunchedEffect(Unit) {
        while (true) {
            progress = withContext(Dispatchers.Default) { session.progress(SystemClock.elapsedRealtime()) }
            delay(500)
        }
    }
    LaunchedEffect(payload) {
        payload?.let { delay(700); onPayload(it) }
    }
    ScanCodeScreen(!granted || cameraFailed, payload != null, progress, onFile, onBack) {
        CameraPreview(Modifier.fillMaxSize(), onFrame = { reading ->
            if (!complete.get()) {
                val ready = session.accept(reading, SystemClock.elapsedRealtime())
                val snapshot = session.progress(SystemClock.elapsedRealtime())
                context.mainExecutor.execute {
                    progress = snapshot
                    if (ready != null && complete.compareAndSet(false, true)) payload = ready
                }
            }
        }, onFailure = { cameraFailed = true })
    }
}

@Composable
fun ScanCodeScreen(unavailable: Boolean, complete: Boolean, progress: ScanProgress,
    onFile: () -> Unit, onBack: () -> Unit, preview: @Composable () -> Unit) {
    SecondaryLayout(stringResource(R.string.data_scan), onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            if (unavailable) {
                TextMMD(stringResource(R.string.data_noCamera), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.weight(1f))
                AppOutlinedButton(stringResource(R.string.data_load), onFile)
                Spacer(Modifier.height(12.dp))
                AppButton(stringResource(R.string.data_cancelScan), onBack)
                return@Column
            }
            if (!complete) {
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { preview() }
            } else Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(12.dp))
            val reading = !unavailable && (complete || progress.read > 0)
            val percent = if (complete) 100 else progress.percent
            Row(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextMMD(stringResource(when {
                    unavailable -> R.string.data_noCamera
                    complete -> R.string.data_readAll
                    reading -> R.string.data_reading
                    else -> R.string.data_looking
                }), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (reading) TextMMD(stringResource(R.string.data_percent, percent),
                    style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(8.dp))
            // MMD uses a direct Canvas value, with no animation; only new parts change the percentage.
            Box(Modifier.fillMaxWidth().height(8.dp)) {
                if (reading) LinearProgressIndicatorMMD(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxSize().semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    borderColor = MaterialTheme.colorScheme.onSurface,
                    strokeCap = StrokeCap.Butt,
                )
            }
            Spacer(Modifier.height(12.dp))
            val hint = when {
                unavailable || complete -> ""
                progress.problem != null -> stringResource(when (progress.problem) {
                    ExchangeProblem.Foreign -> R.string.data_result_foreign
                    ExchangeProblem.Newer -> R.string.data_result_newer
                    else -> R.string.data_result_corrupt
                })
                progress.hint == ScanHint.Stalled -> stringResource(R.string.data_stalled)
                progress.hint == ScanHint.Unreadable -> stringResource(R.string.data_unreadable)
                progress.hint == ScanHint.NoCode -> stringResource(R.string.data_noCode)
                !reading -> stringResource(R.string.data_lookingHint)
                else -> ""
            }
            TextMMD(hint, Modifier.fillMaxWidth().height(72.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            AppButton(stringResource(R.string.data_cancelScan), onBack)
        }
    }
}

@Preview(widthDp = 360, heightDp = 565, showBackground = true)
@Composable
private fun ScanDeniedPreview() {
    AppTheme { ScanCodeScreen(true, false, ScanProgress(0, 0, ScanHint.Looking, null), {}, {}) {} }
}
