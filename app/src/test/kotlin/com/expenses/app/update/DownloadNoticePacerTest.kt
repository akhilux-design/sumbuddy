package com.expenses.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.3.3 App update, review of batch 2: the download's notification moves at most once a second, so Android (which
 * drops updates posted more than about five times a second) never drops the bar or "ready to install" after it.
 */
class DownloadNoticePacerTest {
    @Test fun aFastDownloadPostsAboutOnceASecondPlusItsFirstAndLastStep() {
        val pacer = DownloadNoticePacer()
        val total = 4_200_000L
        val step = 65_536L
        // A 4.2 MB APK on Wi-Fi: a step every 20 ms, about 65 steps in 1.3 seconds, then the last one at 100%.
        var posted = 0
        var done = 0L
        var now = 10_000L
        while (done < total) {
            done = minOf(done + step, total)
            if (pacer.allow(now, done, total)) posted++
            now += 20
        }
        // The first step, one a second later, and the first at 100%; the download's own last report at 100% waits.
        assertEquals(3, posted)
        assertFalse(pacer.allow(now, total, total))
    }

    @Test fun theFirstPostAndTheFirstAtOneHundredPercentAreNeverHeldBack() {
        val pacer = DownloadNoticePacer()
        assertTrue(pacer.allow(0, 0, 100))
        assertFalse(pacer.allow(200, 50, 100))
        assertTrue(pacer.allow(300, 100, 100))
        // More "100%" steps (a file larger than it said) are paced again.
        assertFalse(pacer.allow(400, 120, 120))
        assertTrue(pacer.allow(1_300, 130, 130))
    }

    @Test fun anUnknownTotalIsPacedAndNeverCountsAsDone() {
        val pacer = DownloadNoticePacer()
        assertTrue(pacer.allow(0, 0, 0))
        assertFalse(pacer.allow(999, 70_000, 0))
        assertTrue(pacer.allow(1_000, 140_000, 0))
    }

    @Test fun aNewDownloadStartsAfresh() {
        val pacer = DownloadNoticePacer()
        assertTrue(pacer.allow(0, 100, 100))
        pacer.reset()
        assertTrue(pacer.allow(10, 0, 100))
        assertTrue(pacer.allow(20, 100, 100))
    }
}
