package com.expenses.app.ui.screens.split

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A double tap on Split it's "Split ₹450": Split. Sorted. comes with Undo in the same place, and with Done there while
 * the split is still being read. The second tap does nothing there, so the split stays; a tap a moment later works.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the buttons are where they are on a phone
class SplitAddedDoubleTapTest {
    @get:Rule
    val compose = createComposeRule()

    /** The state of Split. Sorted., or null while Split it shows. */
    private var added by mutableStateOf<SplitAddedUiState?>(null)
    private var splits = 0
    private val events = mutableListOf<SplitAddedEvent>()

    /** Split it, and in its place [first] once "Split ₹450" is tapped. */
    private fun show(first: SplitAddedUiState) {
        compose.setContent {
            AppTheme(dark = false) {
                when (val state = added) {
                    null -> SplitScreen(
                        state = SplitSamples.equally,
                        onEvent = {
                            if (it == SplitEvent.Split) {
                                splits++
                                added = first
                            }
                        },
                    )
                    else -> SplitAddedScreen(state = state, onEvent = { events += it })
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun spotOf(button: String): Offset =
        compose.onNode(hasText(button) and hasClickAction()).fetchSemanticsNode().boundsInRoot.center

    private fun tap(spot: Offset) = compose.onRoot().performTouchInput { click(spot) }

    private fun pass(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    private fun put(state: SplitAddedUiState?) {
        compose.runOnIdle { added = state }
        compose.waitForIdle()
    }

    /** Split it again, with nothing split. */
    private fun startAgain() {
        put(null)
        pass(SETTLE)
        splits = 0
        events.clear()
    }

    @Test fun theSplitStays() {
        show(SplitSamples.added)
        for (gap in GAPS) {
            startAgain()
            val split = spotOf("Split ₹450")
            tap(split)
            pass(gap)
            tap(split)
            pass(SETTLE)
            assertEquals("made once, $gap ms apart", 1, splits)
            assertEquals("Split twice, $gap ms apart", emptyList<SplitAddedEvent>(), events)
            compose.onNodeWithText("Split. Sorted.").assertExists()
        }
        // The page has been there for a moment: its buttons work.
        tap(spotOf("Undo"))
        tap(spotOf("Done"))
        assertEquals(listOf(SplitAddedEvent.Undo, SplitAddedEvent.Done), events)
    }

    /** Done is alone, where Undo comes, until the split is read: the wait starts when Undo is there. */
    @Test fun theSplitStaysWhenItIsReadLate() {
        show(SplitAddedUiState.Loading)
        for (gap in GAPS) {
            startAgain()
            val split = spotOf("Split ₹450")
            tap(split)
            pass(gap)
            tap(split) // Done
            pass(SETTLE)
            put(SplitSamples.added)
            pass(gap)
            tap(split) // Undo
            pass(SETTLE)
            assertEquals("Split, and again $gap ms after each page", emptyList<SplitAddedEvent>(), events)
        }
        tap(spotOf("Undo"))
        assertEquals(listOf<SplitAddedEvent>(SplitAddedEvent.Undo), events)
    }

    private companion object {
        /** From one tap of a double tap to the other. */
        val GAPS = listOf(100L, 200L, 350L)
        const val SETTLE = 1_000L
    }
}
