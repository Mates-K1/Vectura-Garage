package com.fearmikey.garage.ui.maintenance.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * What happens to a generated service history PDF: it is written to the app cache
 * (`cache/reports/`, exposed only through the existing FileProvider's `reports` path), then shared
 * (ACTION_SEND), printed (the system print service, no extra permission), opened in a PDF viewer,
 * or copied to Downloads (MediaStore, no storage permission on Android 10+).
 */
object ServiceHistoryActions {
    private const val TAG = "ServiceHistory"
    private const val REPORTS_DIR = "reports"
    private const val MIME_PDF = "application/pdf"

    /** A fresh file for the report; older reports are deleted so the cache keeps only the latest. */
    fun reportFile(context: Context, fileName: String): File {
        val dir = File(context.cacheDir, REPORTS_DIR)
        dir.listFiles()?.forEach { it.delete() }
        dir.mkdirs()
        return File(dir, fileName)
    }

    private fun contentUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** System share sheet. False when no app can receive a PDF. */
    fun share(context: Context, file: File, chooserTitle: String): Boolean {
        val uri = contentUri(context, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = MIME_PDF
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension.replace('_', ' '))
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(Intent.createChooser(send, chooserTitle))
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No share target", e)
            false
        }
    }

    /** Opens the PDF in a viewer app. False when none is installed. */
    fun open(context: Context, file: File): Boolean {
        val uri = contentUri(context, file)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, MIME_PDF)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(view)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No PDF viewer", e)
            false
        }
    }

    /** Hands the finished PDF to Android's print service (preview, printer or "Save as PDF"). */
    fun print(context: Context, file: File, jobName: String): Boolean {
        val printManager = context.getSystemService(PrintManager::class.java) ?: return false
        return try {
            printManager.print(jobName, PdfFilePrintAdapter(file), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_LETTER).build())
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Print failed", e)
            false
        }
    }

    /** A report copied to Downloads: Android renames it ("… (1).pdf") when the name is taken. */
    data class SavedReport(val uri: Uri, val displayName: String)

    /** Copies the PDF into the public Downloads folder; null on failure. */
    suspend fun saveToDownloads(context: Context, file: File): SavedReport? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, MIME_PDF)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } catch (e: Exception) {
            Log.w(TAG, "Downloads insert failed", e)
            null
        } ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: throw IllegalStateException("No output stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            val name = resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            SavedReport(uri, name ?: file.name)
        } catch (e: Exception) {
            Log.w(TAG, "Saving to Downloads failed", e)
            resolver.delete(uri, null, null)
            null
        }
    }
}

/** Prints an already laid-out PDF file as is (the report is drawn for US Letter). */
private class PdfFilePrintAdapter(private val file: File) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(file.name)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
            .build()
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        try {
            file.inputStream().use { input ->
                FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) }
            }
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
            } else {
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            }
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }
}
