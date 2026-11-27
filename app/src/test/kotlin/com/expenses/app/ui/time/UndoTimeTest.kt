package com.expenses.app.ui.time

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** How long a bar with Undo stays: about 6 seconds, and no time limit while TalkBack is on (v0.3.3 flow, lane 10). */
@RunWith(RobolectricTestRunner::class)
class UndoTimeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun aboutSixSecondsWhenNothingAsksForMore() {
        assertEquals(6_000L, undoBarMillis(context))
    }

    @Test fun noTimeLimitWhileTalkBackExploresByTouch() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)

        assertNull(undoBarMillis(context))
    }
}
