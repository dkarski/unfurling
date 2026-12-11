package dev.dkarski.unfurling.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import dev.dkarski.unfurling.AppConfig
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.AppLanguages
import dev.dkarski.unfurling.data.Habit
import dev.dkarski.unfurling.data.Journal
import dev.dkarski.unfurling.data.PrintSettings
import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.print.SheetPrint
import dev.dkarski.unfurling.print.SheetWords
import dev.dkarski.unfurling.print.buildSheet
import java.time.format.TextStyle
import dev.dkarski.unfurling.data.monday
import dev.dkarski.unfurling.data.shownDate
import dev.dkarski.unfurling.ui.details.HabitDetailsScreen
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import dev.dkarski.unfurling.ui.style.AppStyle
import java.time.LocalDate

enum class Screen { Week, Menu, Manage, Reorder, Archived, HabitForm, IconPicker, ConfirmArchive, ConfirmDelete, Settings, Data, Appearance, Language, About, AboutPrivacy, AboutTerms, AboutLicenses, TipJar, Calendar, Details, Print }

/** Ordinary mobile returns go through Menu; forms and confirmations keep their entry context. */
internal fun Screen.parent(formParent: Screen, removeParent: Screen): Screen? = when (this) {
    Screen.Week -> null
    Screen.Menu, Screen.Calendar, Screen.Details -> Screen.Week
    Screen.Manage -> Screen.Menu
    Screen.Reorder -> Screen.Manage
    Screen.HabitForm -> formParent
    Screen.IconPicker -> Screen.HabitForm
    Screen.ConfirmArchive -> removeParent
    Screen.ConfirmDelete -> Screen.Archived
    Screen.Archived, Screen.Settings, Screen.Print -> Screen.Menu
    Screen.Data, Screen.Appearance, Screen.Language, Screen.About, Screen.TipJar -> Screen.Settings
    Screen.AboutPrivacy, Screen.AboutTerms, Screen.AboutLicenses -> Screen.About
}

/** Navigation and shared state. */
@Composable
fun App(
    journal: Journal,
    style: AppStyle,
    onStyleChange: (AppStyle) -> Unit,
    onJournalReplaced: () -> Unit,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    view: JournalView,
    onViewChange: (JournalView) -> Unit,
    languageTag: String?,
    onLanguageChange: (String?) -> Unit,
    vibration: Boolean,
    onVibrationChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activeLanguage = AppLanguages.find(LocalConfiguration.current.locales[0].language)
        ?: AppLanguages.find(languageTag) ?: AppLanguages.system.first()
    val androidView = LocalView.current
    var screen by rememberSaveable { mutableStateOf(Screen.Week) }
    var formHabitId by rememberSaveable { mutableStateOf<String?>(null) }
    var formParent by rememberSaveable { mutableStateOf(Screen.Manage) }
    val screenStates = rememberSaveableStateHolder()
    // Management and the archive: the selected habits, null outside the mode of selecting.
    var selected by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    // What is being archived or deleted, and where archiving was started.
    var removeIds by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var removeParent by rememberSaveable { mutableStateOf(Screen.Manage) }
    val back: () -> Unit = {
        if ((screen == Screen.Manage || screen == Screen.Archived) && selected != null) selected = null
        else screen.parent(formParent, removeParent)?.let { screen = it }
    }
    val select = { habit: Habit? ->
        if (selected == null && habit != null && vibration) androidView.vibrate(Haptic.Step)
        val now = selected.orEmpty()
        selected = ArrayList(if (habit == null) now else if (habit.id in now) now - habit.id else now + habit.id)
    }
    val selectAll = { habits: List<Habit> -> selected = ArrayList(if (selected?.size == habits.size) emptyList() else habits.map { it.id }) }
    val confirmArchive = { ids: List<String>, from: Screen ->
        removeIds = ArrayList(ids)
        removeParent = from
        screen = Screen.ConfirmArchive
    }
    // Emptied: the task is done, so back to the main screen. The empty archive shows only when entered from the menu.
    val leaveArchive = {
        selected = null
        screen = if (journal.archived.isEmpty()) Screen.Week else Screen.Archived
    }
    BackHandler(enabled = screen != Screen.Week, onBack = back)
    // The unsaved icon and name, shared by the form and the icon picker.
    var formIcon by rememberSaveable { mutableStateOf<String?>(null) }
    var formName by rememberSaveable { mutableStateOf("") }
    val openForm = { habitId: String?, parent: Screen ->
        screenStates.removeState(Screen.HabitForm.name) // no leftover draft
        formHabitId = habitId
        formIcon = journal.habits.orEmpty().find { it.id == habitId }?.icon
        formParent = parent
        screen = Screen.HabitForm
    }

    val today = journal.today
    var dateToday by rememberSaveable { mutableLongStateOf(today.toEpochDay()) } // the day for which [date] was chosen
    var date by rememberSaveable { mutableLongStateOf(today.toEpochDay()) } // the shown day; the week view shows its week
    // Print starts from the defaults on every visit (owner 27.11); it lives only while the app is open.
    var printSettings by remember { mutableStateOf(PrintSettings.initial(today)) }
    if (dateToday != today.toEpochDay()) {
        date = shownDate(LocalDate.ofEpochDay(date), LocalDate.ofEpochDay(dateToday), today, wholeWeek = view == JournalView.Week).toEpochDay()
        dateToday = today.toEpochDay()
    }
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    // A page opened anew starts at the current month, not where it was last left.
    val openDetails = { habit: Habit -> screenStates.removeState(Screen.Details.name); detailsId = habit.id; screen = Screen.Details }
    val about = remember(context) {
        AboutInfo(
            context.getString(R.string.app_name),
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
            AppConfig.DEVELOPER_NAME,
        )
    }
    var emailAvailable by remember { mutableStateOf(hasEmailApp(context)) }
    var contactCopied by rememberSaveable { mutableStateOf(false) }
    val contact = if (AppConfig.DEVELOPER_EMAIL.isBlank()) null else ContactState(AppConfig.DEVELOPER_EMAIL, emailAvailable, contactCopied)
    val supportEnabled = isSupportUrl(AppConfig.SUPPORT_URL)
    val message = when {
        journal.loadFailed -> stringResource(R.string.load_failed)
        journal.saveFailed -> stringResource(R.string.save_failed)
        else -> null
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        screenStates.SaveableStateProvider(screen.name) {
            when (screen) {
                Screen.Week -> JournalScreen(
                    habits = journal.habits,
                    view = view,
                    date = LocalDate.ofEpochDay(date),
                    today = today,
                    isDone = journal::isDone,
                    onToggle = { habit, day -> if (journal.toggle(habit, day) && vibration) androidView.vibrate(Haptic.Tap) },
                    onDate = { date = it.toEpochDay() },
                    onCalendar = { screenStates.removeState(Screen.Calendar.name); screen = Screen.Calendar },
                    onHabit = openDetails,
                    onAddFirst = { openForm(null, Screen.Week) },
                    onMenu = { screen = Screen.Menu },
                    firstHabit = journal.firstUse.state == "new",
                    showTip = journal.firstUse.state == "pending",
                    onDismissTip = { journal.firstUse.dismiss() },
                    message = message,
                    style = style,
                )
                Screen.Calendar -> CalendarScreen(LocalDate.ofEpochDay(date), today, onPick = { date = it.toEpochDay(); screen = Screen.Week }, back)
                Screen.Details -> {
                    val habit = journal.habits?.find { it.id == detailsId }
                    if (habit != null) HabitDetailsScreen(
                        habit, today, isDone = { journal.isDone(habit.id, it) },
                        onToggle = { day -> if (journal.toggle(habit.id, day) && vibration) androidView.vibrate(Haptic.Tap) },
                        onEdit = { openForm(habit.id, Screen.Details) }, onBack = back, style = style,
                    )
                    // Archived or deleted meanwhile: nothing to show.
                    else if (journal.habits != null) LaunchedEffect(Unit) { screen = Screen.Week }
                }
                Screen.Menu -> MenuScreen(
                    view, onView = { onViewChange(it); screen = Screen.Week },
                    onManage = { screen = Screen.Manage },
                    onArchived = { screen = Screen.Archived },
                    onPrint = { printSettings = PrintSettings.initial(today); screen = Screen.Print },
                    onSettings = { screen = Screen.Settings }, back,
                )
                Screen.Print -> PrintScreen(
                    printSettings, today, journal.habits.orEmpty().size,
                    onChange = { printSettings = it },
                    onPrint = {
                        val habits = journal.habits.orEmpty()
                        val locale = context.resources.configuration.locales[0]
                        val words = SheetWords(
                            periodTitle = { kind, start -> periodLabel(kind, start, locale) },
                            blankTitle = { context.getString(when (it) { PrintKind.Month -> R.string.print_blank_month; PrintKind.Week -> R.string.print_blank_week; PrintKind.Day -> R.string.print_blank_day }) },
                            weekday = { it.getDisplayName(TextStyle.SHORT, locale) },
                        )
                        val pages = buildSheet(printSettings, habits.map { it.name }, { i, day -> journal.isDone(habits[i].id, day) }, words)
                        SheetPrint.start(context, (context as? dev.dkarski.unfurling.MainActivity)?.printManager(), context.getString(R.string.print_job_name), pages)
                    },
                    onBack = back,
                )
                Screen.Manage -> ManageScreen(
                    journal.habits.orEmpty(), selected,
                    onEdit = { openForm(it.id, Screen.Manage) },
                    onSelect = select, onSelectAll = { selectAll(journal.habits.orEmpty()) },
                    onReorder = { screen = Screen.Reorder },
                    onArchive = { selected?.let { confirmArchive(it, Screen.Manage) } },
                    onAdd = { openForm(null, Screen.Manage) }, back, message,
                )
                Screen.Reorder -> ReorderScreen(journal.habits.orEmpty(), journal::move, back, message)
                Screen.ConfirmArchive -> ArchiveConfirm(
                    journal.habits.orEmpty().filter { it.id in removeIds },
                    onArchive = {
                        journal.setArchived(removeIds, true)
                        selected = null
                        // Nothing left to manage: the main screen offers to add a habit as well. From the habit's page: the journal.
                        screen = if (journal.habits.orEmpty().isEmpty() || formParent == Screen.Details) Screen.Week else Screen.Manage
                    },
                    onCancel = back,
                )
                Screen.ConfirmDelete -> {
                    val targets = journal.archived.filter { it.id in removeIds }
                    DeleteConfirm(
                        targets, wholeArchive = targets.size > 1 && targets.size == journal.archived.size,
                        onDelete = { journal.delete(removeIds); leaveArchive() }, onCancel = back,
                    )
                }
                Screen.Archived -> ArchivedScreen(
                    journal.archived, selected, onSelect = select,
                    onSelectAll = { selectAll(journal.archived) },
                    onRestore = { journal.setArchived(selected.orEmpty(), false); leaveArchive() },
                    onDelete = { removeIds = ArrayList(selected.orEmpty()); screen = Screen.ConfirmDelete },
                    back, message,
                )
                Screen.HabitForm -> {
                    val habitId = formHabitId
                    val habit = journal.habits?.find { it.id == habitId }
                    // After the process was killed the habits load first: the form must not start with an empty name.
                    if (habitId == null || habit != null) HabitFormScreen(
                        habit?.name, formIcon,
                        onMoreIcons = { formName = it; screen = Screen.IconPicker },
                        onSave = { name -> if (if (habitId == null) journal.add(name, formIcon) else journal.edit(habitId, name, formIcon)) back() },
                        onArchive = { habitId?.let { confirmArchive(listOf(it), Screen.HabitForm) } },
                        onBack = back,
                    )
                }
                Screen.IconPicker -> IconPickerScreen(formName, formIcon, onPick = { formIcon = it; back() }, back)
                Screen.Settings -> SecondaryLayout(stringResource(R.string.settings_title), back) { padding ->
                    SettingsScreen(
                        vibration = vibration,
                        onVibrationChange = onVibrationChange,
                        languageName = activeLanguage.nativeName,
                        onLanguage = { screen = Screen.Language },
                        onAbout = { contactCopied = false; screen = Screen.About },
                        onTipJar = if (supportEnabled) { { screen = Screen.TipJar } } else null,
                        contentPadding = padding,
                        onAppearance = { screen = Screen.Appearance },
                        onData = { screen = Screen.Data },
                    )
                }
                Screen.Data -> DataRoute(journal, onJournalReplaced, back)
                Screen.Appearance -> AppearanceScreen(journal.habits.orEmpty(), today, style, onStyleChange, dark, view, onDarkChange, back)
                Screen.Language -> LanguageScreen(activeLanguage.tag, onSelect = { tag ->
                    screen = Screen.Settings
                    onLanguageChange(tag)
                }, onBack = back)
                Screen.About -> SecondaryLayout(stringResource(R.string.about_title), back) { padding ->
                    AboutScreen(
                        about = about,
                        contact = contact,
                        onContact = { if (!openContactEmail(context, AppConfig.CONTACT_SUBJECT)) emailAvailable = false },
                        onCopyEmail = { copyDeveloperEmail(context); contactCopied = true },
                        onPage = { screen = when (it) { AboutPage.Privacy -> Screen.AboutPrivacy; AboutPage.Terms -> Screen.AboutTerms; AboutPage.Licenses -> Screen.AboutLicenses } },
                        contentPadding = padding,
                    )
                }
                Screen.AboutPrivacy, Screen.AboutTerms, Screen.AboutLicenses -> {
                    val page = when (screen) { Screen.AboutPrivacy -> AboutPage.Privacy; Screen.AboutTerms -> AboutPage.Terms; else -> AboutPage.Licenses }
                    AboutPageScreen(page, about, contact, onBack = back)
                }
                Screen.TipJar -> SecondaryLayout(stringResource(R.string.about_tip_jar), back) { padding ->
                    TipJarScreen(AppConfig.SUPPORT_URL, padding)
                }
            }
        }
    }
}
