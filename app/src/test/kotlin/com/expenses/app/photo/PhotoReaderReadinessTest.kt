package com.expenses.app.photo

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Getting the photo reader ready (`spec-F.md` b5): the 60 seconds without news, and offline. */
class PhotoReaderReadinessTest {
    private var online = true

    private fun TestScope.readiness(): PhotoReaderReadiness = PhotoReaderReadiness(backgroundScope, online = { online })

    @Test fun itStartsNotStartedAndATapMayStartIt() = runTest {
        val readiness = readiness()
        assertEquals(PhotoReadiness.NotStarted, readiness.state.value)
        assertTrue(readiness.mayStart())
    }

    @Test fun sixtySecondsWithoutProgressIsFailed() = runTest {
        val readiness = readiness()
        val attempt = readiness.started()
        readiness.downloadStarting(attempt)
        assertEquals(PhotoReadiness.Downloading(null), readiness.state.value)
        advanceTimeBy(PhotoReaderReadiness.STALL_MILLIS - 1)
        runCurrent()
        assertEquals(PhotoReadiness.Downloading(null), readiness.state.value)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(PhotoReadiness.Failed, readiness.state.value)
        assertTrue("a tap tries again", readiness.mayStart())
    }

    @Test fun progressStartsTheSixtySecondsAgain() = runTest {
        val readiness = readiness()
        val attempt = readiness.started()
        readiness.downloadStarting(attempt)
        advanceTimeBy(50_000)
        readiness.progress(attempt, 42)
        advanceTimeBy(50_000)
        runCurrent()
        assertEquals(PhotoReadiness.Downloading(42), readiness.state.value)
        assertFalse("no second attempt while one is under way", readiness.mayStart())
        advanceTimeBy(10_001)
        runCurrent()
        assertEquals(PhotoReadiness.Failed, readiness.state.value)
    }

    @Test fun noInternetWhenTheDownloadStartsIsOffline() = runTest {
        online = false
        val readiness = readiness()
        val attempt = readiness.started()
        readiness.downloadStarting(attempt)
        assertEquals(PhotoReadiness.Offline, readiness.state.value)
        assertTrue(readiness.mayStart())
        // Sixty seconds later it is still offline, not failed.
        advanceTimeBy(PhotoReaderReadiness.STALL_MILLIS + 1)
        runCurrent()
        assertEquals(PhotoReadiness.Offline, readiness.state.value)
    }

    @Test fun aDownloadThatStartsOnceOnlineShowsItsProgress() = runTest {
        online = false
        val readiness = readiness()
        val attempt = readiness.started()
        readiness.downloadStarting(attempt)
        online = true
        readiness.progress(attempt, 10)
        assertEquals(PhotoReadiness.Downloading(10), readiness.state.value)
    }

    @Test fun aFailureWithoutInternetIsOfflineAndWithItFailed() = runTest {
        val readiness = readiness()
        val first = readiness.started()
        online = false
        readiness.failed(first)
        assertEquals(PhotoReadiness.Offline, readiness.state.value)
        online = true
        val second = readiness.started()
        readiness.failed(second)
        assertEquals(PhotoReadiness.Failed, readiness.state.value)
    }

    @Test fun readyStopsTheClock() = runTest {
        val readiness = readiness()
        readiness.started()
        readiness.ready()
        advanceTimeBy(PhotoReaderReadiness.STALL_MILLIS * 2)
        runCurrent()
        assertEquals(PhotoReadiness.Ready, readiness.state.value)
        assertFalse(readiness.mayStart())
    }

    @Test fun newsOfAnEarlierAttemptIsIgnored() = runTest {
        val readiness = readiness()
        val first = readiness.started()
        readiness.failed(first)
        val second = readiness.started()
        readiness.progress(first, 90)
        readiness.failed(first)
        assertEquals(PhotoReadiness.Downloading(null), readiness.state.value)
        readiness.progress(second, 30)
        assertEquals(PhotoReadiness.Downloading(30), readiness.state.value)
    }

    @Test fun withoutPlayServicesNothingStarts() = runTest {
        val readiness = readiness()
        readiness.needsPlayServices()
        assertEquals(PhotoReadiness.NeedsPlayServices, readiness.state.value)
        assertFalse(readiness.mayStart())
        advanceTimeBy(PhotoReaderReadiness.STALL_MILLIS * 2)
        runCurrent()
        assertEquals(PhotoReadiness.NeedsPlayServices, readiness.state.value)
    }

    @Test fun progressIsKeptBetweenZeroAndAHundred() = runTest {
        val readiness = readiness()
        val attempt = readiness.started()
        readiness.progress(attempt, 140)
        assertEquals(PhotoReadiness.Downloading(100), readiness.state.value)
    }
}
