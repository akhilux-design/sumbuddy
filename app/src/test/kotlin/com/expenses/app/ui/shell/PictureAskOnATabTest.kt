package com.expenses.app.ui.shell

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.expenses.app.ui.components.MainTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Where the wait before the picture ask may run (1.0.0, OW-8; [PictureAskOnATab]): only while one of the tabs shows over
 * a resumed activity. The activity is also where the Add expense tile, the app's notifications and friends' links
 * arrive, and Google's sheet must not come up over a form someone is typing in, or over another app.
 */
@RunWith(RobolectricTestRunner::class)
class PictureAskOnATabTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** "shown" and "hidden", in order. */
    private val calls = mutableListOf<String>()
    private val shownOver = mutableListOf<Activity>()
    private val memory = TabMemory()
    private var onboardingDone by mutableStateOf(true)

    private fun show() {
        compose.setContent {
            PictureAskOnATab(
                onboardingDone = onboardingDone,
                memory = memory,
                onShown = {
                    calls += "shown"
                    shownOver += it
                },
                onHidden = { calls += "hidden" },
            )
        }
        compose.waitForIdle()
    }

    private fun onTop(tab: MainTab?) {
        compose.runOnIdle { memory.onTop(tab) }
        compose.waitForIdle()
    }

    @Test fun aScreenOpenedFromOutsideTheAppIsNotWhereTheWaitRuns() {
        show()
        // Before the first screen is known, nothing.
        assertEquals(emptyList<String>(), calls)

        // A cold start from the Add expense tile or a notification: Home is on top for a moment, then the form.
        onTop(MainTab.Home)
        assertEquals(listOf("shown"), calls)
        assertSame(compose.activity, shownOver.single())
        onTop(null)
        assertEquals(listOf("shown", "hidden"), calls)

        // Back on a tab: the wait may start again.
        onTop(MainTab.Home)
        assertEquals(listOf("shown", "hidden", "shown"), calls)
        // The Add tab is a form someone is typing in (1.0.0 part J): not there.
        onTop(MainTab.Add)
        assertEquals(listOf("shown", "hidden", "shown", "hidden"), calls)
        onTop(MainTab.Home)
        assertEquals(listOf("shown", "hidden", "shown", "hidden", "shown"), calls)
        // From one tab to the next is still a tab: nothing ends and nothing starts.
        onTop(MainTab.Activity)
        assertEquals(listOf("shown", "hidden", "shown", "hidden", "shown"), calls)
    }

    @Test fun leavingTheAppEndsItAndComingBackStartsItAgain() {
        memory.onTop(MainTab.Home)
        show()
        assertEquals(listOf("shown"), calls)

        // Home was pressed or the screen locked.
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.waitForIdle()
        assertEquals(listOf("shown", "hidden"), calls)

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(listOf("shown", "hidden", "shown"), calls)
    }

    @Test fun onboardingIsNotWhereTheWaitRuns() {
        onboardingDone = false
        memory.onTop(MainTab.Home)
        show()
        assertEquals(emptyList<String>(), calls)

        compose.runOnIdle { onboardingDone = true }
        compose.waitForIdle()
        assertEquals(listOf("shown"), calls)
    }
}
