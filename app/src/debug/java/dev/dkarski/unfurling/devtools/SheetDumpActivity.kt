package dev.dkarski.unfurling.devtools

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.print.PrintAttributes
import android.print.pdf.PrintedPdfDocument
import dev.dkarski.unfurling.R
import dev.dkarski.unfurling.data.PrintKind
import dev.dkarski.unfurling.data.PrintSettings
import dev.dkarski.unfurling.print.SheetHabit
import dev.dkarski.unfurling.print.SheetPainter
import dev.dkarski.unfurling.print.SheetWords
import dev.dkarski.unfurling.print.buildSheet
import dev.dkarski.unfurling.print.sheetFonts
import dev.dkarski.unfurling.print.sheetWords
import dev.dkarski.unfurling.ui.style.AppStyle
import dev.dkarski.unfurling.ui.style.DoneMark
import dev.dkarski.unfurling.ui.style.HabitLayout
import dev.dkarski.unfurling.ui.style.Scale
import dev.dkarski.unfurling.ui.style.habitIconRes
import dev.dkarski.unfurling.ui.style.savedOr
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

/**
 * Debug only, for adb (scripts/sheet_dump.sh): draws the printouts of the reference cases (cases.json from WEB,
 * `tests-e2e/print-reference`) with the same code as the print dialog, without the dialog, and writes
 * `files/sheet/<case>.pdf`. The data and the clock are the file's, never the journal's. Compared with the WEB desktop
 * printouts by `scripts/sheet_diff.py` (TASK-35).
 */
class SheetDumpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dir = getExternalFilesDir(null)!!
        val spec = JSONObject(File(dir, "cases.json").readText())
        val out = File(dir, "sheet").apply { deleteRecursively(); mkdirs() }
        val today = LocalDate.parse(spec.getString("today"))
        // A case may name its "locale" (default pl): the titles and the blank-sheet words then come from that language.
        val wordsByLocale = HashMap<String, SheetWords>()
        fun wordsFor(tag: String) = wordsByLocale.getOrPut(tag) {
            val locale = Locale.forLanguageTag(tag)
            val localized = createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale) })
            sheetWords(locale) { kind ->
                localized.getString(when (kind) { PrintKind.Month -> R.string.print_blank_month; PrintKind.Week -> R.string.print_blank_week; PrintKind.Day -> R.string.print_blank_day })
            }
        }
        val fonts = sheetFonts(this)
        val lists = spec.getJSONObject("habits")
        val cases = spec.getJSONArray("cases")
        for (n in 0 until cases.length()) {
            val c = cases.getJSONObject(n)
            val kind = PrintKind.valueOf(c.getString("kind").replaceFirstChar { it.uppercase() })
            val names = lists.getJSONArray(c.getString("habits")).let { a -> List(a.length()) { a.getString(it) } }
            var settings = PrintSettings.initial(today).withKind(kind, today).copy(
                dated = c.optBoolean("dated", true), count = c.optInt("count", 1), history = c.optBoolean("history", false),
                blank = c.optBoolean("blank", false), rows = c.optInt("rows", 3),
            )
            repeat(c.optInt("forward", 0)) { settings = settings.copy(start = PrintSettings.step(kind, settings.start, 1)) }
            repeat(c.optInt("back", 0)) { settings = settings.copy(start = PrintSettings.step(kind, settings.start, -1)) }
            // The fixture's entries: done when (habit + epochDay) % 3 != 0 over the 25 days before today and today.
            val done = { habit: Int, day: LocalDate -> day <= today && day >= today.minusDays(25) && (habit + day.toEpochDay()) % 3 != 0L }
            val look = c.optJSONObject("appearance")
            val style = AppStyle(
                layout = savedOr(look?.optString("layout"), HabitLayout.Boxes), scale = savedOr(look?.optString("scale"), Scale.L), mark = savedOr(look?.optString("mark"), DoneMark.Fill),
            )
            val iconKeys = c.optString("icons").takeIf { it.isNotEmpty() }?.let { key -> spec.getJSONObject("icons").getJSONArray(key).let { a -> List(a.length()) { a.getString(it) } } }
            val pages = buildSheet(settings, names.mapIndexed { i, name -> SheetHabit(name, iconKeys?.getOrNull(i)) }, style, done, wordsFor(c.optString("locale", "pl")))
            val landscape = pages.first().landscape
            val media = PrintAttributes.MediaSize.ISO_A4.let { if (landscape) it.asLandscape() else it.asPortrait() }
            val attributes = PrintAttributes.Builder().setMediaSize(media).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
            val doc = PrintedPdfDocument(this, attributes)
            pages.forEachIndexed { i, sheet ->
                val page = doc.startPage(i)
                SheetPainter.draw(page.canvas, sheet, fonts) { key -> habitIconRes(key)?.let { getDrawable(it)?.mutate() } }
                doc.finishPage(page)
            }
            FileOutputStream(File(out, c.getString("id") + ".pdf")).use { doc.writeTo(it) }
            doc.close()
        }
        File(out, "done.txt").writeText("ok")
        finish()
    }
}
