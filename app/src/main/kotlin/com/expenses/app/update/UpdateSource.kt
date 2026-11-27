package com.expenses.app.update

import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** What asking for a release file gave. */
sealed interface Fetched<out T> {
    /** The answer. */
    data class Ok<T>(val value: T) : Fetched<T>

    /** No connection (the host could not be found or reached). */
    data object Offline : Fetched<Nothing>

    /** Anything else: an error status, a file too big, a broken answer. Nothing is logged. */
    data object Failed : Fetched<Nothing>
}

/** Where releases come from: the newest release's `latest.json`, `SHA256SUMS` and APK. */
interface UpdateSource {
    /** The newest release, as its `latest.json` says. */
    suspend fun latest(): Fetched<ReleaseInfo>

    /** The newest release's `SHA256SUMS`, as text. */
    suspend fun checksums(): Fetched<String>

    /**
     * Downloads the newest release's APK into [to] (replaced; deleted again on any failure or cancellation), calling
     * [onProgress] with the bytes written so far and the size when known (else [expectedSize]). Gives the file's
     * SHA-256, computed while it is written.
     *
     * @param maxBytes a download that grows past this stops as [Fetched.Failed].
     */
    suspend fun download(
        to: File,
        expectedSize: Long,
        maxBytes: Long,
        onProgress: suspend (done: Long, total: Long) -> Unit,
    ): Fetched<String>
}

/**
 * [UpdateSource] over HTTPS with OkHttp. The two small files use [client] (the app's plain client, no sign-in, a whole
 * call cut off after 20 seconds); the APK uses a copy without the call limit, which would stop a slow download. GitHub's
 * `releases/latest/download/...` answers with a redirect to its file host: redirects are followed, but never from https
 * to http. Requests carry nothing about the person: no sign-in, no install id, OkHttp's own User-Agent.
 *
 * @param client the app's plain HTTP client (`AppContainer.httpClient`).
 * @param config where the files are.
 * @param io the dispatcher for network and file work.
 */
class HttpUpdateSource(
    client: OkHttpClient,
    private val config: UpdateConfig,
    private val io: CoroutineDispatcher,
) : UpdateSource {
    private val small: OkHttpClient = client.newBuilder().followSslRedirects(false).build()
    private val large: OkHttpClient = client.newBuilder()
        .followSslRedirects(false)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(DOWNLOAD_READ_SECONDS, TimeUnit.SECONDS)
        .build()

    override suspend fun latest(): Fetched<ReleaseInfo> = when (val text = getText(config.latestUrl)) {
        is Fetched.Ok -> LatestJson.parse(text.value)?.let { Fetched.Ok(it) } ?: Fetched.Failed
        Fetched.Offline -> Fetched.Offline
        Fetched.Failed -> Fetched.Failed
    }

    override suspend fun checksums(): Fetched<String> = getText(config.sumsUrl)

    override suspend fun download(
        to: File,
        expectedSize: Long,
        maxBytes: Long,
        onProgress: suspend (done: Long, total: Long) -> Unit,
    ): Fetched<String> = withContext(io) {
        var ok = false
        try {
            to.parentFile?.mkdirs()
            to.delete()
            val result = fetch(large, config.apkUrl) { body ->
                val length = body.contentLength()
                if (length > maxBytes) return@fetch Fetched.Failed
                val total = if (length > 0) length else expectedSize
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var lastShown = -1L
                body.byteStream().use { input ->
                    to.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        onProgress(0, total)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            done += read
                            if (done > maxBytes) return@fetch Fetched.Failed
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            // About every 1% (and at least every 64 KB step): enough for the bar and the notification.
                            if (done - lastShown >= maxOf(total / PROGRESS_STEPS, BUFFER_BYTES.toLong())) {
                                lastShown = done
                                onProgress(done, maxOf(total, done))
                            }
                        }
                        output.fd.sync()
                    }
                }
                if (length > 0 && done != length) return@fetch Fetched.Failed
                onProgress(done, maxOf(total, done))
                Fetched.Ok(digest.digest().toHex())
            }
            ok = result is Fetched.Ok
            result
        } finally {
            if (!ok) to.delete()
        }
    }

    private suspend fun getText(url: String): Fetched<String> = withContext(io) {
        fetch(small, url) { body ->
            if (body.contentLength() > MAX_TEXT_BYTES) return@fetch Fetched.Failed
            val bytes = body.byteStream().use { it.readNBytesCompat(MAX_TEXT_BYTES + 1) }
            if (bytes.size > MAX_TEXT_BYTES) Fetched.Failed else Fetched.Ok(bytes.toString(Charsets.UTF_8))
        }
    }

    /** Runs a GET of [url] on [http] and hands a successful body to [read]; maps failures without logging anything. */
    private inline fun <T> fetch(http: OkHttpClient, url: String, read: (okhttp3.ResponseBody) -> Fetched<T>): Fetched<T> {
        val request = runCatching { Request.Builder().url(url).get().build() }.getOrNull() ?: return Fetched.Failed
        return try {
            http.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) Fetched.Failed else read(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnknownHostException) {
            Fetched.Offline
        } catch (_: ConnectException) {
            Fetched.Offline
        } catch (_: NoRouteToHostException) {
            Fetched.Offline
        } catch (_: IOException) {
            Fetched.Failed
        } catch (_: RuntimeException) {
            Fetched.Failed
        }
    }

    private companion object {
        /** `latest.json` and `SHA256SUMS` are a few hundred bytes; anything this big is not one of them. */
        const val MAX_TEXT_BYTES = 64 * 1024
        const val BUFFER_BYTES = 64 * 1024
        const val PROGRESS_STEPS = 100
        const val DOWNLOAD_READ_SECONDS = 30L
    }
}

/** Reads at most [limit] bytes (InputStream.readNBytes is Android 13 and later). */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
