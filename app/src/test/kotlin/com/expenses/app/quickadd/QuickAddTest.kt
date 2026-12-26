package com.expenses.app.quickadd

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.expenses.app.MainActivity
import com.expenses.app.R
import com.expenses.app.ui.nav.AppLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Quick add (spec b7; design/spec/README.md B 30 to B 40): the launcher shortcut "Add expense", which Android 13 and later
 * can add the tile with its own dialog, and what each of Android's answers to that dialog means.
 *
 * A plain [Application]: the app's own publishes the shortcut too, on a background thread as it starts. Robolectric takes
 * the old list away before it adds the new one, so a look at that moment found none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class QuickAddTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** B 30: one dynamic shortcut "Add expense", whose id does not follow the label, opening Add expense. */
    @Test fun theShortcutOpensAddExpense() {
        assertTrue(QuickAdd.publishShortcut(context))
        // Published again at the next start: still the one shortcut.
        assertTrue(QuickAdd.publishShortcut(context))

        val shortcut = ShortcutManagerCompat.getDynamicShortcuts(context).single()
        assertEquals("quick_add", shortcut.id)
        assertEquals("Add expense", shortcut.shortLabel.toString())
        assertEquals("Add expense", shortcut.longLabel.toString())
        val intent = shortcut.intent
        assertEquals(QuickAdd.ACTION_ADD_EXPENSE, intent.action)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(context.packageName, intent.component?.packageName)
        assertEquals(AppLink.AddExpense, MainActivity.linkOf(intent))
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        // W14 review, BW14-33: over the camera or the photo picker the app is brought back, never opened a second time.
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
    }

    /** The one label names the shortcut, the tile and the sentences of the Quick add sheet. */
    @Test fun theActionHasOneLabel() {
        val label = context.getString(R.string.quickadd_action_label)
        assertEquals("Add expense", label)
        assertEquals("Swipe down from the top and tap $label.", context.getString(R.string.quickadd_tile_body, label))
        assertEquals("Drag $label into your tiles", context.getString(R.string.quickadd_step_drag_title, label))
    }

    /** B 32 and B 37: Android 13 (API 33) and later have the add-tile dialog; older ones show the steps. */
    @Test fun onlyAndroid13AndLaterCanAskToAddTheTile() {
        assertFalse(QuickAdd.canRequestTileOn(26))
        assertFalse(QuickAdd.canRequestTileOn(32))
        assertTrue(QuickAdd.canRequestTileOn(33))
        assertTrue(QuickAdd.canRequestTileOn(36))
    }

    /**
     * Android's answers (`StatusBarManager`): added (2) and already added (1) mean the tile is there (B 36); not added
     * (0, also when Android refused by itself, edge case 23) and every error (1000 to 1005, and any later one) mean it
     * is not (B 38).
     */
    @Test fun eachAnswerOfTheDialogMeansAddedOrNot() {
        assertEquals(TileAnswer.Added, QuickAdd.answerOf(2))
        assertEquals(TileAnswer.Added, QuickAdd.answerOf(1))
        assertEquals(TileAnswer.NotAdded, QuickAdd.answerOf(0))
        for (error in 1000..1005) assertEquals("error $error", TileAnswer.NotAdded, QuickAdd.answerOf(error))
        assertEquals(TileAnswer.NotAdded, QuickAdd.answerOf(1006))
        assertEquals(TileAnswer.NotAdded, QuickAdd.answerOf(-1))
    }
}
