package com.example.browser

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/** Saves or prints the PDF that the engine renders for a page. */
object PageExport {

    private fun fileName(title: String): String =
        title.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").trim().take(60).ifBlank { "page" } + ".pdf"

    /** Returns where the file went, for the confirmation message. */
    fun saveToDownloads(context: Context, title: String, pdf: InputStream): String {
        val name = fileName(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            }
            val target = checkNotNull(context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
            checkNotNull(context.contentResolver.openOutputStream(target)).use { out -> pdf.use { it.copyTo(out) } }
            return "Saved to Downloads: $name"
        }
        val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        File(folder, name).outputStream().use { out -> pdf.use { it.copyTo(out) } }
        return "Saved: ${File(folder, name).absolutePath}"
    }

    /** Copies the page to a private file; call off the main thread. */
    fun cacheForPrint(context: Context, pdf: InputStream): File =
        File(context.cacheDir, "print.pdf").also { file -> file.outputStream().use { out -> pdf.use { it.copyTo(out) } } }

    /** [activity] must be an activity context. */
    fun print(activity: Context, title: String, file: File) {
        val manager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val name = fileName(title)
        manager.print(
            name,
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?,
                ) {
                    callback.onLayoutFinished(
                        PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(),
                        true,
                    )
                }

                override fun onWrite(
                    pages: Array<out PageRange>,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback,
                ) {
                    runCatching {
                        FileOutputStream(destination.fileDescriptor).use { out -> file.inputStream().use { it.copyTo(out) } }
                    }.onSuccess { callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) }
                        .onFailure { callback.onWriteFailed(it.message) }
                }
            },
            null,
        )
    }
}
