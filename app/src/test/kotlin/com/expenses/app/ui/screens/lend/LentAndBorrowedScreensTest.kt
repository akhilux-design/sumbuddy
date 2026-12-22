package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 128 to E 145, E 149, accessibility): the words and taps of Lent and
 * borrowed, the person page both ways, a borrowed loan's page and the loan forms with a side, on the samples the
 * previews show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class LentAndBorrowedScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
    }

    @Test fun theSectionIsLentAndBorrowedAndTheToggleSwitchesTheSide() {
        val events = mutableListOf<LentEvent>()
        show { LentScreen(state = LendSamples.lentSideLent, onEvent = { events += it }) }
        compose.onNodeWithText("Lent and borrowed").assertExists()
        compose.onNodeWithText("Lent").assertIsSelected()
        compose.onNodeWithText("Borrowed").assertIsNotSelected()
        compose.onNodeWithText("Borrowed").performClick()
        assertEquals(listOf<LentEvent>(LentEvent.Side(LoanDirection.BORROWED)), events)
    }

    @Test fun theBorrowedSideSaysWhatIsStillToGiveBackAndToWhom() {
        val events = mutableListOf<LentEvent>()
        show { LentScreen(state = LendSamples.borrowedOpen, onEvent = { events += it }) }
        compose.onNodeWithText("Borrowed").assertIsSelected()
        compose.onNodeWithText("STILL TO GIVE BACK", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹4,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("to 2 people", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithContentDescription("Borrowed", useUnmergedTree = true).onFirst().assertExists()
        // The owner chose "Borrowed" over "Borrowed in all" (BW6-7): one line, its amount level with Gave back's.
        compose.onAllNodesWithContentDescription("in all", substring = true, ignoreCase = true, useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Gave back", useUnmergedTree = true).onFirst().assertExists()
        // Read "still to give back", never "minus".
        compose.onNodeWithContentDescription("Sneha, still to give back ₹3,000, 1 loan, nothing given back").performClick()
        compose.onNodeWithText("-₹3,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Add").performClick()
        assertEquals(listOf(LentEvent.OpenPerson(4), LentEvent.AddLoan), events)
    }

    @Test fun allOnTheBorrowedSideSplitsTheLendersUnderTheirOwnLabels() {
        show { LentScreen(state = LendSamples.borrowedAll, onEvent = {}) }
        compose.onNodeWithContentDescription("Still to give back · 2").assertExists()
        compose.onNodeWithContentDescription("Given back · 1").assertExists()
        compose.onNodeWithContentDescription("Vikram, given back in full, 1 loan, given back on 1 Nov").assertExists()
    }

    @Test fun theBorrowedSidesEmptyStatesHaveTheirOwnWords() {
        show { LentScreen(state = LendSamples.borrowedNothingOut, onEvent = {}) }
        compose.onNodeWithText("you have given everything back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Nothing still to give back").assertExists()
    }

    @Test fun nothingBorrowedYetOffersAddALoan() {
        val events = mutableListOf<LentEvent>()
        show { LentScreen(state = LendSamples.borrowedEmpty, onEvent = { events += it }) }
        compose.onNodeWithText("Nothing borrowed yet").assertExists()
        compose.onNodeWithText("Borrowed money from a friend? Open the money in and tap Borrowed from a friend, or add it here.").assertExists()
        compose.onAllNodesWithText("Kept on this phone only. If you uninstall the app, this list goes with it.").assertCountEquals(0)
        compose.onNodeWithText("Add a loan").performClick()
        assertEquals(listOf<LentEvent>(LentEvent.AddLoan), events)
    }

    @Test fun someoneOnlyBorrowedFromHasThePinkCardAndNoRemind() {
        show { LentPersonScreen(state = LendSamples.personSneha, onEvent = {}) }
        compose.onNodeWithText("STILL TO GIVE BACK TO SNEHA", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("borrowed ₹3,000 · nothing given back", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Remind Sneha").assertCountEquals(0)
    }

    @Test fun lentToAndBorrowedFromHasTwoTilesTheOverallLineAndBothLists() {
        val events = mutableListOf<LentPersonEvent>()
        show { LentPersonScreen(state = LendSamples.personRahulBothWays, onEvent = { events += it }) }
        compose.onAllNodesWithContentDescription("To come back", useUnmergedTree = true).onFirst().assertExists()
        compose.onAllNodesWithContentDescription("To give back", useUnmergedTree = true).onFirst().assertExists()
        compose.onNodeWithText("Overall, Rahul owes you ₹3,500").assertExists()
        compose.onNodeWithContentDescription("Lent to Rahul").assertExists()
        compose.onNodeWithContentDescription("Borrowed from Rahul").assertExists()
        compose.onNodeWithText("Remind Rahul").performClick()
        assertEquals(listOf<LentPersonEvent>(LentPersonEvent.Remind), events)
    }

    @Test fun theOverallLineSaysWhichWayOrEven() {
        show { LentPersonScreen(state = LendSamples.personRahulMoreToGive, onEvent = {}) }
        compose.onNodeWithText("Overall, ₹500 to give back to Rahul").assertExists()
    }

    @Test fun everythingGivenBackIsTheGreyCard() {
        show { LentPersonScreen(state = LendSamples.personVikram, onEvent = {}) }
        compose.onNodeWithText("YOU HAVE PAID VIKRAM BACK", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("1 loan · nothing still to give back", useUnmergedTree = true).assertExists()
    }

    @Test fun aBorrowedLoansPageNamesItsMoneyInAndHasNoRemind() {
        val events = mutableListOf<LoanEvent>()
        show { LoanScreen(state = LendSamples.loanSneha, onEvent = { events += it }) }
        compose.onNodeWithText("Borrowed from Sneha", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹3,000 still to give back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Borrowed on", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The money in · HDFC Bank ••4521", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Nothing given back yet.").assertExists()
        compose.onAllNodesWithText("Remind").assertCountEquals(0)
        compose.onNodeWithText("Add a repayment").performClick()
        assertEquals(listOf<LoanEvent>(LoanEvent.AddRepayment), events)
    }

    @Test fun markAsRepaidOnABorrowedLoanCarriesTheWarning() {
        show { LoanScreen(state = LendSamples.loanSnehaMarkRepaidAsked, onEvent = {}) }
        compose.onNodeWithText("You gave Sneha back the ₹3,000 still out. You can take this back on the loan.").assertExists()
        compose.onNodeWithText(
            "Gave it back by UPI or from your bank? Mark that payment with Lent or paid back instead, so it is not counted as spending.",
        ).assertExists()
    }

    @Test fun addARepaymentOnABorrowedLoanCarriesTheWarning() {
        show { LoanScreen(state = LendSamples.loanSnehaAddRepayment, onEvent = {}) }
        compose.onNodeWithText("Sneha · ₹3,000 still to give back").assertExists()
        compose.onNodeWithText(
            "Gave it back by UPI or from your bank? Mark that payment with Lent or paid back instead, so it is not counted as spending.",
        ).assertExists()
    }

    @Test fun removingAPaymentsPartSaysWhatHappensToThePayment() {
        show { LoanScreen(state = LendSamples.loanSnehaRemoveAsked, onEvent = {}) }
        compose.onNodeWithText("₹2,000 goes back to still to give back. The ₹2,000 payment to Sneha Rao counts in November again.").assertExists()
    }

    @Test fun removingAPaymentsPartOverTwoLoansWithTheRestLentSaysAll() {
        show { LoanScreen(state = LendSamples.loanSnehaRemoveAskedWaiting, onEvent = {}) }
        compose.onNodeWithText(
            "₹2,000 goes back to still to give back. The ₹2,000 payment to Sneha Rao waits on Home again, to add or ignore. " +
                "It also comes off the loan of 10 Nov. The ₹1,000 lent to Sneha from it is removed too.",
        ).assertExists()
    }

    @Test fun aRepaymentFromAPaymentIsReadFromAPayment() {
        show { LoanScreen(state = LendSamples.loanSnehaPart, onEvent = {}) }
        compose.onNodeWithContentDescription("₹2,000, 16 Nov, from a payment").assertExists()
        compose.onNodeWithText("₹2,000 of ₹3,000 is given back", useUnmergedTree = true).assertExists()
    }

    @Test fun theLentExtraOfAPayingBackPaymentOpensThatPayment() {
        val events = mutableListOf<LoanEvent>()
        show { LoanScreen(state = LendSamples.loanRestLent, onEvent = { events += it }) }
        compose.onNodeWithText("₹4,000 to Sneha Rao", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Paid back more than you owed · HDFC Bank ••4521", useUnmergedTree = true).performClick()
        assertEquals(listOf<LoanEvent>(LoanEvent.OpenPayment(42)), events)
    }

    @Test fun addALoanOnBorrowedAsksWhoItWasBorrowedFromAndOffersTheMoneyIn() {
        val events = mutableListOf<LoanFormEvent>()
        show { AddLoanScreen(state = LendSamples.addLoanBorrowed, onEvent = { events += it }, focusAmount = false) }
        compose.onNodeWithText("Who did you borrow it from?").assertExists()
        compose.onNodeWithText("Giving it back is not counted as spending. Spent it in cash? Add that spending by hand.").assertExists()
        compose.onNodeWithText("Came into your bank?", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Lent").performClick()
        assertEquals(listOf(LoanFormEvent.OpenMoneyIn, LoanFormEvent.Side(LoanDirection.LENT)), events)
    }

    @Test fun theMoneyInSheetListsTheMoneyInAndAPickOpensIt() {
        val events = mutableListOf<LoanFormEvent>()
        show { AddLoanScreen(state = LendSamples.addLoanMoneyIn, onEvent = { events += it }, focusAmount = false) }
        compose.onNodeWithText("Money in of the last 30 days, not yet linked to a loan.").assertExists()
        compose.onNodeWithText("+₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Ankit Jain", useUnmergedTree = true).performClick()
        assertTrue(LoanFormEvent.MoneyInPicked(50) in events)
    }

    @Test fun aLockedSideIsReadWithItsReasonAndDoesNotMove() {
        val events = mutableListOf<LoanFormEvent>()
        show { EditLoanScreen(state = LendSamples.editLoanVikramLocked, onEvent = { events += it }) }
        val reason = "This loan has a repayment from a payment. Remove it first to change the side."
        compose.onNodeWithContentDescription("Borrowed, selected, locked. $reason").performClick()
        // The line under the toggle is read once, with the toggle, not again on its own.
        compose.onAllNodesWithText(reason, useUnmergedTree = true).assertCountEquals(0)
        assertTrue(events.none { it is LoanFormEvent.Side })
    }

    @Test fun deletingABorrowedLoanByHandSaysWhatHappensToThePayment() {
        show { EditLoanScreen(state = LendSamples.editLoanVikramDeleteAsked, onEvent = {}) }
        compose.onNodeWithText(
            "The ₹1,500 borrowed from Vikram on 25 Oct is removed from Lent and borrowed. Its 1 repayment is removed too. " +
                "The ₹1,500 payment to Vikram Shah counts in November again. This cannot be undone.",
        ).assertExists()
    }

    @Test fun editLoanFromMoneyInSaysTheAmountComesFromTheMoneyIn() {
        show { EditLoanScreen(state = LendSamples.editLoanSnehaMoneyIn, onEvent = {}) }
        compose.onNodeWithText("2 Nov · HDFC Bank ••4521. The amount and date come from the money in.", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Borrowed").assertCountEquals(0)
    }

    @Test fun theLentExtraSaysItStaysLentAndItsDeleteSaysThePaymentStaysMarked() {
        show { EditLoanScreen(state = LendSamples.editLoanRestLentDeleteAsked, onEvent = {}) }
        compose.onNodeWithText("This loan came from paying Sneha back. It stays lent.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "The ₹1,000 lent to Sneha on 16 Nov is removed from Lent and borrowed. The payment stays marked as paying back, " +
                "so the ₹1,000 is not counted anywhere. This cannot be undone.",
        ).assertExists()
    }
}
