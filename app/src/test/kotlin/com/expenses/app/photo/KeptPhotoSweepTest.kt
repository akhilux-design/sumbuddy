package com.expenses.app.photo

import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestDatabase
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The sweep of photo files (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b9, b10; S15): the photo cache at every start and
 * on a new day, the kept photos once a day, expenses forgetting a kept photo whose file is gone, and the day stored only
 * once a sweep finished. On the real files ([DevicePhotoFiles] in a temporary folder) and an in-memory database; the
 * "photos" are a few made-up bytes. Now is Monday 16 Nov 2026, 15:30 in India.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class KeptPhotoSweepTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = Instant.parse("2026-11-16T10:00:00Z")
    private val clock = object : Clock() {
        var at: Instant = now
        override fun getZone(): ZoneId = this@KeptPhotoSweepTest.zone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = at
    }
    private val today = LocalDate.of(2026, 11, 16)
    private val root: File = Files.createTempDirectory("kept-photo-sweep").toFile()
    private val files = DevicePhotoFiles(
        cacheRoot = File(root, "cache"),
        filesRoot = File(root, "files"),
        io = Dispatchers.Unconfined,
        clock = clock,
        open = { null },
        uriOf = { "content://test.photos/photos/${it.name}" },
    )
    private val test = TestDatabase(clock)
    private var day: LocalDate? = null
    private val sweep = KeptPhotoSweep(
        files = files,
        namedPhotos = { test.expenses.keptPhotoNames() },
        forgetPhotos = { test.expenses.forgetPhotos(it) },
        lastDay = { day },
        rememberDay = { day = it },
        clock = clock,
    )

    private val keptDir = File(root, "files/" + DevicePhotoFiles.KEPT_FOLDER)
    private val dayAgo = now.toEpochMilli() - 24 * 60 * 60 * 1000L

    // Made-up names of kept photos.
    private val bill = "0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg"
    private val orphan = "7c1e2d3f-4a5b-4c6d-9e8f-abcdef012345.jpg"
    private val lost = "5d4c3b2a-1f0e-4d9c-8b7a-6f5e4d3c2b1a.jpg"

    @After fun clean() {
        test.close()
        root.deleteRecursively()
    }

    /** A kept photo [name] written a day ago. */
    private fun keptFile(name: String): File =
        File(keptDir.apply { mkdirs() }, name).apply { writeBytes(byteArrayOf(1, 2, 3)) }.also { it.setLastModified(dayAgo) }

    private suspend fun apollo(photo: String?): Long =
        test.expenses.addManual(61_240, "Apollo Pharmacy", Category.MEDICAL, now.minusSeconds(86_400), photoFile = photo)

    @Test fun theFirstSweepDeletesOrphansAndForgetsPhotosThatAreGone() = runTest {
        keptFile(bill)
        keptFile(orphan)
        val kept = apollo(bill)
        val missing = apollo(lost)

        assertTrue(sweep.run())

        // The orphan no expense names is deleted; the named one stays.
        assertEquals(setOf(bill), keptDir.list()!!.toSet())
        // An expense naming a file that is gone forgets it, so Expense detail never offers it.
        assertNull(test.expenses.get(missing)!!.photoFile)
        assertEquals(bill, test.expenses.get(kept)!!.photoFile)
        assertEquals(today, day)
    }

    @Test fun keptPhotosAreSweptAtMostOnceADay() = runTest {
        day = today
        keptFile(orphan)
        val missing = apollo(lost)

        assertFalse(sweep.run())

        assertTrue(File(keptDir, orphan).exists())
        assertEquals(lost, test.expenses.get(missing)!!.photoFile)

        // The next day it runs.
        day = today.minusDays(1)
        assertTrue(sweep.run())
        assertFalse(File(keptDir, orphan).exists())
        assertNull(test.expenses.get(missing)!!.photoFile)
    }

    @Test fun theCacheIsSweptAtEveryStart() = runTest {
        day = today
        val old = files.newCameraFile()!!
        files.cacheFile(old.name)!!.setLastModified(today.minusDays(1).atTime(23, 50).atZone(zone).toInstant().toEpochMilli())

        sweep.run()

        assertFalse(files.cacheFile(old.name)!!.exists())
    }

    /** A photo cache file last written at [at]. */
    private suspend fun cacheFile(at: Instant): File =
        files.cacheFile(files.newCameraFile()!!.name)!!.also { it.setLastModified(at.toEpochMilli()) }

    /**
     * W12 review, BW12-11 (BS19-1, BS26-13): the process lives on past midnight with a photo left in the cache. The app
     * coming to the front on the next day deletes it; a photo of that day stays, and the same day nothing is swept twice.
     */
    @Test fun aNewDaySweepsAgainInTheSameProcess() = runTest {
        sweep.run()
        val left = cacheFile(now)
        clock.at = now.plusSeconds(6 * 3600)
        assertFalse("the same day", sweep.runOnANewDay())
        assertTrue(left.exists())

        clock.at = now.plusSeconds(24 * 3600)
        val ofToday = cacheFile(clock.at)
        val orphan = keptFile(orphan)
        assertTrue("the kept photos of the day too", sweep.runOnANewDay())
        assertFalse(left.exists())
        assertFalse(orphan.exists())
        assertTrue("a photo of today's form", ofToday.exists())
        assertEquals(today.plusDays(1), day)

        // Written before today, but after the sweep of today: it waits for the next day, as the kept photos do.
        val late = cacheFile(now)
        assertFalse(sweep.runOnANewDay())
        assertTrue(late.exists())
        clock.at = now.plusSeconds(48 * 3600)
        sweep.runOnANewDay()
        assertFalse(late.exists())
        assertFalse(ofToday.exists())
    }

    /**
     * The photo of a split that was added goes at the next start on any day, also when the sweep before it failed; the one
     * Undo may bring back stays, and so does a photo of today whose form is not finished.
     */
    @Test fun theStartDeletesThePhotosOfAddedSplits() = runTest {
        val (split, undo, form) = List(3) { cacheFile(now) }
        files.setFinished(split.name, finished = true)
        files.setFinished(undo.name, finished = true)
        val failing = KeptPhotoSweep(
            files, { throw IllegalStateException("database closed") }, {}, { day }, { day = it }, clock, photoForUndo = { undo.name },
        )

        sweep.runOnANewDay()
        assertTrue("its page may still show in this process", split.exists())
        day = null
        assertTrue(runCatching { failing.run() }.isFailure)
        assertFalse(split.exists())
        assertTrue(undo.exists())
        assertTrue(form.exists())

        sweep.run()
        assertFalse("nobody came back", undo.exists())
        assertTrue(form.exists())
    }

    /** The start waits for the pages of an app that a person opens, however slow, and not for one nobody opens. */
    @Test fun theStartKnowsWhetherAPageCameBack() = runTest {
        val foregrounds = MutableStateFlow(0)
        assertNull("a start for a message", PhotoForms().photoForUndo(foregrounds))
        val waited = currentTime
        assertTrue("$waited ms", waited in 1_000..10_000)

        val forms = PhotoForms()
        val asked = async { forms.photoForUndo(foregrounds) }
        advanceTimeBy(1_000)
        foregrounds.value = 1
        advanceTimeBy(60_000)
        assertFalse("the pages do not show yet", asked.isCompleted)
        forms.pagesShow("photo.jpg")
        assertEquals("photo.jpg", asked.await())
        forms.pagesShow(null)
        assertNull(forms.photoForUndo(foregrounds))
    }

    /** A start whose sweep failed is made up for as the app comes to the front. */
    @Test fun aSweepThatFailedAtTheStartRunsOnTheNextReturn() = runTest {
        var broken = true
        val cache = object : PhotoFiles by files {
            override suspend fun sweepCache() {
                if (broken) throw java.io.IOException("not now")
                files.sweepCache()
            }
        }
        val sweep = KeptPhotoSweep(cache, { emptySet() }, {}, { day }, { day = it }, clock)
        val left = cacheFile(now.minusSeconds(24 * 3600))
        runCatching { sweep.run() }
        broken = false
        sweep.runOnANewDay()
        assertFalse(left.exists())
    }

    /** What the open forms say: only one that waits for its photo, or is being added, holds a sweep back, and only while open. */
    @Test fun onlyAnOpenFormThatNeedsItsPhotoIsAskedFor() {
        val forms = PhotoForms()
        assertFalse(forms.anyNeedsItsPhoto)
        var waits = false
        val one = forms.opened { waits }
        val other = forms.opened { false }
        assertFalse(forms.anyNeedsItsPhoto)
        waits = true
        assertTrue(forms.anyNeedsItsPhoto)
        other.close()
        assertTrue(forms.anyNeedsItsPhoto)
        one.close()
        assertFalse(forms.anyNeedsItsPhoto)
    }

    @Test fun aSweepThatStopsHalfWayRunsAgainAtTheNextStart() = runTest {
        val failing = KeptPhotoSweep(
            files = files,
            namedPhotos = { throw IllegalStateException("database closed") },
            forgetPhotos = {},
            lastDay = { day },
            rememberDay = { day = it },
            clock = clock,
        )
        runCatching { failing.run() }
        assertNull(day)
    }

    @Test fun aPhotoKeptInTheLastHourIsNotAnOrphanYet() = runTest {
        // Its expense may be being added while the sweep runs (BS3-13).
        keptFile(orphan).setLastModified(now.toEpochMilli() - 10 * 60 * 1000L)
        assertTrue(sweep.run())
        assertTrue(File(keptDir, orphan).exists())
    }
}
