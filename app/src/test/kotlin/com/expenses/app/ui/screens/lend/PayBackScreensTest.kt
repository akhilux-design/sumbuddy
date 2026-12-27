package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The words and taps of part E2's own screens (1.0.0, spec-E.md E 115 to E 120, E 107), on the
 * samples the previews show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class PayBackScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
        // Its buttons work half a second after a page opens (DoubleTapOpensOnlyTest).
        compose.mainClock.advanceTimeBy(600)
    }

    @Test fun aMatchNamesTheLenderWhyAndWhatContinueDoes() {
        val events = mutableListOf<PayBackEvent>()
        show { PayBackScreen(state = LendSamples.payBackMatch, onEvent = { events += it }) }

        compose.onNodeWithText("Lent or paid back").assertExists()
        compose.onNodeWithText("₹3,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("What was this ₹3,000 to Sneha Rao?").assertExists()
        compose.onNodeWithText("Lent to Sneha", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Money that will come back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Paying Sneha back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹3,000 still to give back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Matches what you borrowed", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("You borrowed ₹3,000 from Sneha on 2 Nov. This goes to Sneha Rao.", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("This gives back the loan in full.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Another loan or person").performClick()
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(listOf(PayBackEvent.AnotherLoan, PayBackEvent.Continue, PayBackEvent.Cancel), events)
    }

    /** 1.0.0 part A (A 16, questions.md BS8-7): a payment read from a notification says so and names the app. */
    @Test fun aPaymentReadFromANotificationNamesTheApp() {
        val gmail = PaymentApps.of(PaymentApps.GMAIL)!!
        val state = LendSamples.payBackMatch.copy(header = LendSamples.payBackMatch.header.copy(app = gmail))
        show { PayBackScreen(state = state, onEvent = {}) }

        compose.onNodeWithText("FROM A NOTIFICATION", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("FROM SMS", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(" · HDFC Bank ••4521 · Gmail", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test fun anSmsPaymentNamesNoApp() {
        show { PayBackScreen(state = LendSamples.payBackMatch, onEvent = {}) }
        compose.onNodeWithText("FROM SMS", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(" · HDFC Bank ••4521", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Gmail", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun theOtherLinesOfAMatch() {
        show { PayBackScreen(state = LendSamples.payBackSameAmount, onEvent = {}) }
        compose.onNodeWithText("Same amount", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "It matches what you still have to give back to Sneha, but the name on the SMS was unclear.",
            useUnmergedTree = true,
        ).assertExists()
    }

    /**
     * W4 review (BW4-5): a Gmail payment of ₹3,000 with no payee matching Sneha's ₹3,000 by amount says the name in the
     * notification was unclear, under its own "From a notification · Gmail" header; never "the SMS".
     */
    @Test fun sameAmountFromANotificationSpeaksOfTheNotification() {
        val gmail = PaymentApps.of(PaymentApps.GMAIL)!!
        val sample = LendSamples.payBackSameAmount
        show { PayBackScreen(state = sample.copy(header = sample.header.copy(payee = null, app = gmail)), onEvent = {}) }

        compose.onNodeWithText("FROM A NOTIFICATION", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "It matches what you still have to give back to Sneha, but the name in the notification was unclear.",
            useUnmergedTree = true,
        ).assertExists()
        compose.onNodeWithText("SMS", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    /** W4 review (BW4-5): ₹3,000 typed by hand to "Landlord" matches by amount; no message named anyone. */
    @Test fun sameAmountTypedByHandNamesNoMessage() {
        val sample = LendSamples.payBackSameAmount
        val state = sample.copy(header = sample.header.copy(account = null, payee = "Landlord", typed = true))
        show { PayBackScreen(state = state, onEvent = {}) }

        compose.onNodeWithText("ADDED BY HAND", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It matches what you still have to give back to Sneha.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("SMS", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("notification", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun lessAndOverTwoLoans() {
        show { PayBackScreen(state = LendSamples.payBackLess, onEvent = {}) }
        compose.onNodeWithContentDescription("Part repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹1,000 of this loan will still be out.", useUnmergedTree = true).assertExists()
    }

    @Test fun overTwoLoansSaysWhereEachPartGoes() {
        show { PayBackScreen(state = LendSamples.payBackTwoLoans, onEvent = {}) }
        compose.onNodeWithText("₹3,000 gives back the loan of 2 Nov. ₹1,000 goes to the loan of 10 Nov.", useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithText("₹4,000 still to give back to Sneha. This goes to Sneha Rao.", useUnmergedTree = true).assertExists()
    }

    @Test fun lentChosenHasNoLinkAndNoOutcome() {
        show { PayBackScreen(state = LendSamples.payBackLentChosen, onEvent = {}) }
        compose.onNodeWithText("Another loan or person").assertDoesNotExist()
        compose.onNodeWithText("This gives back the loan in full.", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Lent to Sneha").assertIsSelected()
        compose.onNodeWithText("Paying Sneha back").assertIsNotSelected()
    }

    @Test fun noMatchOffersAFriendEitherWay() {
        val events = mutableListOf<PayBackEvent>()
        show { PayBackScreen(state = LendSamples.payBackNoMatch, onEvent = { events += it }) }

        compose.onNodeWithText("What was this ₹450 to Raj Kumar?").assertExists()
        compose.onNodeWithText("Lent to a friend").assertIsSelected()
        compose.onNodeWithText("₹4,000 still to give back to 2 people", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Another loan or person").assertDoesNotExist()
        compose.onNodeWithText("Matches what you borrowed", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Paying a friend back").performClick()

        assertEquals(listOf<PayBackEvent>(PayBackEvent.SidePicked(PayBackSide.PAYING_BACK)), events)
    }

    @Test fun noMatchWithOneLenderAndNoPayee() {
        show { PayBackScreen(state = LendSamples.payBackNoMatchOneLender, onEvent = {}) }
        compose.onNodeWithText("₹3,000 still to give back to Sneha", useUnmergedTree = true).assertExists()
    }

    @Test fun severalMatchStartOnPayingAFriendBackAndAskWithoutAPayee() {
        show { PayBackScreen(state = LendSamples.payBackSeveralMatch, onEvent = {}) }
        compose.onNodeWithText("What was this ₹1,000?").assertExists()
        compose.onNodeWithText("Paying a friend back").assertIsSelected()
    }

    @Test fun whoListsTheLoansAndSaysChooseALoan() {
        val events = mutableListOf<PayBackEvent>()
        show { PayBackScreen(state = LendSamples.payBackWhoChosen, onEvent = { events += it }) }

        compose.onNodeWithText("Who did you pay back?").assertExists()
        compose.onNodeWithText("Sneha · ₹3,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("2 Nov · Rent share · ₹3,000 still out", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rahul · ₹1,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("16 Nov · ₹1,000 still out", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("This gives back the loan in full.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rahul · ₹1,000").performClick()
        compose.onNodeWithText("Mark as repaid").performClick()
        compose.onNodeWithContentDescription("Back").performClick()

        assertEquals(listOf(PayBackEvent.LoanPicked(22), PayBackEvent.MarkAsRepaid, PayBackEvent.StepBack), events)
    }

    @Test fun whoWithNoneChosenOrTheLoanChanged() {
        show { PayBackScreen(state = LendSamples.payBackWhoNone, onEvent = {}) }
        compose.onNodeWithText("Choose a loan.", useUnmergedTree = true).assertExists()
    }

    @Test fun whoAfterTheLoanChanged() {
        show { PayBackScreen(state = LendSamples.payBackWhoChanged, onEvent = {}) }
        compose.onNodeWithText("That loan is not open any more. Choose a loan.", useUnmergedTree = true).assertExists()
    }

    @Test fun moreThanYouOwedAsksAboutTheRest() {
        val events = mutableListOf<PayBackEvent>()
        show { PayBackScreen(state = LendSamples.payBackMoreThanYouOwed, onEvent = { events += it }) }

        compose.onNodeWithText("Paid to Sneha Rao", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹3,000 gives back the loan of 2 Nov.").assertExists()
        compose.onNodeWithText("You owed Sneha ₹3,000. What was the other ₹1,000?").assertExists()
        compose.onNodeWithText("Sneha will owe you ₹1,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("A gift or interest. It is not counted anywhere.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Choose one.", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Not a loan").performClick()
        compose.onNodeWithText("Mark as repaid").performClick()

        assertEquals(listOf(PayBackEvent.ExtraPicked(ExtraAnswer.LEAVE_OUT), PayBackEvent.MarkAsRepaid), events)
    }

    @Test fun moreThanYouOwedWithNoneChosen() {
        show { PayBackScreen(state = LendSamples.payBackMoreThanYouOwedNone, onEvent = {}) }
        compose.onNodeWithText("Choose one.", useUnmergedTree = true).assertExists()
    }

    @Test fun nothingToMarkSaysWhy() {
        show { PayBackScreen(state = LendSamples.payBackCannot, onEvent = {}) }
        compose.onNodeWithText("Nothing to mark here", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("This payment is already marked as paying back a loan.", useUnmergedTree = true).assertExists()
    }

    @Test fun nothingToMarkNamesTheCurrencyMovedTo() {
        show { PayBackScreen(state = LendSamples.payBackCannotMoved, onEvent = {}) }
        compose.onNodeWithText("This payment is marked as moved to US dollars. Take that back first (Not moved).", useUnmergedTree = true)
            .assertExists()
    }

    @Test fun paidBackInFull() {
        val events = mutableListOf<PaidBackEvent>()
        show { PaidBackScreen(state = LendSamples.gaveBackInFull, onEvent = { events += it }) }

        compose.onNodeWithText("You paid Sneha back").assertExists()
        compose.onNodeWithText("The ₹3,000 borrowed on 2 Nov is given back in full.").assertExists()
        compose.onNodeWithText("₹3,000 is left out of your November spending.").assertExists()
        compose.onNodeWithText("nothing still to give back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹0", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("See everything you lent and borrowed", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Undo").performClick()

        assertEquals(listOf(PaidBackEvent.SeeLent, PaidBackEvent.Done, PaidBackEvent.Undo), events)
    }

    @Test fun paidBackInPart() {
        show { PaidBackScreen(state = LendSamples.gaveBackPart, onEvent = {}) }
        compose.onNodeWithText("₹2,000 given back to Sneha").assertExists()
        compose.onNodeWithText("₹1,000 of the ₹3,000 borrowed on 2 Nov is still to give back.").assertExists()
        compose.onNodeWithText("₹2,000 is left out of your November spending.").assertExists()
        // The row is read without "minus" (as E 108).
        compose.onNodeWithContentDescription("Sneha, ₹1,000 still to give back").assertExists()
    }

    @Test fun paidBackWithTheRestLentOrNotCounted() {
        show { PaidBackScreen(state = LendSamples.gaveBackRestLent, onEvent = {}) }
        compose.onNodeWithText("The other ₹1,000 is now lent to Sneha.").assertExists()
        compose.onNodeWithText("₹4,000 is left out of your November spending.").assertExists()
        compose.onNodeWithText("still to come back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹1,000", useUnmergedTree = true).assertExists()
    }

    @Test fun paidBackWithTheRestNotCounted() {
        show { PaidBackScreen(state = LendSamples.gaveBackRestNotCounted, onEvent = {}) }
        compose.onNodeWithText("The other ₹1,000 is not counted anywhere.").assertExists()
        compose.onNodeWithText("nothing still to give back", useUnmergedTree = true).assertExists()
    }
}
