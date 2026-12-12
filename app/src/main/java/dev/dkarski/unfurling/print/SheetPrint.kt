package dev.dkarski.unfurling.print

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import dev.dkarski.unfurling.ui.style.habitIconRes
import java.io.FileOutputStream

/**
 * Hands the sheet to the system print dialog (preview, a printer, Save as PDF): the system draws nothing itself, it asks
 * this adapter for the pages. No WebView and no new permission. The pages are drawn when the system writes the file.
 */
object SheetPrint {
    fun start(context: Context, manager: PrintManager?, jobName: String, pages: List<SheetPage>) {
        manager ?: return
        val landscape = pages.firstOrNull()?.landscape == true
        val media = PrintAttributes.MediaSize.ISO_A4.let { if (landscape) it.asLandscape() else it.asPortrait() }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(media)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()
        manager.print(jobName, Adapter(context, jobName, pages), attributes)
    }

    private class Adapter(private val context: Context, private val name: String, private val pages: List<SheetPage>) : PrintDocumentAdapter() {
        private var attributes: PrintAttributes? = null
        private val fonts = sheetFonts(context)
        private fun icon(key: String) = habitIconRes(key)?.let { context.getDrawable(it)?.mutate() }

        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
            attributes = new
            if (cancel?.isCanceled == true) return callback.onLayoutCancelled()
            val info = PrintDocumentInfo.Builder(name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pages.size)
                .build()
            callback.onLayoutFinished(info, old != new)
        }

        override fun onWrite(range: Array<out PageRange>, destination: ParcelFileDescriptor, cancel: CancellationSignal?, callback: WriteResultCallback) {
            val doc = PrintedPdfDocument(context, attributes ?: return callback.onWriteFailed(null))
            try {
                pages.forEachIndexed { index, sheet ->
                    if (cancel?.isCanceled == true) return callback.onWriteCancelled()
                    if (!range.covers(index)) return@forEachIndexed
                    val page = doc.startPage(index)
                    SheetPainter.draw(page.canvas, sheet, fonts, ::icon)
                    doc.finishPage(page)
                }
                FileOutputStream(destination.fileDescriptor).use { doc.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                doc.close()
            }
        }

        private fun Array<out PageRange>.covers(index: Int) = any { it == PageRange.ALL_PAGES || index in it.start..it.end }
    }
}

/** Lato, regular and bold, from the resources MMD ships (merged into the app; found by name, the library's R is not exposed). */
fun sheetFonts(context: Context): SheetFonts {
    fun font(name: String) = context.resources.getFont(context.resources.getIdentifier(name, "font", context.packageName))
    return SheetFonts(font("lato_regular"), font("lato_bold"))
}
