package com.expenses.app.ui.screens.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.expenses.app.BuildConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which open announces What's new (v0.3.3 81; flow lane 09, "Suggestion 5"), and the notes 0.3.3 ships. */
@RunWith(RobolectricTestRunner::class)
class WhatsNewTest {
    /** The versions claimed, as `SettingsRepository.claimWhatsNew` keeps them. */
    private val claimed = mutableListOf<Int>()
    private val claim: suspend (Int) -> Boolean = { code ->
        val first = claimed.none { it >= code }
        if (first) claimed += code
        first
    }

    private suspend fun announce(notes: WhatsNew? = WhatsNew033, installed: Int = 6, updated: Boolean = true) =
        whatsNewToAnnounce(notes, installed, updated = { updated }, claim = claim)

    @Test fun theFirstOpenAfterAnUpdateAnnouncesTheNotes() = runTest {
        assertSame(WhatsNew033, announce())
        assertEquals(listOf(6), claimed)
    }

    @Test fun theyAreAnnouncedOnce() = runTest {
        announce()

        assertNull(announce())
    }

    @Test fun aFreshInstallSaysNothingAndAReinstallOfTheSameVersionLater() = runTest {
        assertNull(announce(updated = false))
        assertEquals(listOf(6), claimed)

        // The same version installed again over it: Android calls that an update, but nothing is new.
        assertNull(announce(updated = true))
    }

    @Test fun notesForAnotherVersionAreNeverShownNorClaimed() = runTest {
        assertNull(announce(installed = 7))
        assertNull(announce(installed = 5))
        assertTrue(claimed.isEmpty())
    }

    @Test fun aBuildWithoutNotesSaysNothing() = runTest {
        assertNull(announce(notes = null))
        assertNull(announce(notes = WhatsNew033.copy(notes = emptyList())))
        assertTrue(claimed.isEmpty())
    }

    @Test fun theNotesOf033AreTheThreeDrawn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(6, WhatsNew033.versionCode)
        assertEquals("0.3.3", WhatsNew033.versionName)
        assertEquals(
            listOf(
                "Statistics" to "By category, people and time.",
                "Light or dark" to "Switch with the round button on You.",
                "Card bills marked as paid" to "By the payment, or with one tap.",
            ),
            WhatsNew033.notes.map { context.getString(it.title) to context.getString(it.body) },
        )
    }

    /**
     * The notes are short and plain: they never lead with SMS and never name Plus or anything paid. And a release must
     * ship notes for itself or none: notes left for an older version would never show.
     */
    @Test fun theShippedNotesFollowTheRules() {
        val notes = ShippedWhatsNew ?: return
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(
            "write What's new for versionCode ${BuildConfig.VERSION_CODE}, or set ShippedWhatsNew to null",
            notes.versionCode >= BuildConfig.VERSION_CODE,
        )
        val lines = notes.notes.flatMap { listOf(context.getString(it.title), context.getString(it.body)) }
        assertFalse("the first note leads with SMS", lines.first().contains("SMS", ignoreCase = true))
        lines.forEach { line ->
            assertFalse("\"$line\" names Plus", Regex("\\bplus\\b", RegexOption.IGNORE_CASE).containsMatchIn(line))
            assertFalse("\"$line\" names a price", Regex("₹|\\bpaid plan\\b|\\bsubscri", RegexOption.IGNORE_CASE).containsMatchIn(line))
        }
    }
}
