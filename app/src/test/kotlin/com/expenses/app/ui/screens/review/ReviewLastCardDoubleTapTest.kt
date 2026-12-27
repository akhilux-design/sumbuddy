package com.expenses.app.ui.screens.review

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
 * A double tap where the cards and All sorted take each other's place: All sorted's Undo and Done come where Add, Ignore
 * and the Add all sheet's button were, and Add and Ignore come where Undo was. The second tap lands on the same spot of
 * the screen, not on the same button, and does nothing there; a tap a moment later does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the buttons are where they are on a phone
class ReviewLastCardDoubleTapTest {
    @get:Rule
    val compose = createComposeRule()

    /** The last card, "14 of 14". */
    private val lastCard = ReviewPaymentsSamples.reviewing.copy(position = 14, cardsBehind = 0)
    private val sorted = ReviewPaymentsSamples.sorted
    private var state by mutableStateOf<ReviewPaymentsUiState>(lastCard)
    private val events = mutableListOf<ReviewPaymentsEvent>()

    private fun show(first: ReviewPaymentsUiState, reducedMotion: Boolean = false) {
        state = first
        compose.setContent {
            AppTheme(dark = false, reducedMotion = reducedMotion) {
                ReviewPaymentsScreen(
                    state = state,
                    onEvent = { event ->
                        events += event
                        // As the ViewModel does: All sorted once nothing is left, and Undo brings the last card back.
                        state = when (event) {
                            is ReviewPaymentsEvent.Decide, ReviewPaymentsEvent.ConfirmAddAll -> sorted
                            ReviewPaymentsEvent.Undo -> lastCard
                            ReviewPaymentsEvent.CancelAddAll -> ReviewPaymentsSamples.reviewing
                            else -> state
                        }
                    },
                )
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun spotOf(button: String): Offset =
        compose.onNode(hasText(button) and hasClickAction()).fetchSemanticsNode().boundsInRoot.center

    private fun tap(spot: Offset) = compose.onRoot().performTouchInput { click(spot) }

    /** Taps [spot] twice, [gap] apart, and lets the screen settle. */
    private fun doubleTap(spot: Offset, gap: Long) {
        tap(spot)
        compose.mainClock.advanceTimeBy(gap)
        tap(spot)
        compose.mainClock.advanceTimeBy(SETTLE)
    }

    /** [first] on the screen again, for longer than its buttons wait. */
    private fun startAgain(first: ReviewPaymentsUiState) {
        compose.runOnIdle { state = first }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE)
        events.clear()
    }

    @Test fun theLastCardStaysAddedOrIgnored() {
        show(lastCard)
        for ((button, decision) in listOf("Add" to ReviewDecision.Add, "Ignore" to ReviewDecision.Ignore)) {
            for (gap in GAPS) {
                startAgain(lastCard)
                doubleTap(spotOf(button), gap)
                assertEquals("$button twice, $gap ms apart", listOf(ReviewPaymentsEvent.Decide(2, decision)), events)
                compose.onNodeWithText("All sorted").assertExists()
            }
        }
        // All sorted has been there for a moment: its buttons work.
        tap(spotOf("Undo"))
        assertEquals(ReviewPaymentsEvent.Undo, events.last())
    }

    /** Undo on All sorted stands where Add and Ignore are: the card it brought back was decided again, unread. */
    @Test fun theCardUndoBringsBackStaysWaiting() {
        show(sorted)
        for (gap in GAPS) {
            startAgain(sorted)
            compose.onNodeWithText("All sorted").assertExists()
            doubleTap(spotOf("Undo"), gap)
            assertEquals("Undo twice, $gap ms apart", listOf<ReviewPaymentsEvent>(ReviewPaymentsEvent.Undo), events)
            compose.onNodeWithText("14 of 14").assertExists()
        }
        tap(spotOf("Add"))
        assertEquals(ReviewPaymentsEvent.Decide(2, ReviewDecision.Add), events.last())
    }

    @Test fun addAllIsNotTakenBack() {
        val sheet = ReviewPaymentsSamples.addAll
        show(sheet)
        val confirm = "Add all 14"
        for (gap in GAPS) {
            startAgain(sheet)
            doubleTap(spotOf(confirm), gap)
            assertEquals("$confirm twice, $gap ms apart", listOf<ReviewPaymentsEvent>(ReviewPaymentsEvent.ConfirmAddAll), events)
            compose.onNodeWithText("All sorted").assertExists()
        }
    }

    /**
     * With Android's Remove animations on, a sheet is gone at once and its Cancel was where Ignore, Lent and Add are: the
     * card under it was decided, unread.
     */
    @Test fun cancelOnASheetDecidesNoCard() {
        val sheet = ReviewPaymentsSamples.addAll
        show(sheet, reducedMotion = true)
        val cancel = compose.onNode(hasText("Cancel") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        for (part in listOf(0.1f, 0.5f, 0.9f)) {
            for (gap in GAPS) {
                startAgain(sheet)
                doubleTap(Offset(cancel.left + cancel.width * part, cancel.center.y), gap)
                assertEquals("Cancel twice at $part, $gap ms apart", listOf<ReviewPaymentsEvent>(ReviewPaymentsEvent.CancelAddAll), events)
            }
        }
        tap(spotOf("Add"))
        assertEquals(ReviewDecision.Add, (events.last() as ReviewPaymentsEvent.Decide).decision)
    }

    private companion object {
        /** From one tap of a double tap to the other. */
        val GAPS = listOf(120L, 200L, 350L)
        const val SETTLE = 1_000L
    }
}
