package com.expenses.app.ui.screens.stats

import android.content.ClipData
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.ui.screens.onboarding.AccountItem
import com.expenses.app.ui.screens.onboarding.kindLabel
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Export as CSV on the phone (suggestion 8). Save to Downloads goes through MediaStore on Android 10 and later (no
 * permission), and into the document the person made in Android's "Save to" screen on Android 8 and 9. Share writes the
 * file into the app's own cache (`exports/`, only the newest file is kept) and hands it on through a FileProvider. A
 * file that could not be written whole is deleted, and so is a "Save to" document nothing is written into
 * ([discard]). Nothing of it is logged.
 *
 * @param context any context; only its application context is kept.
 * @param io where files are written.
 */
internal class AndroidStatsExportFiles(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : StatsExportFiles {
    private val app: Context = context.applicationContext
    private val resolver: ContentResolver get() = app.contentResolver

    override val filePrefix: String get() = StatsCsv.prefixOf(app.getString(R.string.app_name))

    override val savesStraightToDownloads: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    override fun words(): StatsCsvWords = ResourceCsvWords(app.resources)

    override suspend fun saveToDownloads(name: String, bytes: ByteArray): StatsExportResult = withContext(io) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext StatsExportResult.Failed(storageFull = false)
        val uri = try {
            newDownload(name)
        } catch (e: RuntimeException) {
            return@withContext StatsExportResult.Failed(storageFull = isStorageFull(e))
        } ?: return@withContext StatsExportResult.Failed(storageFull = false)
        try {
            write(uri, bytes)
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            StatsExportResult.Written(uri.toString(), displayName(uri) ?: name, canOpen(uri))
        } catch (e: IOException) {
            failed(e) { resolver.delete(uri, null, null) }
        } catch (e: RuntimeException) {
            failed(e) { resolver.delete(uri, null, null) }
        }
    }

    override suspend fun saveTo(uri: String, bytes: ByteArray): StatsExportResult = withContext(io) {
        val document = Uri.parse(uri)
        try {
            write(document, bytes)
            StatsExportResult.Written(uri, displayName(document) ?: document.lastPathSegment.orEmpty(), canOpen(document))
        } catch (e: IOException) {
            failed(e) { DocumentsContract.deleteDocument(resolver, document) }
        } catch (e: RuntimeException) {
            failed(e) { DocumentsContract.deleteDocument(resolver, document) }
        }
    }

    override suspend fun discard(uri: String): Unit = withContext(io) {
        try {
            DocumentsContract.deleteDocument(resolver, Uri.parse(uri))
        } catch (_: Exception) {
            // Already gone, or the provider does not delete: nothing more to do.
        }
    }

    override suspend fun forSharing(name: String, bytes: ByteArray): StatsExportResult = withContext(io) {
        val folder = File(app.cacheDir, SHARE_FOLDER)
        val file = File(folder, name)
        try {
            // Only the newest export is kept: an older one was handed on already.
            folder.listFiles()?.forEach { it.delete() }
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("no folder")
            file.writeBytes(bytes)
            StatsExportResult.Written(FileProvider.getUriForFile(app, authority(app), file).toString(), name, canOpen = false)
        } catch (e: IOException) {
            failed(e) { file.delete() }
        } catch (e: RuntimeException) {
            failed(e) { file.delete() }
        }
    }

    /** A new file [name] in Downloads, hidden from other apps until it is written whole (`IS_PENDING`). */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun newDownload(name: String): Uri? {
        val pending = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, StatsCsv.MIME_TYPE)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), pending)
    }

    /** Writes [bytes] into [uri], replacing anything there. */
    private fun write(uri: Uri, bytes: ByteArray) {
        val stream = resolver.openOutputStream(uri, "w") ?: throw IOException("no stream")
        stream.use { it.write(bytes) }
    }

    /** Removes what [e] left half written and says why it failed. */
    private inline fun failed(e: Exception, remove: () -> Unit): StatsExportResult.Failed {
        try {
            remove()
        } catch (_: Exception) {
            // Already gone, or the provider does not delete: nothing more to do.
        }
        return StatsExportResult.Failed(storageFull = isStorageFull(e))
    }

    private fun displayName(uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    } catch (_: RuntimeException) {
        null
    }

    /** True when an app on the phone opens the CSV file at [uri] (the manifest's `<queries>` lets the app see them). */
    private fun canOpen(uri: Uri): Boolean = app.packageManager.queryIntentActivities(StatsExportIntents.open(uri.toString()), 0).isNotEmpty()

    companion object {
        /** The folder in the app's cache that holds a file to share; `res/xml/export_paths.xml` names it. */
        const val SHARE_FOLDER: String = "exports"

        /** The FileProvider's authority in the manifest. */
        fun authority(context: Context): String = "${context.packageName}.exports"

        /** True when [e], or what caused it, says the phone ran out of space. */
        fun isStorageFull(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(MAX_CAUSES).any { cause ->
            cause is SQLiteFullException ||
                (cause is ErrnoException && cause.errno == OsConstants.ENOSPC) ||
                cause.message.orEmpty().let { it.contains("ENOSPC") || it.contains("No space left", ignoreCase = true) }
        }

        private const val MAX_CAUSES = 8
    }
}

/** The intents Export as CSV starts. */
internal object StatsExportIntents {
    /** Android's share sheet over the file at [uri], readable by the app the person picks. */
    fun share(uri: String): Intent {
        val file = Uri.parse(uri)
        val send = Intent(Intent.ACTION_SEND)
            .setType(StatsCsv.MIME_TYPE)
            .putExtra(Intent.EXTRA_STREAM, file)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, file)
        return Intent.createChooser(send, null)
    }

    /** Opens the file at [uri] in an app that shows CSV files. */
    fun open(uri: String): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(uri), StatsCsv.MIME_TYPE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** [StatsCsvWords] from the app's strings. */
internal class ResourceCsvWords(private val res: Resources) : StatsCsvWords {
    override val header: List<String> = listOf(
        R.string.stats_export_column_date,
        R.string.stats_export_column_payee,
        R.string.stats_export_column_category,
        R.string.stats_export_column_amount,
        R.string.stats_export_column_share,
        R.string.stats_export_column_account,
        R.string.stats_export_column_whose,
        R.string.stats_export_column_note,
        R.string.stats_export_column_currency,
    ).map(res::getString)

    override fun category(category: Category): String = res.getString(category.label)

    override fun account(account: AccountItem): String {
        val name = account.displayName ?: account.bank ?: res.getString(account.type.kindLabel)
        return account.last4?.let { res.getString(R.string.onboarding_account_with_digits, name, it) } ?: name
    }

    override fun whose(whose: BiggestMeta): String = when (whose) {
        BiggestMeta.JustYou -> res.getString(R.string.stats_just_you)
        BiggestMeta.Family -> res.getString(R.string.stats_family_row)
        is BiggestMeta.Group -> whose.name
        BiggestMeta.YouPaid -> res.getString(R.string.stats_you_paid)
        is BiggestMeta.Paid -> res.getString(R.string.stats_someone_paid, whose.name)
    }
}
