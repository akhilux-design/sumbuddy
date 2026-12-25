package com.expenses.app.photo

import java.io.File
import java.util.UUID

/**
 * A [PhotoFiles] for previews and tests (debug builds only) in [dir], with no image work: [keep] answers [keepResult]
 * (a new kept name when null), [copyIntoCache] writes [pickedBytes] (null is a cancel), and every delete is recorded.
 */
class FakePhotoFiles(private val dir: File) : PhotoFiles {
    /** What [keep] answers; null keeps the photo under a new name. */
    var keepResult: KeepResult? = null

    /** The bytes of a photo picked in the picker; null when the picker gives nothing. */
    var pickedBytes: ByteArray? = byteArrayOf(1, 2, 3)

    /** The names deleted from the cache, in order. */
    val deletedFromCache: MutableList<String> = mutableListOf()

    /** The kept names deleted, in order. */
    val deletedKept: MutableList<String> = mutableListOf()

    /** The kept names, as [keep] made them. */
    val keptNames: MutableSet<String> = mutableSetOf()

    private val cache = File(dir, DevicePhotoFiles.CACHE_FOLDER)

    override suspend fun newCameraFile(): CameraFile? {
        cache.mkdirs()
        val file = File(cache, UUID.randomUUID().toString() + ".jpg").apply { createNewFile() }
        return CameraFile(file.name, "content://test.photos/photos/${file.name}")
    }

    override fun cacheFile(name: String): File? = name.takeIf(DevicePhotoFiles::isOurs)?.let { File(cache, it) }

    override suspend fun copyIntoCache(uri: String): String? {
        val bytes = pickedBytes ?: return null
        cache.mkdirs()
        val file = File(cache, UUID.randomUUID().toString() + ".jpg")
        file.writeBytes(bytes)
        return file.name
    }

    override suspend fun hasPhoto(name: String): Boolean = cacheFile(name)?.let { it.isFile && it.length() > 0 } == true

    override suspend fun deleteFromCache(name: String) {
        deletedFromCache += name
        cacheFile(name)?.delete()
    }

    override suspend fun sweepCache() = Unit

    private val finished = mutableSetOf<String>()

    override suspend fun setFinished(name: String, finished: Boolean) {
        if (finished) this.finished += name else this.finished -= name
    }

    override suspend fun sweepFinished(except: String?) =
        finished.filter { it != except }.forEach {
            deleteFromCache(it)
            finished -= it
        }

    override suspend fun keep(name: String): KeepResult =
        keepResult ?: KeepResult.Kept(UUID.randomUUID().toString() + ".jpg").also { keptNames += it.fileName }

    override fun kept(fileName: String): File? = null

    override suspend fun deleteKept(fileName: String) {
        deletedKept += fileName
        keptNames -= fileName
    }

    override suspend fun sweepKept(named: Set<String>): Set<String> {
        keptNames.retainAll(named)
        return named - keptNames
    }
}
