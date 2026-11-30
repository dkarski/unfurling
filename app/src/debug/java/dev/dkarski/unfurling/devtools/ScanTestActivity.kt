package dev.dkarski.unfurling.devtools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import dev.dkarski.unfurling.data.exchange.*
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.appearanceOf
import dev.dkarski.unfurling.data.exchange.packageFromFile
import dev.dkarski.unfurling.data.exchange.packageToParts
import dev.dkarski.unfurling.ui.*
import dev.dkarski.unfurling.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Debug-only, synthetic scanner rendering on .test. No camera, permission request, journal writes or import callback. */
class ScanTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(packageName == "dev.dkarski.unfurling.test")
        val initial = intent.getIntExtra("read", 0).coerceIn(0, 19)
        val total = intent.getIntExtra("total", 19).coerceIn(1, 255)
        val stalled = intent.getBooleanExtra("stalled", false)
        val automatic = intent.getBooleanExtra("automatic", false)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val localized = intent.getStringExtra("locale")?.let { tag ->
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag(tag))
            createConfigurationContext(android.content.res.Configuration(resources.configuration).apply {
                setLocale(java.util.Locale.forLanguageTag(tag))
            })
        } ?: this
        setContent {
            CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides localized.resources.configuration) {
            AppTheme {
                if (intent.hasExtra("question")) {
                    val scenario = intent.getStringExtra("question") ?: "older"
                    val now = System.currentTimeMillis()
                    val at = now - 3_600_000
                    val habit = Habit("00000000-0000-0000-0000-000000000001", "Rest", "walk", 0, false, 1, at)
                    val local = JournalState(if(scenario == "first") emptyList() else listOf(habit), emptySet(), mapOf("mark" to "Fill", "scale" to "M", "layout" to "Boxes"), CollectionClock(at, 1), CollectionClock(at, 1))
                    val incomingAt = when(scenario) { "older" -> at - 3_600_000; "clock" -> now + 86_400_000; "same" -> at; else -> at + 1_800_000 }
                    val incoming = toPackage(local.copy(habits = listOf(habit)), now).copy(
                        habitsClock = PackageClock(incomingAt, if(scenario == "newer") at else 1),
                        settings = PackageSettings(PackageClock(incomingAt, if(scenario == "newer") at else 1), if(scenario == "same") local.settings else mapOf("mark" to "Chain", "scale" to "L", "layout" to "Grid")))
                    val decision = decide(incoming, local.habitsClock, local.settingsClock, local.habits.isNotEmpty(), appearanceOf(incoming.settings!!.values) == appearanceOf(local.settings), now)
                    ImportConfirm(ImportQuestion(incoming, local, decision, "file"), {}, { finish() })
                } else if (intent.getBooleanExtra("help", false)) {
                    dev.dkarski.unfurling.ui.components.SecondaryLayout(localized.getString(dev.dkarski.unfurling.R.string.flow_helpTitle), { finish() }) {
                        DataScreen(true, null, 0, false, {}, {}, {}, panel = "help")
                    }
                } else if (intent.getBooleanExtra("show", false)) {
                    var rows by remember { mutableStateOf<List<String>>(emptyList()) }
                    val large = intent.getBooleanExtra("large", false)
                    LaunchedEffect(Unit) {
                        rows = withContext(Dispatchers.IO) {
                            val p = packageFromFile(File(filesDir, "scan-fixture.unfurling").readBytes())
                            val capacity = if (large) dev.dkarski.unfurling.data.exchange.QR_CAPACITY_LARGE else dev.dkarski.unfurling.data.exchange.QR_CAPACITY
                            exchangeQrRows(packageToParts(p, capacity).first(), large)
                        }
                    }
                    dev.dkarski.unfurling.ui.components.SecondaryLayout(localized.getString(dev.dkarski.unfurling.R.string.data_show), { finish() }) {
                        ShowCodeScreen(rows, large, false, {}, { finish() }, canSimplify = true)
                    }
                } else {
                var progress by remember { mutableStateOf(ScanProgress(initial, total,
                    if (stalled) ScanHint.Stalled else ScanHint.Looking, null)) }
                var complete by remember { mutableStateOf(initial == total) }
                LaunchedEffect(Unit) {
                    if (automatic) {
                        val parts = withContext(Dispatchers.IO) {
                            packageToParts(packageFromFile(File(filesDir, "scan-fixture.unfurling").readBytes()))
                        }
                        val session = ScanSession(0)
                        parts.forEachIndexed { index, bytes ->
                            delay(2000)
                            val ready = withContext(Dispatchers.Default) { session.accept(QrReading(bytes, true), (index + 1) * 2000L) }
                            progress = session.progress((index + 1) * 2000L)
                            complete = ready != null
                        }
                    }
                }
                ScanCodeScreen(intent.getBooleanExtra("unavailable", false), complete, progress, { finish() }, { finish() }) {
                    val ink = MaterialTheme.colorScheme.onSurface
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(ink, style = Stroke(2f))
                        drawCircle(ink, size.minDimension / 8, Offset(size.width / 4, size.height / 3), style = Stroke(3f))
                        drawRect(ink, Offset(size.width * 0.6f, size.height * 0.55f), Size(size.width / 5, size.height / 5))
                    }
                }
                }
            }
            }
        }
    }
}
