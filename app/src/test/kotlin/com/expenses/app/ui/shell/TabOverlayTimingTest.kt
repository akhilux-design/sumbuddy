package com.expenses.app.ui.shell

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.SmsCutNoteSamples
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A tab's sheet opens whenever its screen changed before: on some starts Home's What's new and the note about fewer SMS
 * were set as open and never drawn, until the person changed the tab. It happened when the screen appeared and changed
 * once more in the very next frame, as Home does when its What's new bar comes right after its numbers. The frames are
 * stepped by hand, and the change comes after every one of the first few in turn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp", application = Application::class)
class TabOverlayTimingTest {
    @get:Rule val compose = createComposeRule()

    /** Says [change] to the screen at once, as a view model's new state does. */
    private fun change(change: () -> Unit) = compose.runOnUiThread {
        change()
        Snapshot.sendApplyNotifications()
    }

    /** What [frames] frames draw. */
    private fun frames(frames: Int) = repeat(frames) {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    /**
     * A tab whose [screen] draws the state it is given. It appears with [first] and changes to [second] some frames later;
     * then each of [sheets] opens in turn, a state with the words only its sheet has, and between two it is [second]
     * again. Which sheets did not show, for each number of frames from none to [FRAMES].
     */
    private fun <T : Any> missing(reduced: Boolean, first: T, second: T, sheets: List<Pair<T, String>>, screen: @Composable (T) -> Unit): List<String> {
        var start by mutableIntStateOf(-1)
        var state by mutableStateOf<T?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(start) {
                AppTheme(dark = false, reducedMotion = reduced) {
                    MainScaffold(active = MainTab.Home, onSelect = {}) { state?.let { screen(it) } }
                }
            }
        }
        return (0..FRAMES).flatMap { count ->
            change {
                start = count
                state = null
            }
            frames(SETTLED)
            change { state = first }
            frames(count)
            change { state = second }
            frames(SETTLED)
            sheets.filter { (sheet, words) ->
                change { state = sheet }
                frames(SETTLED)
                val shown = compose.onAllNodesWithText(words).fetchSemanticsNodes().isNotEmpty()
                change { state = second }
                frames(SETTLED)
                !shown
            }.map { (_, words) -> "\"$words\" after $count frames" }
        }
    }

    private fun homesSheetsOpen(reduced: Boolean) {
        val home = SmsCutNoteSamples.homeAfterUpdate
        val whatsNew = SmsCutNoteSamples.whatsNewSheet to "What's new in 1.0.0"
        val note = home.copy(note = SmsCutNoteSamples.sheet.note) to "HEADS UP"
        assertEquals(emptyList<String>(), missing(reduced, SmsCutNoteSamples.home, home, listOf(whatsNew, note)) { HomeScreen(state = it) })
    }

    @Test fun homesSheetsOpenHoweverSoonTheScreenChangedAgain() = homesSheetsOpen(reduced = false)

    @Test fun homesSheetsOpenWithRemoveAnimationsOn() = homesSheetsOpen(reduced = true)

    /** The same for any tab: You's sheets and the photo sheet of Add use the same overlay. */
    @Test fun anyTabsSheetOpensAndFollowsItsScreen() {
        val sheets = listOf("sheet one" to "Open: sheet one", "sheet two" to "Open: sheet two")
        val missing = missing(reduced = false, "page", "changed page", sheets) { state ->
            Text("The $state")
            TabOverlay(modal = state.startsWith("sheet")) { if (state.startsWith("sheet")) Text("Open: $state") }
        }
        assertEquals(emptyList<String>(), missing)
    }

    private companion object {
        /** More frames than a tab's screen and its overlay take to appear. */
        const val FRAMES = 4

        /** Frames until a sheet has come in or gone: about a second. */
        const val SETTLED = 60
    }
}
