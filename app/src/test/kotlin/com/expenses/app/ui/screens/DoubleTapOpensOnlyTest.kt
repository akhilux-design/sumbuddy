package com.expenses.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.expenses.app.ui.screens.grouppage.GroupPageEvent
import com.expenses.app.ui.screens.grouppage.GroupPageSamples
import com.expenses.app.ui.screens.grouppage.GroupPageScreen
import com.expenses.app.ui.screens.lend.BorrowPaymentEvent
import com.expenses.app.ui.screens.lend.BorrowPaymentScreen
import com.expenses.app.ui.screens.lend.LendPaymentEvent
import com.expenses.app.ui.screens.lend.LendPaymentScreen
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.LoanRepaidEvent
import com.expenses.app.ui.screens.lend.LoanRepaidScreen
import com.expenses.app.ui.screens.lend.PaidBackEvent
import com.expenses.app.ui.screens.lend.PaidBackScreen
import com.expenses.app.ui.screens.lend.PayBackEvent
import com.expenses.app.ui.screens.lend.PayBackScreen
import com.expenses.app.ui.screens.lend.PayBackUiState
import com.expenses.app.ui.screens.lend.RepaidMatchEvent
import com.expenses.app.ui.screens.lend.RepaidMatchScreen
import com.expenses.app.ui.screens.settle.BalanceClearedEvent
import com.expenses.app.ui.screens.settle.BalanceClearedScreen
import com.expenses.app.ui.screens.settle.MarkAsPaidEvent
import com.expenses.app.ui.screens.settle.MarkAsPaidScreen
import com.expenses.app.ui.screens.settle.PaymentMatchEvent
import com.expenses.app.ui.screens.settle.PaymentMatchScreen
import com.expenses.app.ui.screens.settle.SettleSamples
import com.expenses.app.ui.screens.settle.SettleUpEvent
import com.expenses.app.ui.screens.settle.SettleUpScreen
import com.expenses.app.ui.screens.split.SameSplitEvent
import com.expenses.app.ui.screens.split.SameSplitScreen
import com.expenses.app.ui.screens.split.SplitEvent
import com.expenses.app.ui.screens.split.SplitSamples
import com.expenses.app.ui.screens.split.SplitScreen
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A double tap on the button that opens a page only opens it: the pages whose own button is filled in and ready, and
 * lies where that button was, do nothing for their first half second. Before, the second tap marked a payment as paid,
 * split it or recorded a loan on a page nobody had seen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the buttons are where they are on a phone
class DoubleTapOpensOnlyTest {
    @get:Rule
    val compose = createComposeRule()

    private var opened by mutableStateOf(false)
    private val events = mutableListOf<Any>()

    /** Shows [page] once [opened], over [before]. */
    private fun show(before: @Composable () -> Unit = {}, page: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { if (opened) page() else before() } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun open(open: Boolean) {
        compose.runOnIdle { opened = open }
        compose.waitForIdle()
        pass(FRAMES)
    }

    private fun spotOf(button: String): Offset =
        compose.onNode(hasText(button) and hasClickAction()).fetchSemanticsNode().boundsInRoot.center

    private fun tap(spot: Offset) = compose.onRoot().performTouchInput { click(spot) }

    private fun pass(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    /** Each of [buttons] does nothing 0.1 to 0.35 seconds after [page] opens, and what it says a moment later. */
    private fun waits(vararg buttons: Pair<String, Any>, page: @Composable () -> Unit) {
        show(page = page)
        for ((button, event) in buttons) {
            for (gap in GAPS) {
                open(false)
                events.clear()
                open(true)
                pass(gap)
                tap(spotOf(button))
                assertEquals("$button, $gap ms after its page opened", emptyList<Any>(), events)
            }
            pass(SETTLE)
            tap(spotOf(button))
            assertEquals(button, listOf(event), events)
        }
    }

    /** The one the friend sees too: "Settle up" on the group page and "Mark ₹1,200 as paid" lie in the same place. */
    @Test fun settleUpTwiceOnAGroupMarksNothingAsPaid() {
        show(
            before = {
                GroupPageScreen(state = GroupPageSamples.page, onEvent = { if (it is GroupPageEvent.Settle) opened = true })
            },
        ) { MarkAsPaidScreen(state = SettleSamples.markAsPaid, onEvent = { events += it }) }
        for (gap in GAPS) {
            open(false)
            val settleUp = spotOf("Settle up")
            tap(settleUp)
            pass(gap)
            tap(settleUp)
            pass(SETTLE)
            assertEquals("Settle up twice, $gap ms apart", emptyList<Any>(), events)
        }
        val markAsPaid = compose.onNode(hasText("Mark ₹1,200 as paid") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        open(false)
        assertTrue("the two buttons lie in the same place", markAsPaid.contains(spotOf("Settle up")))
        open(true)
        pass(SETTLE)
        tap(markAsPaid.center)
        assertEquals(listOf<Any>(MarkAsPaidEvent.Confirm), events)
    }

    @Test fun settleUp() = waits("Pay ₹1,200" to SettleUpEvent.Confirm) {
        SettleUpScreen(state = SettleSamples.settleUp, onEvent = { events += it })
    }

    @Test fun splitIt() = waits("Split ₹450" to SplitEvent.Split) {
        SplitScreen(state = SplitSamples.equally, onEvent = { events += it })
    }

    @Test fun sameSplit() = waits("Save" to SameSplitEvent.Save) {
        SameSplitScreen(state = SplitSamples.sameSplit, onEvent = { events += it })
    }

    @Test fun lentToAFriend() = waits("Mark as lent" to LendPaymentEvent.Mark) {
        LendPaymentScreen(state = LendSamples.lendForm, onEvent = { events += it })
    }

    @Test fun borrowedFromAFriend() = waits("Mark as borrowed" to BorrowPaymentEvent.Mark) {
        BorrowPaymentScreen(state = LendSamples.borrowMatches, onEvent = { events += it })
    }

    @Test fun moneyReceivedForALoan() = waits(
        "Yes, mark as repaid" to RepaidMatchEvent.Yes,
        "No, something else" to RepaidMatchEvent.No,
        "Rahul lent me this" to RepaidMatchEvent.FriendLent,
    ) { RepaidMatchScreen(state = LendSamples.repaidPart, onEvent = { events += it }) }

    @Test fun moneyReceivedForAGroup() = waits("Yes, clear it" to PaymentMatchEvent.Yes, "No, something else" to PaymentMatchEvent.No) {
        PaymentMatchScreen(state = SettleSamples.paymentMatch, onEvent = { events += it })
    }

    /** "Continue" and then "Mark as repaid" in its place: the wait starts again with each step. */
    @Test fun continueTwiceOnLentOrPaidBackMarksNothing() {
        var state by mutableStateOf<PayBackUiState>(LendSamples.payBackMatch)
        opened = true
        show { PayBackScreen(state = state, onEvent = { events += it }) }
        for (gap in GAPS) {
            compose.runOnIdle { state = LendSamples.payBackMatch }
            compose.waitForIdle()
            pass(SETTLE)
            events.clear()
            tap(spotOf("Continue"))
            assertEquals(listOf<Any>(PayBackEvent.Continue), events)
            compose.runOnIdle { state = LendSamples.payBackWhoChosen }
            compose.waitForIdle()
            pass(gap)
            tap(spotOf("Mark as repaid"))
            assertEquals("Mark as repaid, $gap ms after Continue", listOf<Any>(PayBackEvent.Continue), events)
        }
        pass(SETTLE)
        tap(spotOf("Mark as repaid"))
        assertEquals(listOf<Any>(PayBackEvent.Continue, PayBackEvent.MarkAsRepaid), events)
    }

    @Test fun theResultOfARepaymentStays() = waits("Undo" to LoanRepaidEvent.Undo, "Done" to LoanRepaidEvent.Done) {
        LoanRepaidScreen(state = LendSamples.paidBackPart, onEvent = { events += it })
    }

    @Test fun theResultOfPayingBackStays() = waits("Undo" to PaidBackEvent.Undo, "Done" to PaidBackEvent.Done) {
        PaidBackScreen(state = LendSamples.gaveBackInFull, onEvent = { events += it })
    }

    @Test fun balanceClearedStays() = waits("Nice" to BalanceClearedEvent.Nice) {
        BalanceClearedScreen(state = SettleSamples.balanceCleared, onEvent = { events += it })
    }

    private companion object {
        /** From one tap of a double tap to the other. */
        val GAPS = listOf(100L, 200L, 350L)
        const val FRAMES = 34L
        const val SETTLE = 1_000L
    }
}
