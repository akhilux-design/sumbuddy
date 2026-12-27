package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.ui.screens.payment.ExpenseDetailEvent
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The words and taps of part B (design/spec/README.md, "0.4.0 merged": B 31 to B 46), on the samples the previews
 * show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class RepaidScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
        // Its buttons work half a second after a page opens (DoubleTapOpensOnlyTest).
        compose.mainClock.advanceTimeBy(600)
    }

    @Test fun theQuestionNamesTheLoanWhyAndWhatItBecomes() {
        val events = mutableListOf<RepaidMatchEvent>()
        show { RepaidMatchScreen(state = LendSamples.repaidPart, onEvent = { events += it }) }

        compose.onNodeWithText("Money received").assertExists()
        compose.onNodeWithText("+₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Was this Rahul paying you back?").assertExists()
        compose.onNodeWithContentDescription("Money you lent").assertExists()
        compose.onNodeWithText("₹5,000 lent on 12 Nov", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹5,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The SMS says it came from Rahul Menon.", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Part repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹3,000 of this loan will still be out.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Another loan or person").performClick()
        compose.onNodeWithText("Yes, mark as repaid").performClick()
        compose.onNodeWithText("No, something else").performClick()

        assertEquals(listOf(RepaidMatchEvent.AnotherLoan, RepaidMatchEvent.Yes, RepaidMatchEvent.No), events)
    }

    /** spec-E.md b3 (W3 deep review): money in that cannot be marked as borrowed (a refund) has no "Rahul lent me this". */
    @Test fun theThirdAnswerOnlyWhereTheMoneyCanBeBorrowed() {
        var state by mutableStateOf(LendSamples.repaidPart)
        show { RepaidMatchScreen(state = state, onEvent = {}) }
        compose.onNodeWithText("Rahul lent me this").assertExists()

        state = LendSamples.repaidPart.copy(canBorrow = false)

        compose.onNodeWithText("Rahul lent me this").assertDoesNotExist()
        compose.onNodeWithText("Yes, mark as repaid").assertExists()
        compose.onNodeWithText("No, something else").assertExists()
    }

    @Test fun theOtherLinesAboveTheButtons() {
        show { RepaidMatchScreen(state = LendSamples.repaidInFull, onEvent = {}) }
        compose.onNodeWithText("It matches what Priya still owes, but the name on the SMS was unclear.", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("This repays the loan in full.", useUnmergedTree = true).assertExists()
    }

    @Test fun moreThanTheLoanAndMoreThanEverything() {
        show { RepaidMatchScreen(state = LendSamples.repaidSpread, onEvent = {}) }
        compose.onNodeWithText("₹5,000 repays the loan of 12 Nov. ₹1,000 goes to the loan of 14 Nov.", useUnmergedTree = true).assertExists()
    }

    @Test fun moreThanEverythingSaysWhatStaysMoneyIn() {
        show { RepaidMatchScreen(state = LendSamples.repaidLeftOver, onEvent = {}) }
        compose.onNodeWithText("Rahul owed ₹6,500. The other ₹500 stays as money in.", useUnmergedTree = true).assertExists()
    }

    @Test fun aLoanOrAGroupAsksWhichWithBothCards() {
        val events = mutableListOf<RepaidMatchEvent>()
        show { RepaidMatchScreen(state = LendSamples.repaidLoanOrGroup, onEvent = { events += it }) }

        compose.onNodeWithText("What was this ₹1,200 from Rahul?").assertExists()
        compose.onNodeWithText("Rahul still owes ₹6,500 of what you lent", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rahul owes you ₹1,200 there", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rahul has a loan open and owes you ₹1,200 in Flat 302.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Settling up in Flat 302", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Continue").performClick()

        assertEquals(listOf(RepaidMatchEvent.SidePicked(RepaidSide.GROUP), RepaidMatchEvent.Continue), events)
    }

    @Test fun whoPaidYouBackListsTheLoansAndSaysChooseALoan() {
        val events = mutableListOf<RepaidMatchEvent>()
        show { RepaidMatchScreen(state = LendSamples.repaidChooseNone, onEvent = { events += it }) }

        compose.onNodeWithText("Who paid you back?").assertExists()
        compose.onNodeWithText("12 Nov · Bike repair · ₹5,000 still out", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("16 Nov · ₹2,500 still out", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Choose a loan.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rahul · ₹1,500", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Mark as repaid").performClick()

        assertEquals(listOf(RepaidMatchEvent.LoanPicked(12), RepaidMatchEvent.MarkChosen), events)
    }

    @Test fun nothingToMarkGoesBack() {
        val events = mutableListOf<RepaidMatchEvent>()
        show { RepaidMatchScreen(state = LendSamples.repaidNothing, onEvent = { events += it }) }
        compose.onNodeWithText("Nothing to mark").assertExists()
        compose.onNodeWithText("No loan is open any more, or this money is already marked.").assertExists()
        compose.onNodeWithText("Go back").performClick()
        assertEquals(listOf(RepaidMatchEvent.Back), events)
    }

    @Test fun paidBackInFullAndInPart() {
        show { LoanRepaidScreen(state = LendSamples.paidBackInFull, onEvent = {}) }
        compose.onNodeWithText("Priya paid you back").assertExists()
        compose.onNodeWithText("The ₹2,500 lent on 16 Nov is repaid in full.").assertExists()
        compose.onNodeWithText("nothing still out", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹0", useUnmergedTree = true).assertExists()
    }

    @Test fun paidBackInPartSaysWhatIsStillToComeBack() {
        val events = mutableListOf<LoanRepaidEvent>()
        show { LoanRepaidScreen(state = LendSamples.paidBackPart, onEvent = { events += it }) }
        compose.onNodeWithText("₹2,000 back from Rahul").assertExists()
        compose.onNodeWithText("₹3,000 of the ₹5,000 lent on 12 Nov is still to come back.").assertExists()
        compose.onNodeWithText("+₹4,500", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Done").performClick()
        assertEquals(listOf(LoanRepaidEvent.Undo, LoanRepaidEvent.Done), events)
    }

    @Test fun moneyLeftOverIsSaid() {
        show { LoanRepaidScreen(state = LendSamples.paidBackLeftOver, onEvent = {}) }
        compose.onNodeWithText("Rahul paid you back").assertExists()
        compose.onNodeWithText("₹5,000 repays the loan of 12 Nov. ₹1,500 goes to the loan of 14 Nov.").assertExists()
        compose.onNodeWithText("The other ₹500 stays as money in.").assertExists()
    }

    @Test fun moneyInOffersMarkAsRepaid() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailMoneyInMarkable, onEvent = { events += it }) }
        compose.onNodeWithText("Mark as repaid").performClick()
        compose.onNodeWithText("Delete expense").assertExists()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.MarkRepaid), events)
    }

    @Test fun aRepaymentShowsWhoPaidAndAsksBeforeNotARepayment() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailMoneyInRepayment, onEvent = { events += it }, canOpenLoan = true) }
        compose.onNodeWithText("Rahul paid you back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹2,000 of the ₹5,000 lent on 12 Nov", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rahul paid you back", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Not a repayment").performClick()
        assertEquals(listOf(ExpenseDetailEvent.OpenLoan(11), ExpenseDetailEvent.NotRepayment), events)
    }

    @Test fun overTwoLoansTheRowOpensThePerson() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailMoneyInTwoLoans, onEvent = { events += it }, canOpenPerson = true) }
        compose.onNodeWithText("₹6,000 for 2 loans", useUnmergedTree = true).performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.OpenPerson(1)), events)
    }

    @Test fun theQuestionSaysWhatNoLongerCounts() {
        show { ExpenseDetailScreen(state = LendSamples.detailNotRepaymentAsked, onEvent = {}) }
        compose.onNodeWithText("Not a repayment?").assertExists()
        compose.onNodeWithText("The ₹2,000 no longer counts as paid back by Rahul. The money in stays in Activity.").assertExists()
        compose.onNodeWithText("Keep it").assertExists()
    }
}
