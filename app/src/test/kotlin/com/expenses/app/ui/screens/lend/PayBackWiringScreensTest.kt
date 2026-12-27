package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.activity.ActivityScreen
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
 * The words and taps of part E2 wired in (1.0.0, spec-E.md E 112 to E 114, E 121 to E 127; step S12),
 * on the samples the previews show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class PayBackWiringScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
        // Its buttons work half a second after a page or a question opens (DoubleTapAsksFirstTest).
        compose.mainClock.advanceTimeBy(600)
    }

    @Test fun homeOffersLentOrPaidBackWithTheHintInPlaceOfTheLastSplit() {
        val events = mutableListOf<HomeEvent>()
        show {
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = LendSamples.homePayBack, contentPadding = padding, onEvent = { events += it })
            }
        }
        compose.onNodeWithText("You borrowed ₹3,000 from Sneha on 2 Nov.").assertExists()
        compose.onAllNodesWithText("Lent to a friend").assertCountEquals(0)
        compose.onNodeWithText("Lent or paid back").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.PayBackDetectedPayment(50)), events)
    }

    @Test fun homeWithSeveralLoansOpenSaysWhatIsStillToGiveBack() {
        show {
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = LendSamples.homePayBackTwoLoans, contentPadding = padding)
            }
        }
        compose.onNodeWithText("₹4,000 still to give back to Sneha.").assertExists()
    }

    @Test fun reviewKeepsTheWordLentAndOpensLentOrPaidBack() {
        val events = mutableListOf<ReviewPaymentsEvent>()
        show { ReviewPaymentsScreen(state = LendSamples.reviewPayBack, onEvent = { events += it }, reduceMotion = true) }
        compose.onNodeWithText("You borrowed ₹3,000 from Sneha on 2 Nov.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Lent").performClick()
        assertTrue(events.contains(ReviewPaymentsEvent.PayBack(50)))
    }

    @Test fun addToExpensesOffersLentOrPaidBack() {
        val events = mutableListOf<AddToExpensesEvent>()
        show { AddToExpensesScreen(state = LendSamples.addToExpensesPayBack, onEvent = { events += it }) }
        compose.onNodeWithText("You borrowed ₹3,000 from Sneha on 2 Nov.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Lent or paid back").performClick()
        assertEquals(listOf<AddToExpensesEvent>(AddToExpensesEvent.PayBack), events)
    }

    @Test fun expenseDetailOfAnAddedPaymentOffersLentOrPaidBack() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailAddedPayBack, onEvent = { events += it }) }
        compose.onNodeWithText("Lent or paid back").performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.PayBack), events)
    }

    @Test fun thePaidBackPageSaysWhatItGaveBackAndAsksBeforeTakingItBack() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailGaveBack, onEvent = { events += it }, canOpenLoan = true) }
        compose.onNodeWithText("Not counted: paying back a loan", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It is not spending. What you bought with it already was.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Paid Sneha back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹3,000 of the ₹3,000 borrowed on 2 Nov", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Edit").assertCountEquals(0)
        compose.onNodeWithText("Paid Sneha back", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Not a repayment").performClick()
        assertEquals(listOf(ExpenseDetailEvent.OpenLoan(21), ExpenseDetailEvent.NotGaveBack), events)
    }

    @Test fun thePaidBackPageNamesTheRest() {
        show { ExpenseDetailScreen(state = LendSamples.detailGaveBackRestNotCounted, onEvent = {}) }
        compose.onNodeWithText("₹3,000 of the ₹3,000 borrowed on 2 Nov. The other ₹1,000 is not counted.", useUnmergedTree = true)
            .assertExists()
    }

    @Test fun thePaidBackPageListsTheRestLent() {
        show { ExpenseDetailScreen(state = LendSamples.detailGaveBackRestLent, onEvent = {}) }
        compose.onNodeWithText("Lent to Sneha", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹1,000 · not repaid", useUnmergedTree = true).assertExists()
    }

    @Test fun overTwoLoansTheRowSaysHowMany() {
        show { ExpenseDetailScreen(state = LendSamples.detailGaveBackTwoLoans, onEvent = {}) }
        compose.onNodeWithText("₹4,000 for 2 loans", useUnmergedTree = true).assertExists()
    }

    @Test fun notARepaymentSaysWhereThePaymentGoesBack() {
        val events = mutableListOf<ExpenseDetailEvent>()
        show { ExpenseDetailScreen(state = LendSamples.detailNotGaveBackAsked, onEvent = { events += it }) }
        compose.onNodeWithText("Not a repayment?").assertExists()
        compose.onNodeWithText(
            "The ₹3,000 no longer counts as given back to Sneha. The payment waits on Home again, to add or ignore.",
        ).assertExists()
        compose.onNodeWithText("Keep it").performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.DismissNotGaveBack), events)
    }

    @Test fun notARepaymentOfAnAddedPaymentWithTheRestLent() {
        show { ExpenseDetailScreen(state = LendSamples.detailNotGaveBackAskedAdded, onEvent = {}) }
        compose.onNodeWithText("The ₹3,000 no longer counts as given back to Sneha. The payment counts in November again.").assertExists()
    }

    @Test fun notARepaymentWithTheRestLentSaysThatGoesToo() {
        show { ExpenseDetailScreen(state = LendSamples.detailNotGaveBackAskedRestLent, onEvent = {}) }
        compose.onNodeWithText(
            "The ₹3,000 no longer counts as given back to Sneha. The payment waits on Home again, to add or ignore. " +
                "The ₹1,000 lent to Sneha from it is removed too.",
        ).assertExists()
    }

    @Test fun allSortedListsPaidBack() {
        show { ReviewPaymentsScreen(state = LendSamples.reviewSortedPaidBack, onEvent = {}) }
        compose.onNodeWithText("Paid back 1", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Not counted. Listed under Lent and borrowed.", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun addToExpensesOfAPaidBackPaymentSaysSo() {
        show { AddToExpensesScreen(state = LendSamples.addToExpensesPaidBack, onEvent = {}) }
        compose.onNodeWithText("Already sorted").assertExists()
        compose.onNodeWithText("You marked this payment as paying back a loan.").assertExists()
        compose.onNodeWithText("See expense").assertExists()
    }

    @Test fun splitItOfAPaidBackPaymentSaysWhy() {
        show { SplitScreen(state = LendSamples.splitPaidBack, onEvent = {}) }
        compose.onNodeWithText("This payment gives back money you borrowed, so it is not split.").assertExists()
    }

    @Test fun activityListsThePaidBackRow() {
        show {
            MainScaffold(active = MainTab.Activity, onSelect = {}) { padding ->
                ActivityScreen(state = LendSamples.activityGaveBack, contentPadding = padding)
            }
        }
        compose.onNodeWithText("Paid Sneha back · UPI", useUnmergedTree = true).assertExists()
    }

    @Test fun monthViewHasAPaidBackLineAndTheCaptionNamesIt() {
        show { MonthScreen(state = LendSamples.monthPaidBack) }
        compose.onNodeWithText("Paid back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "Left out of the month's total: a card bill is already counted, lent money comes back, and paying back a loan is not spending.",
            useUnmergedTree = true,
        ).assertExists()
    }
}
