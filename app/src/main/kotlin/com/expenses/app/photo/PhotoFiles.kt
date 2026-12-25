package com.expenses.app.photo

import android.graphics.Bitmap
import android.system.ErrnoException
import android.system.OsConstants
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * A new empty file for the camera app to write the photo into.
 *
 * @param name the file's name in the photo cache, kept in the form's saved state (`PENDING_PHOTO_KEY`).
 * @param uri the `content://` address handed to the camera app ([PhotoFileProvider]); it can write this one file only.
 */
class CameraFile(val name: String, val uri: String)

/** What keeping a photo with an expense gave (`spec-F.md` b9). */
sealed interface KeepResult {
    /** Kept as [fileName] in the kept photos' folder: the expense's `photoFile`. */
    data class Kept(val fileName: String) : KeepResult

    /** The phone is full: the expense is added without its photo, and Expense added says so. */
    data object NoSpace : KeepResult

    /** The photo is gone or cannot be decoded: the expense is added without it. */
    data object Failed : KeepResult
}

/**
 * The files of photo entry (`spec-F.md` b4, b9, b10, (c)), all in the app's private storage, never backed up
 * (`allowBackup` is off) and never uploaded:
 * - **the photo cache** `cacheDir/photos/<uuid>.jpg`: the form's photo, from the camera or copied from the photo picker,
 *   deleted when the form closes and swept when a day old, or at the next start once its split was added;
 * - **kept photos** `filesDir/expense-photos/<uuid>.jpg`: a photo kept with an expense, re-encoded smaller with no EXIF
 *   (no location, no camera data), deleted with the expense, and swept when no expense names it.
 *
 * Names come back from saved state and the database, so only names this class makes are ever opened: a name that is
 * not `<uuid>.jpg` gives nothing, and no path can leave the two folders. Nothing of it is logged.
 */
interface PhotoFiles {
    /** A new empty file in the photo cache for the camera app, or null when the cache cannot be written. */
    suspend fun newCameraFile(): CameraFile?

    /** The photo cache's file called [name], or null when the name is not one this class makes. */
    fun cacheFile(name: String): File?

    /**
     * Copies the photo the picker handed over ([uri], readable only until the app restarts) into a new file in the
     * photo cache, and returns its name; null when nothing could be read (a cancel, a photo gone). At most 50 MB. A
     * caller that is cancelled meanwhile (the form was left) leaves no file behind.
     */
    suspend fun copyIntoCache(uri: String): String?

    /** True when the photo cache's file [name] holds bytes: an empty camera file is a cancel (b4). */
    suspend fun hasPhoto(name: String): Boolean

    /** Deletes the photo cache's file [name], if any. */
    suspend fun deleteFromCache(name: String)

    /**
     * Marks the photo cache's file [name] as one whose form is finished: its expense was added as a split, which never
     * keeps its photo, and only Undo could still need it. With [finished] false the mark goes, as Undo shows the form
     * again. The mark outlives the app's process.
     */
    suspend fun setFinished(name: String, finished: Boolean)

    /** Deletes the photo cache files that are marked finished, of any day, but the one called [except]. */
    suspend fun sweepFinished(except: String?)

    /**
     * Deletes photo cache files last written before today (at app start, and as the app comes to the front on a new day;
     * b9): a draft of Add expense never outlives its day, so neither does its photo (1.0.0 part J, spec-J.md R31).
     */
    suspend fun sweepCache()

    /**
     * Keeps the photo cache's file [name] with an expense (b9): turned upright, at most 1,600 pixels on its long side,
     * re-encoded as JPEG quality 80, which leaves out every EXIF tag. The cache file stays (the form deletes it).
     */
    suspend fun keep(name: String): KeepResult

    /** The kept photo [fileName] (an expense's `photoFile`), or null when the name is not one this class makes or the file is gone. */
    fun kept(fileName: String): File?

    /** Deletes the kept photo [fileName], if any. */
    suspend fun deleteKept(fileName: String)

    /**
     * The sweep of kept photos (b10): deletes every file in the kept photos' folder that [named] (the `photoFile` of
     * every expense) does not name, except one written in the last hour (its expense may be being added while the sweep
     * runs), and returns the names in [named] whose file is gone, so their rows can forget it.
     */
    suspend fun sweepKept(named: Set<String>): Set<String>
}

/**
 * [PhotoFiles] in the app's own folders.
 *
 * @param cacheRoot the app's cache folder (`Context.cacheDir`).
 * @param filesRoot the app's files folder (`Context.filesDir`).
 * @param io where files are read and written.
 * @param clock for the day cache files were written on and the age of kept ones.
 * @param open opens a `content://` address of the photo picker, or null.
 * @param uriOf the `content://` address of a photo cache file for the camera app ([PhotoFileProvider]).
 * @param writeSynced writes a kept photo's bytes to a file and syncs it to the disk; a full phone throws (ENOSPC).
 * @param usableSpace the bytes the app may still write in a folder ([File.getUsableSpace]; 0 when not known).
 */
class DevicePhotoFiles(
    cacheRoot: File,
    filesRoot: File,
    private val io: CoroutineDispatcher,
    private val clock: Clock,
    private val open: (String) -> InputStream?,
    private val uriOf: (File) -> String,
    private val writeSynced: (File, ByteArray) -> Unit = ::writeAndSync,
    private val usableSpace: (File) -> Long = File::getUsableSpace,
) : PhotoFiles {
    /** The photo cache (`res/xml/photo_paths.xml` names it for [PhotoFileProvider]). */
    val cacheDir: File = File(cacheRoot, CACHE_FOLDER)

    /** The kept photos; never shared through a provider. */
    val keptDir: File = File(filesRoot, KEPT_FOLDER)

    override suspend fun newCameraFile(): CameraFile? = withContext(io) {
        try {
            cacheDir.mkdirs()
            val file = File(cacheDir, newName())
            if (!file.createNewFile()) return@withContext null
            CameraFile(file.name, uriOf(file))
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override fun cacheFile(name: String): File? = name.takeIf(::isOurs)?.let { File(cacheDir, it) }

    override suspend fun copyIntoCache(uri: String): String? {
        // Named out here: a cancelled copy answers nobody, so only this function can still delete what it wrote (W10
        // review, BW10-6). withContext ends only once the copy has, so the file is whole and closed by then.
        val file = File(cacheDir, newName())
        return try {
            withContext(io) { if (copyTo(file, uri) { ensureActive() }) file.name else null.also { file.delete() } }
        } catch (e: CancellationException) {
            withContext(NonCancellable + io) { file.delete() }
            throw e
        }
    }

    /** Copies the photo at [uri] to [file]; false when there is nothing to copy. [checkActive] throws once cancelled. */
    private fun copyTo(file: File, uri: String, checkActive: () -> Unit): Boolean = try {
        cacheDir.mkdirs()
        open(uri)?.use { input ->
            FileOutputStream(file).use { output -> copyAtMost(input, output, MAX_PICKED_BYTES, checkActive) }
        } ?: false
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    override suspend fun hasPhoto(name: String): Boolean = withContext(io) { cacheFile(name)?.let { it.isFile && it.length() > 0 } == true }

    override suspend fun deleteFromCache(name: String) {
        withContext(io) {
            val photo = cacheFile(name) ?: return@withContext
            photo.delete()
            markOf(photo).delete()
        }
    }

    override suspend fun setFinished(name: String, finished: Boolean) {
        withContext(io) {
            val photo = cacheFile(name) ?: return@withContext
            try {
                if (!finished) markOf(photo).delete() else if (photo.isFile) markOf(photo).createNewFile()
            } catch (_: IOException) {
                // A phone too full for an empty file: the photo goes with its form, or on a later day.
            }
        }
    }

    override suspend fun sweepFinished(except: String?) {
        withContext(io) {
            cacheDir.listFiles()?.filter { it.name.endsWith(FINISHED) }?.forEach { mark ->
                val photo = mark.name.removeSuffix(FINISHED)
                if (photo == except) return@forEach
                File(cacheDir, photo).delete()
                mark.delete()
            }
        }
    }

    /** The empty file beside [photo] that says its form is finished. */
    private fun markOf(photo: File): File = File(cacheDir, photo.name + FINISHED)

    override suspend fun sweepCache() {
        withContext(io) {
            val today = LocalDate.now(clock).atStartOfDay(clock.zone).toInstant().toEpochMilli()
            cacheDir.listFiles()?.filter { it.isFile && it.lastModified() < today }?.forEach { it.delete() }
        }
    }

    override suspend fun keep(name: String): KeepResult = withContext(io) {
        val source = cacheFile(name)?.takeIf { it.isFile && it.length() > 0 } ?: return@withContext KeepResult.Failed
        if (!keptDir.isDirectory && !keptDir.mkdirs()) return@withContext KeepResult.Failed
        // 0 may mean "not known" here; a full phone then fails the write below, and is told apart there.
        if (usableSpace(keptDir) in 1 until MIN_FREE_BYTES) return@withContext KeepResult.NoSpace
        val bitmap = PhotoImage.decodeUpright(source, PhotoImage.TEXT_LONG_SIDE) ?: return@withContext KeepResult.Failed
        val kept = File(keptDir, newName())
        val partial = File(keptDir, kept.name + PARTIAL)
        try {
            // Encoded in memory first: Bitmap.compress swallows an error of the stream it writes to (it only returns
            // false), so a full phone would look like a photo that cannot be encoded. Writing the bytes throws ENOSPC.
            val bytes = ByteArrayOutputStream().use { buffer ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, KEPT_QUALITY, buffer)) throw IOException("not encoded")
                buffer.toByteArray()
            }
            writeSynced(partial, bytes)
            if (!partial.renameTo(kept)) throw IOException("not renamed")
            KeepResult.Kept(kept.name)
        } catch (e: IOException) {
            partial.delete()
            kept.delete()
            // The folder exists, so no room in it now is a full phone, whatever the error said (b9, edge case 20).
            if (isNoSpace(e) || usableSpace(keptDir) < MIN_FREE_BYTES) KeepResult.NoSpace else KeepResult.Failed
        } finally {
            bitmap.recycle()
        }
    }

    override fun kept(fileName: String): File? = fileName.takeIf(::isOurs)?.let { File(keptDir, it) }?.takeIf { it.isFile }

    override suspend fun deleteKept(fileName: String) {
        withContext(io) { fileName.takeIf(::isOurs)?.let { File(keptDir, it).delete() } }
    }

    override suspend fun sweepKept(named: Set<String>): Set<String> = withContext(io) {
        // A file written in the last hour may be a photo whose expense is being added after [named] was read.
        val settled = clock.millis() - KEPT_GRACE_MILLIS
        keptDir.listFiles()?.filter { it.name !in named && it.lastModified() < settled }?.forEach { it.delete() }
        named.filterTo(mutableSetOf()) { name -> !isOurs(name) || !File(keptDir, name).isFile }
    }

    private fun newName(): String = UUID.randomUUID().toString() + EXTENSION

    /** Copies at most [limit] bytes; false when there was nothing, or more than [limit]. [checkActive] runs before each part. */
    private fun copyAtMost(input: InputStream, output: FileOutputStream, limit: Long, checkActive: () -> Unit): Boolean {
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0L
        while (true) {
            checkActive()
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) return false
            output.write(buffer, 0, read)
        }
        return total > 0
    }

    /** The folders and limits. */
    companion object {
        /** The photo cache's folder in `cacheDir`. */
        const val CACHE_FOLDER: String = "photos"

        /** The kept photos' folder in `filesDir`. */
        const val KEPT_FOLDER: String = "expense-photos"

        /** JPEG quality of a kept photo (b9). */
        const val KEPT_QUALITY: Int = 80

        /** A kept file younger than this is never swept: its expense may still be being added. */
        const val KEPT_GRACE_MILLIS: Long = 60L * 60 * 1000

        private const val EXTENSION = ".jpg"
        private const val PARTIAL = ".part"
        private const val FINISHED = ".finished"
        private const val MAX_PICKED_BYTES = 50L * 1024 * 1024
        private const val MIN_FREE_BYTES = 2L * 1024 * 1024
        private const val BUFFER_BYTES = 64 * 1024
        private val OUR_NAME = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg")

        /** True for a name this class makes: `<uuid>.jpg`, so no name can reach another folder. */
        fun isOurs(name: String): Boolean = OUR_NAME.matches(name)

        /** Writes [bytes] to [file] and syncs them to the disk before the file is renamed into place. */
        private fun writeAndSync(file: File, bytes: ByteArray) {
            FileOutputStream(file).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
        }

        /** True when [e], or what caused it, says the phone ran out of space. */
        private fun isNoSpace(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(MAX_CAUSES).any { cause ->
            (cause is ErrnoException && cause.errno == OsConstants.ENOSPC) ||
                cause.message.orEmpty().let { it.contains("ENOSPC") || it.contains("No space left", ignoreCase = true) }
        }

        private const val MAX_CAUSES = 8
    }
}
