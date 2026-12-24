package com.expenses.app.ui.screens.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.expenses.app.BuildConfig
import com.expenses.app.ui.icons.AppIcon
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which open announces What's new (v0.3.3 81; flow lane 09, "Suggestion 5"), and the notes of 0.3.3, 0.4.0 and 1.0.0. */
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
     * design/spec/screens/02-everyday 162: money lent to friends, with the cash, check-circle and users icons, in that
     * order.
     */
    @Test fun theNotesOf040AreTheThreeDrawn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(7, WhatsNew040.versionCode)
        assertEquals("0.4.0", WhatsNew040.versionName)
        assertEquals(
            listOf(
                "Lent to a friend" to "Mark a payment as lent. It stays out of your spending.",
                "Paid back" to "When the money comes in, mark it as repaid.",
                "Who still owes you" to "Your Lent list, on Home and under You.",
            ),
            WhatsNew040.notes.map { context.getString(it.title) to context.getString(it.body) },
        )
        assertEquals(listOf(AppIcon.Cash, AppIcon.CheckCircle, AppIcon.Users), WhatsNew040.notes.map { it.icon })
    }

    /**
     * 1.0.0's seven notes (build/keep/v1.0.0/plan-1.0.md 2.6; design/spec/v1.0.0 D 76, G 229), in the plan's order, in
     * the words the owner approved and with their icons: Income first, then what nothing else announces (money you
     * borrowed, other currencies, fill in from a photo), then Quick add, Payment notifications and the help.
     */
    @Test fun theSevenNotesOf100FollowThePlan() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(8, WhatsNew100.versionCode)
        assertEquals("1.0.0", WhatsNew100.versionName)
        assertEquals(
            listOf(
                "Income" to "Add salary or pocket money with the plus in the bar. Home shows it beside what you spent.",
                "Money you borrowed" to
                    "Mark money in as borrowed. A payment that gives it back is not spending: choose Lent or paid back on it.",
                "Other currencies" to "Spend in another currency? Add it in You > Currency. It stays apart from your rupees.",
                "Fill in from a photo" to "Take a photo of a bill or price tag on Add expense.",
                "Quick add" to "Add an expense from Quick Settings or the app icon.",
                "Payment notifications" to "Try it: payments from bank emails and app notifications.",
                "Help when Android blocks access" to "Clear steps for SMS and notification access.",
            ),
            WhatsNew100.notes.map { context.getString(it.title) to context.getString(it.body) },
        )
        assertEquals(
            listOf(
                AppIcon.Sprout,
                AppIcon.Cash,
                AppIcon.Coins,
                AppIcon.Camera,
                AppIcon.Plus,
                AppIcon.Bell,
                AppIcon.Help,
            ),
            WhatsNew100.notes.map { it.icon },
        )
        assertEquals(WhatsNew100Notes.InOrder, WhatsNew100.notes)
    }

    /**
     * This build ships 1.0.0's notes. They show on the first open of versionCode 8 after an update; until the version
     * steps up to 1.0.0 (still 7, 0.4.0) they are neither shown nor claimed.
     */
    @Test fun thisBuildShipsTheNotesOf100() = runTest {
        assertSame(WhatsNew100, ShippedWhatsNew)
        assertTrue(BuildConfig.VERSION_CODE <= WhatsNew100.versionCode)

        assertNull(announce(notes = ShippedWhatsNew, installed = 7))
        assertTrue(claimed.isEmpty())
        assertSame(WhatsNew100, announce(notes = ShippedWhatsNew, installed = 8))
        assertNull(announce(notes = WhatsNew040, installed = 8))
    }

    /**
     * The notes are short and plain: they never lead with SMS and never name Plus or anything paid (the "plus in the
     * bar", in small letters, is the Add tab's sign). And a release must ship notes for itself or none: notes left for
     * an older version would never show.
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
            assertFalse("\"$line\" names Plus", Regex("\\bP(?i:lus)\\b").containsMatchIn(line))
            assertFalse("\"$line\" names a price", Regex("₹|\\bpaid plan\\b|\\bsubscri", RegexOption.IGNORE_CASE).containsMatchIn(line))
        }
    }
}
