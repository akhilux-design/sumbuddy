package com.expenses.app.groups.auth

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer

/** What asking for a profile picture gave. */
sealed interface PhotoFetch {
    /** The picture's bytes, not yet checked to be a picture. */
    class Bytes(val bytes: ByteArray) : PhotoFetch

    /** The address answered with no picture (a 4xx, a redirect away from https, nothing or too much): not asked again. */
    data object Gone : PhotoFetch

    /** Offline, a timeout or a server error: asked again the next time the app starts. */
    data object Failed : PhotoFetch
}

/** Gets the bytes of a profile picture. [HttpPhotoSource] is the real one; debug builds add a made-up picture. */
fun interface PhotoSource {
    /** The picture at [url], an https address read from a Google ID token. */
    suspend fun fetch(url: String): PhotoFetch
}

/**
 * Downloads the picture with a plain client: no sign-in header, no cookies, and no redirect from https to http, so
 * nothing of the session ever goes to Google. Nothing is logged. Google's addresses end in a size (`=s96-c`); it asks
 * for [PICTURE_PX] instead, enough for the 56dp avatar on You at the highest screen density.
 *
 * @param client the app's HTTP client without sign-in ([com.expenses.app.di.AppContainer.httpClient]), never the
 * signed-in one of [com.expenses.app.groups.api.GroupsApi].
 */
class HttpPhotoSource(client: OkHttpClient) : PhotoSource {
    private val client: OkHttpClient = client.newBuilder().followSslRedirects(false).build()

    override suspend fun fetch(url: String): PhotoFetch {
        val address = sizedPictureUrl(url).toHttpUrlOrNull() ?: return PhotoFetch.Gone
        val request = Request.Builder().url(address).get().build()
        return try {
            client.newCall(request).awaitPhoto()
        } catch (_: IOException) {
            PhotoFetch.Failed
        }
    }

    private suspend fun Call.awaitPhoto(): PhotoFetch = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resume(PhotoFetch.Failed)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use(::readPhoto)
                    } catch (_: IOException) {
                        PhotoFetch.Failed
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            },
        )
    }

    private fun readPhoto(response: Response): PhotoFetch {
        val code = response.code
        if (code == HTTP_TIMEOUT || code == HTTP_TOO_MANY || code >= HTTP_SERVER_ERROR) return PhotoFetch.Failed
        if (code !in HTTP_OK_RANGE) return PhotoFetch.Gone
        val body = response.body
        if (body.contentLength() > MAX_PICTURE_BYTES) return PhotoFetch.Gone
        val source = body.source()
        val buffer = Buffer()
        while (source.read(buffer, READ_CHUNK) != -1L) {
            if (buffer.size > MAX_PICTURE_BYTES) return PhotoFetch.Gone
        }
        return if (buffer.size == 0L) PhotoFetch.Gone else PhotoFetch.Bytes(buffer.readByteArray())
    }

    private companion object {
        const val HTTP_TIMEOUT = 408
        const val HTTP_TOO_MANY = 429
        const val HTTP_SERVER_ERROR = 500
        val HTTP_OK_RANGE = 200..299
        const val READ_CHUNK = 8_192L
    }
}

/** A picture's side in pixels asked of Google and kept: 56dp at 4x is 224. */
const val PICTURE_PX: Int = 256

/** A larger download is not taken; Google's 256 px pictures are about 20 KB. */
private const val MAX_PICTURE_BYTES = 1_048_576L

/** A picture wider or taller than this is not decoded. */
private const val MAX_PICTURE_SIDE = 4_096

private val SizeSuffix = Regex("=s\\d+(-c)?$")
private val SizeSegment = Regex("/s\\d+-c/")

/**
 * [url] asking for a [PICTURE_PX] square: Google's `…=s96-c` becomes `…=s256-c`, and the older `/s96-c/` path part
 * `/s256-c/`. Any other address is left as it is.
 */
internal fun sizedPictureUrl(url: String): String = when {
    SizeSuffix.containsMatchIn(url) -> url.replace(SizeSuffix, "=s$PICTURE_PX-c")
    SizeSegment.containsMatchIn(url) -> url.replaceFirst(SizeSegment, "/s$PICTURE_PX-c/")
    else -> url
}

/** Turns a stored picture file into what the avatar draws. [BitmapPhotoDecoder] is the real one. */
fun interface PhotoDecoder {
    /** The picture in [file], or null when it is not a picture that can be shown. */
    fun decode(file: File): ImageBitmap?
}

/**
 * Decodes with [BitmapFactory], scaled down by powers of two to no less than [shortSidePx] on the short side.
 *
 * @param shortSidePx the smallest short side wanted: [PICTURE_PX] for the avatar (the profile picture); 1.0.0's photo
 * viewer (part F, F 177) asks for a kept photo's whole size, at most 1,600 on its long side.
 */
class BitmapPhotoDecoder(private val shortSidePx: Int = PICTURE_PX) : PhotoDecoder {
    override fun decode(file: File): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 || width > MAX_PICTURE_SIDE || height > MAX_PICTURE_SIDE) return null
        var sample = 1
        while (minOf(width, height) / (sample * 2) >= shortSidePx) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        bitmap.prepareToDraw()
        return bitmap.asImageBitmap()
    }
}

/**
 * The signed-in person's Google profile picture on this phone (v0.3.3, 07): downloaded once per address and kept in
 * [dir] (the app's private files, which are never backed up), then shown in the person's own avatar. Only this phone
 * ever sees it: the address and the file never go to the server or to other people.
 *
 * [photo] follows [urls], the stored address while someone is signed in ([AuthRepository.pictureUrl]):
 * - an address with its file kept: the file is shown;
 * - a new address (a sign-in, another account): the picture shown before goes at once, the new one is downloaded,
 *   checked to be a picture, kept and shown;
 * - null (signed out, or an account with no picture): nothing is shown and every kept file is deleted at once.
 *
 * Nothing is shown while a picture downloads or when it cannot be had: the avatar keeps its initial. A download that
 * failed for a passing reason (offline) is tried again the next time the app starts; an address that gave no picture
 * is not asked again until the next sign-in gives a new one. Only one picture is kept, decoded once and shared. Nothing
 * is logged.
 *
 * The work starts when [photo] is first collected (the app's screens) and lasts as long as [scope].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePhotoStore(
    urls: Flow<String?>,
    private val dir: File,
    private val source: PhotoSource,
    private val io: CoroutineDispatcher,
    scope: CoroutineScope,
    private val decoder: PhotoDecoder = BitmapPhotoDecoder(),
) {
    /** The picture to draw in the person's own avatar, or null for the initial. */
    val photo: StateFlow<ImageBitmap?> = urls
        .distinctUntilChanged()
        .transformLatest { url -> show(url) }
        .stateIn(scope, SharingStarted.Lazily, null)

    private suspend fun FlowCollector<ImageBitmap?>.show(url: String?) {
        if (url == null) {
            emit(null)
            withContext(io) { keepOnly() }
            return
        }
        val key = keyOf(url)
        val photoFile = File(dir, PHOTO_PREFIX + key)
        val noneFile = File(dir, NONE_PREFIX + key)
        val kept = withContext(io) {
            keepOnly(photoFile.name, noneFile.name)
            if (photoFile.isFile) decoder.decode(photoFile) else null
        }
        if (kept != null) {
            emit(kept)
            return
        }
        emit(null)
        if (withContext(io) { noneFile.isFile }) return
        when (val fetched = source.fetch(url)) {
            is PhotoFetch.Bytes -> emit(withContext(io) { keep(fetched.bytes, photoFile, noneFile) })
            PhotoFetch.Gone -> withContext(io) { mark(noneFile) }
            PhotoFetch.Failed -> Unit
        }
    }

    /** Writes [bytes] to [photoFile] when they are a picture, and returns it; otherwise remembers there is none. */
    private fun keep(bytes: ByteArray, photoFile: File, noneFile: File): ImageBitmap? {
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val part = File(dir, PART_PREFIX + photoFile.name)
        return try {
            part.writeBytes(bytes)
            val decoded = decoder.decode(part)
            if (decoded == null) {
                part.delete()
                mark(noneFile)
                null
            } else if (part.renameTo(photoFile)) {
                decoded
            } else {
                part.delete()
                null
            }
        } catch (_: IOException) {
            part.delete()
            null
        }
    }

    private fun mark(noneFile: File) {
        try {
            if (dir.isDirectory || dir.mkdirs()) noneFile.writeBytes(ByteArray(0))
        } catch (_: IOException) {
            // Asked again next time.
        }
    }

    /** Deletes every file in [dir] but [names]: an earlier account's or address's picture, a half-written download. */
    private fun keepOnly(vararg names: String) {
        dir.listFiles()?.forEach { file -> if (file.name !in names) file.deleteRecursively() }
    }

    private companion object {
        const val PHOTO_PREFIX = "photo-"
        const val NONE_PREFIX = "none-"
        const val PART_PREFIX = "part-"

        /** A short name for [url]'s files, so the address itself is not written in a file name. */
        fun keyOf(url: String): String =
            MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
                .take(KEY_BYTES)
                .joinToString("") { "%02x".format(it) }

        const val KEY_BYTES = 8
    }
}
