package com.expenses.app.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.income.IncomeAsk
import com.expenses.app.data.income.IncomeAskEntry
import com.expenses.app.data.model.OpenCurrency
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {
    private val folder: File = Files.createTempDirectory("settings").toFile()

    @After fun deleteFolder() {
        folder.deleteRecursively()
    }

    private fun TestScope.repository() = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    )

    @Test fun defaultsBeforeOnboarding() = runTest {
        val settings = repository().settings.first()
        assertNull(settings.userName)
        assertFalse(settings.onboardingDone)
        assertNull(settings.trackingMode)
        assertNull(settings.trackingStartAt)
        assertNull(settings.lastScanAt)
        assertEquals(ThemeChoice.SYSTEM, settings.theme)
    }

    @Test fun storesEverySetting() = runTest {
        val repo = repository()
        val start = Instant.parse("2026-10-31T18:30:00Z")
        val scan = Instant.parse("2026-11-16T06:30:00Z")
        repo.setUserName("  Arjun ")
        repo.setTrackingMode(TrackingMode.SMS)
        repo.setTrackingStart(start)
        repo.setLastScan(scan)
        repo.setTheme(ThemeChoice.DARK)
        repo.completeOnboarding()

        assertEquals(
            AppSettings(
                userName = "Arjun",
                onboardingDone = true,
                trackingMode = TrackingMode.SMS,
                trackingStartAt = start,
                lastScanAt = scan,
                theme = ThemeChoice.DARK,
            ),
            repo.settings.first(),
        )

        repo.setUserName(" ")
        assertNull(repo.settings.first().userName)
    }

    /** v0.3.3 Theme switch: Light and Dark are kept by name, and following the phone can be stored again. */
    /** Quick add (spec b7): whether the tile is in Quick Settings, set by the tile itself and by Android's answer. */
    @Test fun theQuickTileFlagRoundTrips() = runTest {
        val repo = repository()
        assertFalse(repo.settings.first().quickTileAdded)
        repo.setQuickTileAdded(true)
        assertTrue(repo.settings.first().quickTileAdded)
        repo.setQuickTileAdded(false)
        assertFalse(repo.settings.first().quickTileAdded)
    }

    /** Home's note about the banks' SMS (spec b9): shown until "Got it", which is kept for good. */
    @Test fun theSmsCutNoteIsKeptDismissed() = runTest {
        val repo = repository()
        assertFalse(repo.settings.first().smsCutNoteDismissed)
        repo.dismissSmsCutNote()
        assertTrue(repo.settings.first().smsCutNoteDismissed)
    }

    @Test fun theThemeChoiceRoundTrips() = runTest {
        val repo = repository()
        for (choice in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.SYSTEM)) {
            repo.setTheme(choice)
            assertEquals(choice, repo.settings.first().theme)
        }
    }

    @Test fun whatEachThemeChoiceShows() {
        assertTrue(ThemeChoice.SYSTEM.isDark(phoneDark = true))
        assertFalse(ThemeChoice.SYSTEM.isDark(phoneDark = false))
        assertFalse(ThemeChoice.LIGHT.isDark(phoneDark = true))
        assertTrue(ThemeChoice.DARK.isDark(phoneDark = false))
    }

    /** v0.3.3 81: What's new is claimed once per version, and an older version never takes it back. */
    @Test fun whatsNewIsClaimedOncePerVersion() = runTest {
        val repo = repository()
        assertTrue(repo.claimWhatsNew(6))
        assertFalse(repo.claimWhatsNew(6))
        assertFalse(repo.claimWhatsNew(5))
        assertTrue(repo.claimWhatsNew(7))
        assertFalse(repo.claimWhatsNew(6))
    }

    /** 1.0.0 (build/keep/v1.0.0/plan-1.0.md 1.3): every new key with its default, and what each setter stores. */
    @Test fun theKeysOfVersion100StartEmptyAndRoundTrip() = runTest {
        val repo = repository()
        val fresh = repo.settings.first()
        assertFalse(fresh.paymentNotificationsOn)
        assertNull(fresh.paymentNotificationsSince)
        assertEquals(emptySet<String>(), fresh.paymentNotificationsAppsOff)
        assertNull(fresh.photoSweepDay)
        assertEquals("INR", fresh.currentCurrency)
        assertEquals(setOf("INR"), fresh.currencies)
        assertEquals(OpenCurrency.Rupees, repo.openCurrency.first())

        val on = Instant.parse("2026-12-01T06:30:00Z")
        repo.setPaymentNotificationsOn(true, on)
        repo.setPaymentNotificationsOn(false, on.plusSeconds(60))
        repo.setPaymentNotificationAppOff("com.phonepe.app", off = true, now = on)
        repo.setPaymentNotificationAppOff("in.gpay", off = true, now = on)
        repo.setPaymentNotificationAppOff("in.gpay", off = false, now = on.plusSeconds(120))
        repo.setPhotoSweepDay(LocalDate.of(2026, 12, 2))
        val read = repo.settings.first()
        assertFalse(read.paymentNotificationsOn)
        // Turning it off keeps the moment it was last turned on.
        assertEquals(on, read.paymentNotificationsSince)
        assertEquals(setOf("com.phonepe.app"), read.paymentNotificationsAppsOff)
        assertEquals(mapOf("in.gpay" to on.plusSeconds(120)), read.paymentNotificationsAppsOnSince)
        assertEquals(LocalDate.of(2026, 12, 2), read.photoSweepDay)
    }

    /**
     * spec.md edge case 11 (W3 deep review): an app switched back on reads from that moment; switching on one that was
     * on changes nothing, a second time back on moves its moment, and turning the whole feature on forgets them all.
     */
    @Test fun anAppSwitchedBackOnRemembersWhen() = runTest {
        val repo = repository()
        val on = Instant.parse("2026-12-01T06:30:00Z")
        repo.setPaymentNotificationsOn(true, on)
        assertEquals(emptyMap<String, Instant>(), repo.settings.first().paymentNotificationsAppsOnSince)

        repo.setPaymentNotificationAppOff("com.phonepe.app", off = false, now = on.plusSeconds(60))
        assertEquals(emptyMap<String, Instant>(), repo.settings.first().paymentNotificationsAppsOnSince)

        repo.setPaymentNotificationAppOff("com.google.android.gm", off = true, now = on.plusSeconds(60))
        repo.setPaymentNotificationAppOff("com.google.android.gm", off = false, now = on.plusSeconds(120))
        repo.setPaymentNotificationAppOff("com.phonepe.app", off = true, now = on.plusSeconds(180))
        repo.setPaymentNotificationAppOff("com.phonepe.app", off = false, now = on.plusSeconds(240))
        repo.setPaymentNotificationAppOff("com.google.android.gm", off = true, now = on.plusSeconds(300))
        repo.setPaymentNotificationAppOff("com.google.android.gm", off = false, now = on.plusSeconds(360))
        assertEquals(
            mapOf("com.google.android.gm" to on.plusSeconds(360), "com.phonepe.app" to on.plusSeconds(240)),
            repo.settings.first().paymentNotificationsAppsOnSince,
        )

        repo.setPaymentNotificationsOn(false, on.plusSeconds(400))
        assertEquals(2, repo.settings.first().paymentNotificationsAppsOnSince.size)
        repo.setPaymentNotificationsOn(true, on.plusSeconds(500))
        assertEquals(emptyMap<String, Instant>(), repo.settings.first().paymentNotificationsAppsOnSince)
    }

    /** spec-G.md b1: rupees are always added, and an open currency that is not added reads as rupees. */
    @Test fun theOpenCurrencyFallsBackToRupees() = runTest {
        val repo = repository()
        repo.setCurrentCurrency("USD")
        assertEquals(OpenCurrency.Rupees, repo.openCurrency.first())
        repo.setCurrencies(setOf("USD"))
        assertEquals(OpenCurrency("USD", setOf("INR", "USD")), repo.openCurrency.first())
        assertEquals(setOf("INR", "USD"), repo.settings.first().currencies)
        repo.setCurrencies(emptySet())
        assertEquals("INR", repo.settings.first().currentCurrency)
        assertEquals(setOf("INR"), repo.settings.first().currencies)
    }

    // ---- 1.0.0 part I: Home's question list (build/keep/v1.0.0/spec-I.md b3, c1) ----

    @Test fun theQuestionListKeepsNewestFirstAndEachPaymentOnce() = runTest {
        val repo = repository()
        val day = Instant.parse("2026-11-16T06:30:00Z")
        assertTrue(repo.incomeAsks.first().isEmpty())

        repo.addIncomeAsk(7, day.minusSeconds(600))
        repo.addIncomeAsk(9, day)
        repo.addIncomeAsk(7, day.minusSeconds(300))
        assertEquals(listOf(IncomeAskEntry(9, day), IncomeAskEntry(7, day.minusSeconds(300))), repo.incomeAsks.first())

        // Answered, counted or linked: it leaves. One that is not there changes nothing.
        repo.removeIncomeAsk(9)
        repo.removeIncomeAsk(1_000)
        assertEquals(listOf(7L), repo.incomeAsks.first().map { it.expenseId })
    }

    @Test fun aQuestionGoesThirtyDaysAfterTheMoneyArrived() = runTest {
        val repo = repository()
        val now = Instant.parse("2026-11-16T06:30:00Z")
        repo.addIncomeAsk(1, now.minus(IncomeAsk.KEEP).minusMillis(1))
        repo.addIncomeAsk(2, now.minus(IncomeAsk.KEEP))
        repo.addIncomeAsk(3, now)

        repo.pruneIncomeAsks(now)
        assertEquals(listOf(3L, 2L), repo.incomeAsks.first().map { it.expenseId })
        repo.pruneIncomeAsks(now.plusMillis(1))
        assertEquals(listOf(3L), repo.incomeAsks.first().map { it.expenseId })
    }

    /** W12 review, BW12-7: which row a form of Add expense was added as, for the last few forms. */
    @Test fun remembersTheLastFormsThatWereAdded() = runTest {
        val repo = repository()
        assertNull(repo.rowOfAddedForm(1_000))
        repo.rememberAddedForm(1_000, 1)
        repo.rememberAddedForm(100, 2)
        assertEquals(1L, repo.rowOfAddedForm(1_000))
        assertEquals(2L, repo.rowOfAddedForm(100))
        assertNull("a part of a moment is not that moment", repo.rowOfAddedForm(10))
        repo.rememberAddedForm(1_000, 3)
        assertEquals(3L, repo.rowOfAddedForm(1_000))
        repeat(20) { repo.rememberAddedForm(2_000L + it, 10L + it) }
        assertNull("the oldest go", repo.rowOfAddedForm(1_000))
        assertEquals(29L, repo.rowOfAddedForm(2_019))
    }
}
