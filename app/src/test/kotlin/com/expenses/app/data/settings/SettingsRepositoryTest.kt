package com.expenses.app.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import java.time.Instant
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
}
