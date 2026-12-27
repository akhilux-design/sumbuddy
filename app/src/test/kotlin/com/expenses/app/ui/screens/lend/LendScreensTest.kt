package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.lend.CannotLend
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeEvent
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.payment.AddToExpensesEvent
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailEvent
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsEvent
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.split.SplitScreen
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The words and taps of part A (design/spec/README.md, "0.4.0 merged": A 00 to A 22), on the samples the previews
 * show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class LendScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
        // Its buttons work half a second after a page opens (DoubleTapOpensOnlyTest).
        compose.mainClock.advanceTimeBy(600)
    }

    @Test fun lentToAFriendListsThePeopleWithTheirLinesAndTheNoteAndWhyItIsNotCounted() {
        val events = mutableListOf<LendPaymentEvent>()
        show { LendPaymentScreen(state = LendSamples.lendForm, onEvent = { events += it }) }

        compose.onNodeWithText("Lent to a friend").assertExists()
        compose.onNodeWithText("Paid to Priya Nair").assertExists()
        compose.onNodeWithText("Who did you lend it to?").assertExists()
        compose.onNodeWithText("Matches the name on the payment", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹6,500 still to come back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Paid back everything", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not counted as spending", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Mark as lent").performClick()
        compose.onNodeWithText("Rahul", useUnmergedTree = true).performClick()

        assertEquals(listOf(LendPaymentEvent.Mark, LendPaymentEvent.PersonPicked("p:1")), events)
    }

    @Test fun aNewNameIsOfferedAsAddAndNobodyKnownSaysWhatToType() {
        show { LendPaymentScreen(state = LendSamples.lendTypingNewName, onEvent = {}) }
        compose.onNodeWithText("Add “Sneha”", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("New person", useUnmergedTree = true).assertExists()
    }

    @Test fun nobodyKnownYetHasNoPeopleOnlyALine() {
        show { LendPaymentScreen(state = LendSamples.lendNobodyYet, onEvent = {}) }
        compose.onNodeWithText("Type the name of the person you lent it to.").assertExists()
        compose.onAllNodesWithText("People", ignoreCase = true).assertCountEquals(0)
    }

    @Test fun nobodyChosenSaysSoInWords() {
        show { LendPaymentScreen(state = LendSamples.lendNobodyChosen, onEvent = {}) }
        compose.onNodeWithText("Choose who you lent it to.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("From your groups", useUnmergedTree = true).assertExists()
    }

    @Test fun nothingToMarkHereSaysWhyAndGoesBack() {
        val events = mutableListOf<LendPaymentEvent>()
        show { LendPaymentScreen(state = LendPaymentUiState.Cannot(CannotLend.SPLIT), onEvent = { events += it }) }
        compose.onNodeWithText("Nothing to mark here").assertExists()
        compose.onNodeWithText("This payment is split. Delete the split first, then mark it as lent.").assertExists()
        compose.onNodeWithText("Go back").performClick()
        assertEquals(listOf<LendPaymentEvent>(LendPaymentEvent.Back), events)
    }

    @Test fun theResultSaysWhatWasLentAndOffersDoneUndoAndTheLentList() {
        val events = mutableListOf<LoanAddedEvent>()
        show { LoanAddedScreen(state = LendSamples.loanAdded, onEvent = { events += it }) }
        compose.onNodeWithText("Lent to Priya").assertExists()
        compose.onNodeWithText("₹2,500 is left out of your November spending.").assertExists()
        compose.onNodeWithText("still to come back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹2,500", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("See everything you lent", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Done").performClick()
        assertEquals(listOf(LoanAddedEvent.SeeLent, LoanAddedEvent.Undo, LoanAddedEvent.Done), events)
    }

    @Test fun aLentPaymentsDetailSaysItIsNotCountedNamesTheLoanAndHasNotLent() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailLent, onEvent = { events += it }, canOpenLoan = true) }
        compose.onNodeWithText("Not counted: lent to a friend", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It is not spending. It comes back.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹2,500 · not repaid", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Edit").assertCountEquals(0)
        compose.onAllNodesWithText("Category", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Lent to Priya", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Not lent").performClick()
        assertEquals(listOf(ExpenseDetailEvent.OpenLoan(4), ExpenseDetailEvent.NotLent), events)
    }

    @Test fun theLoanLineFollowsTheLoan() {
        show { ExpenseDetailScreen(state = LendSamples.detailLentPartRepaid, onEvent = {}) }
        compose.onNodeWithText("₹3,000 of ₹5,000 still out", useUnmergedTree = true).assertExists()
    }

    @Test fun notLentAsksWithTheTextOfWhatThePaymentWasAndItsRepayments() {
        show { ExpenseDetailScreen(state = LendSamples.detailNotLentAsked, onEvent = {}) }
        compose.onNodeWithText("Not lent after all?").assertExists()
        compose.onNodeWithText("The loan to Priya is removed. The ₹2,500 payment waits on Home again, to add or ignore.")
            .assertExists()
        compose.onNodeWithText("Keep it").assertExists()
    }

    @Test fun notLentOfAnAddedPaymentWithARepaymentSaysBoth() {
        show { ExpenseDetailScreen(state = LendSamples.detailNotLentAskedAdded, onEvent = {}) }
        compose.onNodeWithText(
            "The loan to Rahul is removed. The ₹5,000 payment counts in November again. Its 1 repayment is removed too.",
        ).assertExists()
    }

    @Test fun anAddedPaymentOffersLentToAFriendBesideDelete() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailAdded, onEvent = { events += it }) }
        compose.onNodeWithText("Lent to a friend").performClick()
        compose.onNodeWithText("Delete expense").assertExists()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.Lend), events)
    }

    @Test fun anIgnoredPaymentOffersLentToAFriendUnderCountItAgain() {
        show { ExpenseDetailScreen(state = LendSamples.detailIgnored, onEvent = {}) }
        compose.onNodeWithText("Count it again").assertExists()
        compose.onNodeWithText("Lent to a friend").assertExists()
    }

    @Test fun homesPaymentCardHasLentToAFriend() {
        val events = mutableListOf<HomeEvent>()
        show {
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = LendSamples.homeWaiting, contentPadding = padding, onEvent = { events += it })
            }
        }
        compose.onNodeWithText("Lent to a friend").performClick()
        assertTrue(HomeEvent.LendDetectedPayment(40) in events)
    }

    @Test fun reviewsFooterHasLentReadAsLentToAFriend() {
        val events = mutableListOf<ReviewPaymentsEvent>()
        show { ReviewPaymentsScreen(state = LendSamples.reviewLendable, onEvent = { events += it }, reduceMotion = true) }
        compose.onNodeWithContentDescription("Lent to a friend").performClick()
        assertEquals(listOf<ReviewPaymentsEvent>(ReviewPaymentsEvent.Lend(40)), events)
    }

    @Test fun aCardBillPaymentOnReviewHasNoLent() {
        show {
            ReviewPaymentsScreen(
                state = LendSamples.reviewLendable.copy(card = LendSamples.reviewLendable.card.copy(lendable = false)),
                onEvent = {},
                reduceMotion = true,
            )
        }
        compose.onAllNodesWithText("Lent").assertCountEquals(0)
    }

    @Test fun allSortedCountsTheLentPayment() {
        show { ReviewPaymentsScreen(state = LendSamples.reviewSortedLent, onEvent = {}) }
        compose.onNodeWithText("Lent 1", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not counted. Listed under Lent and borrowed.", useUnmergedTree = true).assertExists()
    }

    @Test fun addToExpensesOffersLentToAFriendAndSaysWhenItWasLent() {
        val events = mutableListOf<AddToExpensesEvent>()
        show { AddToExpensesScreen(state = LendSamples.addToExpenses, onEvent = { events += it }) }
        compose.onNodeWithText("Lent to a friend").performClick()
        compose.onNodeWithText("Split it instead").assertExists()
        assertEquals(listOf<AddToExpensesEvent>(AddToExpensesEvent.Lend), events)
    }

    @Test fun addToExpensesOfALentPaymentSaysSo() {
        show { AddToExpensesScreen(state = LendSamples.addToExpensesLent, onEvent = {}) }
        compose.onNodeWithText("Already sorted").assertExists()
        compose.onNodeWithText("You marked this payment as lent.").assertExists()
        compose.onNodeWithText("See expense").assertExists()
    }

    @Test fun monthViewHasTheLentLineAndSaysWhy() {
        show { MonthScreen(state = LendSamples.monthLent) }
        compose.onNodeWithText("Lent", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹7,500", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "Left out of the month's total: a card bill is already counted, and lent money comes back.",
        ).assertExists()
    }

    @Test fun monthViewWithOnlyLentSaysOnlyThat() {
        show { MonthScreen(state = LendSamples.monthLent.copy(notCounted = emptyList())) }
        compose.onNodeWithText("Left out of the month's total: lent money comes back.").assertExists()
    }

    @Test fun splitItOfALentPaymentSaysItIsNotSplit() {
        show { SplitScreen(state = LendSamples.splitLent, onEvent = {}) }
        compose.onNodeWithText("Nothing to split here").assertExists()
        compose.onNodeWithText("This payment is marked as lent, so it is not split.").assertExists()
    }
}
