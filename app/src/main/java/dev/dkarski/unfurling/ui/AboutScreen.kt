package dev.dkarski.unfurling.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import dev.dkarski.unfurling.ui.components.SecondaryLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.lazy.LazyColumnMMD
import com.mudita.mmd.components.text.TextMMD
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.ui.components.Illustration
import dev.dkarski.unfurling.ui.components.Scene
import dev.dkarski.unfurling.ui.components.DottedDivider
import dev.dkarski.unfurling.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Static facts shown at the top of About & Support. */
data class AboutInfo(val appName: String, val version: String, val developer: String)

/** Contact under "Made by". [canOpenEmailApp] decides what a tap does: open the e-mail app, or copy. */
data class ContactState(val email: String, val canOpenEmailApp: Boolean, val copied: Boolean)

/** An open source part shown in Open source licenses. */
private data class OpenSourcePart(val name: String, val license: String, val copyright: String)

private val OPEN_SOURCE_PARTS = listOf(
    OpenSourcePart("Jetpack Compose, AndroidX", "Apache 2.0", "© The Android Open Source Project"),
    OpenSourcePart("Kotlin, kotlinx.coroutines", "Apache 2.0", "© JetBrains s.r.o."),
    OpenSourcePart("Mudita Mindful Design (MMD)", "Apache 2.0", "© Mudita Sp. z o.o."),
    OpenSourcePart("CameraX", "Apache 2.0", "© The Android Open Source Project"),
    OpenSourcePart("libyuv (CameraX)", "BSD 3-Clause", "© The LibYuv Project Authors"),
    OpenSourcePart("ZXing Core", "Apache 2.0", "© ZXing authors"),
    OpenSourcePart("Boxicons", "MIT", "© Aniket Suvarna"),
    OpenSourcePart("Lato", "SIL Open Font License 1.1", "© Łukasz Dziedzic"),
)

/** The pages About links to; each is its own screen, so About itself never scrolls. */
enum class AboutPage { Privacy, Terms, Licenses }

@Composable
fun AboutScreen(
    about: AboutInfo,
    contact: ContactState?,
    onContact: () -> Unit,
    onCopyEmail: () -> Unit,
    onPage: (AboutPage) -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    // One screen without scrolling (MMD shows a scroll bar for anything longer): who made it, then a row per page.
    Column(Modifier.fillMaxSize().padding(contentPadding)) {
        Box(Modifier.padding(horizontal = 16.dp)) { Header(about, contact, onCopy = onCopyEmail, onWrite = onContact) }
        // From a curled frond to an open leaf: what the name says, under who made the app (instead of the app icon, which the
        // launcher already shows; chosen 26.11.2026).
        // It takes the space the rows leave (smaller when an e-mail link is shown), so the rows always stay on the screen.
        Illustration(Scene.About, Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 16.dp, vertical = 8.dp))
        Column(Modifier.padding(start = 16.dp)) {
            AboutPage.entries.forEach { page ->
                DottedDivider()
                SettingsRow(stringResource(page.title), onClick = { onPage(page) })
            }
            DottedDivider()
        }
    }
}

val AboutPage.title: Int
    get() = when (this) {
        AboutPage.Privacy -> R.string.about_privacy
        AboutPage.Terms -> R.string.about_terms
        AboutPage.Licenses -> R.string.about_licenses
    }

/** One page of About. A list, so a long one (licences) scrolls with the MMD scroll bar; the short ones fit. */
@Composable
fun AboutPageScreen(page: AboutPage, about: AboutInfo, contact: ContactState?, contentPadding: PaddingValues = PaddingValues(), onBack: () -> Unit = {}) {
    var document by rememberSaveable { mutableStateOf<String?>(null) }
    // Held above the document switch, so closing a licence text returns to the same place in the list.
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val runtimeTitle = stringResource(R.string.runtime_libraries)
    val licenseTexts = listOf(Triple(stringResource(R.string.license_text, runtimeTitle), runtimeTitle, R.raw.license_runtime)) +
        Licenses.map { (name, raw) -> Triple(stringResource(R.string.license_text, name), name, raw) }
    val selected = licenseTexts.find { it.second == document }
    if (selected != null) {
        var paragraphs by remember(selected.third) { mutableStateOf<List<String>>(emptyList()) }
        LaunchedEffect(selected.third) { paragraphs = readRaw(context, selected.third).split(Regex("\\n\\s*\\n")) }
        BackHandler { document = null }
        SecondaryLayout(selected.second, { document = null }) {
            LazyColumnMMD(Modifier.fillMaxSize(), scrollStep = 3) {
                paragraphs.forEach { paragraph -> item {
                    TextMMD(paragraph, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                } }
            }
        }
        return
    }
    SecondaryLayout(stringResource(page.title), onBack) {
    LazyColumnMMD(Modifier.fillMaxSize().padding(contentPadding), state = listState, scrollStep = 3) {
        fun text(content: @Composable () -> Unit) = item { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { content() } }
        when (page) {
            AboutPage.Privacy -> {
                text { Paragraph(R.string.privacy_offline_title, stringResource(R.string.privacy_offline, about.appName)) }
                text { Paragraph(R.string.privacy_data_title, stringResource(R.string.privacy_data)) }
                text { Paragraph(R.string.privacy_permissions_title, stringResource(R.string.privacy_permissions)) }
                text { Paragraph(R.string.privacy_links_title, stringResource(R.string.privacy_links)) }
            }
            AboutPage.Terms -> {
                text { Paragraph(R.string.terms_free_title, stringResource(R.string.terms_free, about.appName)) }
                if (about.developer.isNotBlank() && contact != null) {
                    text { Paragraph(R.string.terms_liability_title, stringResource(R.string.terms_liability, about.developer, contact.email)) }
                }
                text { Paragraph(R.string.about_legal, stringResource(R.string.legal_notes, about.appName)) }
            }
            AboutPage.Licenses -> {
                text { TextMMD(stringResource(R.string.licenses_intro, about.appName), style = MaterialTheme.typography.bodySmall) }
                OPEN_SOURCE_PARTS.forEach { part ->
                    text {
                        Column {
                            TextMMD(part.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextMMD("${part.license} · ${part.copyright}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                licenseTexts.forEach { (title, name, _) ->
                    // SettingsRow pads only its end; the start comes from the list, as on Settings and About.
                    item { Column(Modifier.padding(start = 16.dp)) { DottedDivider(); SettingsRow(title, onClick = { document = name }) } }
                }
                item { DottedDivider(Modifier.padding(start = 16.dp)) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
    }
}

private val Licenses = listOf(
    "Apache 2.0" to R.raw.license_apache_2_0, "MIT (Boxicons)" to R.raw.license_mit_boxicons, "SIL OFL 1.1" to R.raw.license_ofl_1_1,
)

/**
 * Name and version, then "Made by", the author and the contact address.
 * Tapping the address always copies exactly the address (no label, no whitespace); the address then reads a bold
 * "Email copied" for [COPIED_MESSAGE_MILLIS]. When an e-mail app exists, a separate "Tap to write an email" link
 * opens it, so copying never disappears.
 */
/** How long the copied address reads "Email copied" before showing the address again. */
private const val COPIED_MESSAGE_MILLIS = 3_000L

@Composable
private fun Header(about: AboutInfo, contact: ContactState?, onCopy: () -> Unit, onWrite: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TextMMD(about.appName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        TextMMD(stringResource(R.string.about_version, about.version), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        if (about.developer.isNotBlank()) {
            TextMMD(stringResource(R.string.about_made_by), style = MaterialTheme.typography.bodyMedium)
            TextMMD(about.developer, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (contact != null) {
            // No status line under the address (it made About scroll on entry): after a tap the address itself reads
            // "Email copied" for a moment, in the same place, so nothing below moves.
            var justCopied by remember { mutableStateOf(false) }
            LaunchedEffect(justCopied) {
                if (justCopied) {
                    delay(COPIED_MESSAGE_MILLIS)
                    justCopied = false
                }
            }
            Box(
                modifier = Modifier
                    .clickable(onClick = { onCopy(); justCopied = true }, role = Role.Button, interactionSource = null, indication = null)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (justCopied) {
                    TextMMD(stringResource(R.string.coming_soon_copied), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                } else {
                    TextMMD(contact.email, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (contact.canOpenEmailApp) {
                TextMMD(
                    stringResource(R.string.settings_contact_tap_email),
                    style = MaterialTheme.typography.labelMedium,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .clickable(onClick = onWrite, role = Role.Button, interactionSource = null, indication = null)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun Paragraph(titleRes: Int, text: String) {
    Column {
        TextMMD(stringResource(titleRes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        TextMMD(text, style = MaterialTheme.typography.bodySmall)
    }
}

private suspend fun readRaw(context: Context, rawRes: Int): String = withContext(Dispatchers.IO) {
    context.resources.openRawResource(rawRes).bufferedReader().use { it.readText() }
}

@Preview(widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun AboutPreview() {
    AppTheme {
        AboutScreen(
            about = AboutInfo(stringResource(R.string.app_name), "1.0.0", "Developer Name"),
            contact = ContactState("dev@example.com", canOpenEmailApp = false, copied = false),
            onContact = {}, onCopyEmail = {}, onPage = {},
        )
    }
}
