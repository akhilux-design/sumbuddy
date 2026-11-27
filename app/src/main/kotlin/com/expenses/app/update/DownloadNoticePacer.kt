package com.expenses.app.update

/**
 * Paces the download's notification while App update is closed. The download reports every 64 KB, often dozens of
 * times a second, and Android drops updates of a notification an app posts more than about five times a second (only
 * one at 100% gets through), so the bar moves at most once every [gapMillis]. The first post of a download and the
 * first at 100% are never held back. The bar in the app is not paced.
 *
 * @param gapMillis the least time between two posts.
 */
internal class DownloadNoticePacer(private val gapMillis: Long = GAP_MILLIS) {
    private var lastAt: Long? = null
    private var completeShown = false

    /**
     * True when the bar for [done] of [total] bytes may be posted at [now] (milliseconds of a clock that only moves
     * forward); the post is then counted.
     */
    @Synchronized
    fun allow(now: Long, done: Long, total: Long): Boolean {
        val complete = total > 0 && done >= total
        val last = lastAt
        val due = last == null || now - last >= gapMillis || (complete && !completeShown)
        if (due) {
            lastAt = now
            if (complete) completeShown = true
        }
        return due
    }

    /** A new download starts, or the last one ended: its first post goes at once. */
    @Synchronized
    fun reset() {
        lastAt = null
        completeShown = false
    }

    /** The default gap. */
    companion object {
        /** One post a second: well under Android's limit, often enough for a bar. */
        const val GAP_MILLIS: Long = 1_000
    }
}
