package dev.dkarski.unfurling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import dev.dkarski.unfurling.data.AppLocale
import dev.dkarski.unfurling.ui.App
import dev.dkarski.unfurling.ui.theme.AppTheme
import dev.dkarski.unfurling.ui.theme.appColors

class MainActivity : ComponentActivity() {
    private val journal get() = (application as HabitsApp).journal

    private val handler = Handler(Looper.getMainLooper())

    /** The first second of the next day, while the app is on the screen (the broadcasts below can be late or missing). */
    private val midnight = object : Runnable {
        override fun run() {
            journal.refreshToday()
            arm()
        }
    }

    private fun arm() {
        handler.removeCallbacks(midnight)
        handler.postDelayed(midnight, journal.millisToNextDay())
    }

    /** A change of the date, the clock or the time zone, and the screen coming back on (a sleeping phone misses midnight). */
    private val dayChange = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            journal.refreshToday()
            arm()
        }
    }

    override fun onStart() {
        super.onStart()
        journal.refreshToday()
        arm()
        registerReceiver(
            dayChange,
            IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
            },
        )
    }

    override fun onStop() {
        handler.removeCallbacks(midnight)
        unregisterReceiver(dayChange)
        super.onStop()
    }

    /** Applies the app language chosen in Settings (or keeps the system language). */
    override fun attachBaseContext(newBase: Context) {
        systemContext = newBase
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    /**
     * The context the system gave this activity, before the language wrapper: its services know the activity. The wrapped
     * one does not, and PrintManager then refuses to print ("Can print only from an activity").
     */
    private var systemContext: Context? = null

    fun printManager(): android.print.PrintManager? = systemContext?.getSystemService(android.print.PrintManager::class.java)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settingsStore = (application as HabitsApp).settings
        val journal = journal
        applySystemBars(settingsStore.dark)

        setContent {
            var vibration by remember { mutableStateOf(settingsStore.vibration) }
            var dark by remember { mutableStateOf(settingsStore.dark) }
            var style by remember { mutableStateOf(settingsStore.style) }
            var view by remember { mutableStateOf(settingsStore.view) }
            var appearanceReady by remember { mutableStateOf(false) }
            var appearanceFailed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { settingsStore.initialize() } }
                result.onSuccess { style = settingsStore.style; appearanceReady = true }.onFailure { appearanceFailed = true }
            }
            LaunchedEffect(dark) { applySystemBars(dark) }
            AppTheme(dark) {
                if (!appearanceReady) {
                    com.mudita.mmd.components.text.TextMMD(androidx.compose.ui.res.stringResource(if (appearanceFailed) dev.dkarski.unfurling.R.string.data_result_failed else dev.dkarski.unfurling.R.string.data_working_preparing))
                    return@AppTheme
                }
                App(
                    journal = journal,
                    style = style,
                    onStyleChange = { new ->
                        journal.changeStyle(settingsStore, new) { style = settingsStore.style }
                    },
                    onJournalReplaced = { style = settingsStore.style },
                    view = view,
                    onViewChange = { new ->
                        view = new
                        settingsStore.view = new
                    },
                    dark = dark,
                    onDarkChange = { on ->
                        dark = on
                        settingsStore.dark = on
                    },
                    languageTag = settingsStore.languageTag,
                    vibration = vibration,
                    onVibrationChange = { on ->
                        vibration = on
                        settingsStore.vibration = on
                    },
                    onLanguageChange = { tag ->
                        if (tag != settingsStore.languageTag) {
                            settingsStore.languageTag = tag
                            // Rebuild resources while rememberSaveable restores navigation.
                            recreate()
                        }
                    },
                )
            }
        }
    }

    /** Window background and system bars in the app's colours. */
    @Suppress("DEPRECATION") // statusBarColor/navigationBarColor are still the API on Android 12 (Kompakt).
    private fun applySystemBars(dark: Boolean) {
        val color = appColors(dark).background.toArgb()
        window.setBackgroundDrawable(ColorDrawable(color))
        window.statusBarColor = color
        window.navigationBarColor = color
        val lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        // window.insetsController is null-unsafe before the decor view exists (NPE on Android 12);
        // decorView creates it on first access.
        window.decorView.windowInsetsController?.setSystemBarsAppearance(if (dark) 0 else lightBars, lightBars)
        splashScreen.setSplashScreenTheme(if (dark) R.style.Theme_KompaktApp_Dark else R.style.Theme_KompaktApp) // remembered by the system
    }
}
