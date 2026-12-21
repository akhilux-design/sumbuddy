package com.expenses.app.photo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The reader's readiness as the steps of getting ready report it (`spec-F.md` b5), with the two rules that are not
 * ML Kit's own:
 * - **60 seconds with no news** of the download (no progress, no end) count as [PhotoReadiness.Failed];
 * - **no working internet** when the download starts or fails gives [PhotoReadiness.Offline] instead of Failed.
 *
 * Each try is an attempt ([started]); news of an earlier attempt is ignored, except that the models arrived: a reader
 * whose models are on the phone is ready, whichever attempt asked for them. Safe to call from any thread (ML Kit's
 * listener calls on the main thread).
 *
 * @param scope where the 60 second clock runs.
 * @param online true while the phone has working internet.
 * @param stallMillis how long the download may go without news.
 */
class PhotoReaderReadiness(
    private val scope: CoroutineScope,
    private val online: () -> Boolean,
    private val stallMillis: Long = STALL_MILLIS,
) {
    private val current = MutableStateFlow<PhotoReadiness>(PhotoReadiness.NotStarted)
    private var attempt = 0
    private var clock: Job? = null

    /** The readiness now. */
    val state: StateFlow<PhotoReadiness> = current.asStateFlow()

    /** True when a tap should start a new attempt: not ready, not getting ready, and Play services can run it. */
    @Synchronized
    fun mayStart(): Boolean = when (current.value) {
        PhotoReadiness.NotStarted, PhotoReadiness.Failed, PhotoReadiness.Offline -> true
        PhotoReadiness.Ready, PhotoReadiness.NeedsPlayServices, is PhotoReadiness.Downloading -> false
    }

    /** A new attempt starts: getting ready, percent not known. Returns its number for the calls that report on it. */
    @Synchronized
    fun started(): Int {
        attempt += 1
        current.value = PhotoReadiness.Downloading(null)
        restartClock(attempt)
        return attempt
    }

    /**
     * The models are not on the phone and attempt [attempt] asks for their download: offline at once when the phone
     * has no working internet now (the download may still start once it has), otherwise still getting ready.
     */
    @Synchronized
    fun downloadStarting(attempt: Int) {
        if (attempt != this.attempt) return
        if (!online()) current.value = PhotoReadiness.Offline
        restartClock(attempt)
    }

    /** News of attempt [attempt]'s download: [percent] done, or null when not known. Starts the 60 seconds again. */
    @Synchronized
    fun progress(attempt: Int, percent: Int?) {
        if (attempt != this.attempt || current.value == PhotoReadiness.Ready) return
        current.value = PhotoReadiness.Downloading(percent?.coerceIn(0, 100))
        restartClock(attempt)
    }

    /** The models are on the phone. */
    @Synchronized
    fun ready() {
        clock?.cancel()
        clock = null
        current.value = PhotoReadiness.Ready
    }

    /** Attempt [attempt] failed: offline when the phone has no working internet now, failed otherwise. */
    @Synchronized
    fun failed(attempt: Int) {
        if (attempt != this.attempt || current.value == PhotoReadiness.Ready) return
        clock?.cancel()
        clock = null
        current.value = if (online()) PhotoReadiness.Failed else PhotoReadiness.Offline
    }

    /** Google Play services cannot run the reader on this phone. */
    @Synchronized
    fun needsPlayServices() {
        clock?.cancel()
        clock = null
        current.value = PhotoReadiness.NeedsPlayServices
    }

    private fun restartClock(attempt: Int) {
        clock?.cancel()
        clock = scope.launch {
            delay(stallMillis)
            failed(attempt)
        }
    }

    /** The rule's numbers. */
    companion object {
        /** A download with no news for this long counts as failed (`spec-F.md` b5, questions.md F19). */
        const val STALL_MILLIS: Long = 60_000L
    }
}
