package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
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
 * A double tap on "Mark as lent" or "Mark as borrowed": the result comes with Undo in the same place. The second tap
 * does nothing there, so the loan stays; a tap a moment later works.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the buttons are where they are on a phone
class LoanAddedDoubleTapTest {
    @get:Rule
    val compose = createComposeRule()

    private var marked by mutableStateOf(false)
    private var marks = 0
    private val events = mutableListOf<LoanAddedEvent>()

    private fun mark() {
        marks++
        marked = true
    }

    /** Taps [button] of [form] twice: the loan is made once and stays, and [title]'s buttons work a moment later. */
    private fun doubleTap(button: String, title: String, result: LoanAddedUiState, form: @Composable () -> Unit) {
        compose.setContent {
            AppTheme(dark = false) {
                if (marked) LoanAddedScreen(state = result, onEvent = { events += it }) else form()
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        for (gap in GAPS) {
            compose.runOnIdle { marked = false }
            compose.waitForIdle()
            pass(SETTLE)
            marks = 0
            val spot = spotOf(button)
            tap(spot)
            pass(gap)
            tap(spot)
            pass(SETTLE)
            assertEquals("made once, $gap ms apart", 1, marks)
            assertEquals("$button twice, $gap ms apart", emptyList<LoanAddedEvent>(), events)
            compose.onNodeWithText(title).assertExists()
        }
        tap(spotOf("Undo"))
        tap(spotOf("Done"))
        assertEquals(listOf(LoanAddedEvent.Undo, LoanAddedEvent.Done), events)
    }

    private fun spotOf(button: String): Offset =
        compose.onNode(hasText(button) and hasClickAction()).fetchSemanticsNode().boundsInRoot.center

    private fun tap(spot: Offset) = compose.onRoot().performTouchInput { click(spot) }

    private fun pass(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    @Test fun theLoanStays() = doubleTap("Mark as lent", "Lent to Priya", LendSamples.loanAdded) {
        LendPaymentScreen(state = LendSamples.lendForm, onEvent = { if (it == LendPaymentEvent.Mark) mark() })
    }

    @Test fun theBorrowedLoanStays() = doubleTap("Mark as borrowed", "Borrowed from Sneha", LendSamples.borrowedResult) {
        BorrowPaymentScreen(state = LendSamples.borrowMatches, onEvent = { if (it == BorrowPaymentEvent.Mark) mark() })
    }

    private companion object {
        /** From one tap of a double tap to the other. */
        val GAPS = listOf(100L, 200L, 350L)
        const val SETTLE = 1_000L
    }
}
