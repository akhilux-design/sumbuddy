package com.expenses.app.ui.screens.lend

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.home.HomeEvent
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.you.YouEvent
import com.expenses.app.ui.screens.you.YouScreen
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
 * The words and taps of part C (design/spec/README.md, "0.4.0 merged": C 50 to C 66), on the samples the previews
 * show, on a tall screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class LentScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
    }

    @Test fun homeShowsLentWithWhatIsStillToComeBackAndOpensIt() {
        val events = mutableListOf<HomeEvent>()
        show {
            MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                HomeScreen(state = LendSamples.homeLentCard, contentPadding = padding, onEvent = { events += it })
            }
        }
        // 1.0.0 part E3 (S13b, E 146): the label reads LENT AND BORROWED.
        compose.onNodeWithContentDescription("Lent and borrowed").assertExists()
        compose.onNodeWithText("₹7,000 still to come back").assertExists()
        compose.onNodeWithText("From 2 people").assertExists()
        compose.onNodeWithText("₹7,000 still to come back").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenLent(LoanDirection.LENT)), events)
    }

    @Test fun youHasLentToFriendsFirstUnderMore() {
        val events = mutableListOf<YouEvent>()
        show {
            MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
                YouScreen(state = LendSamples.youMoreLent, contentPadding = padding, onEvent = { events += it })
            }
        }
        compose.onNodeWithText("₹7,000 still to come back").assertExists()
        // 1.0.0 part E3 (S13b, E 148): the row is "Lent and borrowed"; with only lent money out it opens the Lent side.
        compose.onNodeWithText("Lent and borrowed").performClick()
        assertEquals(listOf<YouEvent>(YouEvent.OpenLent(LoanDirection.LENT)), events)
    }

    @Test fun lentShowsTheTotalsTheChipsAndWhoStillOwes() {
        val events = mutableListOf<LentEvent>()
        show { LentScreen(state = LendSamples.lentOpen, onEvent = { events += it }) }

        // 1.0.0 part E3 (E 128): the section is "Lent and borrowed", on its Lent side.
        compose.onNodeWithText("Lent and borrowed").assertExists()
        compose.onNodeWithText("STILL TO COME BACK", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹7,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("from 2 people", useUnmergedTree = true).assertExists()
        // The tile pair measures its tiles once more before laying them out, so each is found twice in the tree.
        compose.onAllNodesWithContentDescription("Lent in all", useUnmergedTree = true).onFirst().assertExists()
        compose.onAllNodesWithText("₹12,000", useUnmergedTree = true).onFirst().assertExists()
        compose.onAllNodesWithContentDescription("Got back", useUnmergedTree = true).onFirst().assertExists()
        compose.onAllNodesWithText("₹5,000", useUnmergedTree = true).onFirst().assertExists()
        compose.onNodeWithContentDescription("People").assertExists()
        compose.onNodeWithText("Kept on this phone only. If you uninstall the app, this list goes with it.").assertExists()

        compose.onNodeWithContentDescription("Rahul, still owes you ₹4,500, 2 loans, ₹2,000 back").performClick()
        compose.onNodeWithContentDescription("Priya, still owes you ₹2,500, 1 loan, not repaid").assertExists()
        compose.onNodeWithText("Repaid").performClick()
        compose.onNodeWithText("Add").performClick()
        assertEquals(listOf(LentEvent.OpenPerson(1), LentEvent.Filter(LentFilter.Repaid), LentEvent.AddLoan), events)
    }

    @Test fun repaidPeopleSayWhenAndAllSplitsThemUnderTwoLabels() {
        show { LentScreen(state = LendSamples.lentAll, onEvent = {}) }
        compose.onNodeWithContentDescription("Still owe you · 2").assertExists()
        compose.onNodeWithContentDescription("Paid you back · 1").assertExists()
        compose.onNodeWithContentDescription("Kiran, paid you back, 1 loan, repaid on 1 Nov").assertExists()
    }

    @Test fun withEverythingBackTheCardIsZeroAndOpenSaysNothingIsOut() {
        show { LentScreen(state = LendSamples.lentNothingOut, onEvent = {}) }
        compose.onNodeWithText("everyone has paid you back", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Nothing still out").assertExists()
        compose.onNodeWithText("Everyone has paid you back.").assertExists()
    }

    @Test fun repaidWithNobodySaysSo() {
        show { LentScreen(state = LendSamples.lentNobodyRepaid, onEvent = {}) }
        compose.onNodeWithText("Nobody has repaid yet").assertExists()
        compose.onNodeWithText("A loan shows here once it is paid back in full.").assertExists()
    }

    @Test fun nothingLentYetOffersAddALoanAndNoTotals() {
        val events = mutableListOf<LentEvent>()
        show { LentScreen(state = LentUiState.Empty(), onEvent = { events += it }) }
        compose.onNodeWithText("Nothing lent yet").assertExists()
        compose.onNodeWithText("Lent money to a friend? Mark the payment as Lent to a friend, or add it here.").assertExists()
        compose.onAllNodesWithText("Kept on this phone only. If you uninstall the app, this list goes with it.").assertCountEquals(0)
        compose.onNodeWithText("Add a loan").performClick()
        assertEquals(listOf<LentEvent>(LentEvent.AddLoan), events)
    }

    @Test fun aPersonsPageShowsWhatTheyOweTheirLoansAndRemind() {
        val events = mutableListOf<LentPersonEvent>()
        show { LentPersonScreen(state = LendSamples.personRahul, onEvent = { events += it }) }
        compose.onNodeWithText("Rahul Menon").assertExists()
        compose.onNodeWithText("RAHUL STILL OWES YOU", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("lent ₹6,500 · got back ₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Loans").assertExists()
        compose.onNodeWithContentDescription("Concert tickets, 14 Nov, ₹1,500, Not repaid").assertExists()
        compose.onNodeWithContentDescription("Bike repair, 12 Nov, ₹5,000, ₹3,000 still out").performClick()
        compose.onNodeWithText("Remind Rahul").performClick()
        compose.onNodeWithText("Add").performClick()
        assertEquals(listOf(LentPersonEvent.OpenLoan(10), LentPersonEvent.Remind, LentPersonEvent.AddLoan), events)
    }

    @Test fun someoneWhoPaidEverythingBackHasNoRemind() {
        show { LentPersonScreen(state = LendSamples.personKiran, onEvent = {}) }
        compose.onNodeWithText("KIRAN HAS PAID YOU BACK", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("1 loan · nothing still out", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Loan, 20 Oct, ₹3,000, Repaid").assertExists()
        compose.onAllNodesWithText("Remind Kiran").assertCountEquals(0)
    }

    @Test fun aLoanFromAPaymentShowsItsStateAndOpensThePayment() {
        val events = mutableListOf<LoanEvent>()
        show { LoanScreen(state = LendSamples.loanPriya, onEvent = { events += it }) }
        compose.onNodeWithText("Loan").assertExists()
        compose.onNodeWithText("Lent to Priya", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Not repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹2,500 still to come back").assertExists()
        compose.onNodeWithText("Nothing back yet").assertExists()
        compose.onNodeWithText("16 Nov 2026").assertExists()
        compose.onNodeWithText("No note").assertExists()
        compose.onNodeWithText("Nothing back yet.").assertExists()
        compose.onNodeWithContentDescription("Paid back").assertExists()
        compose.onNodeWithText("The payment · HDFC Bank ••4521").assertExists()

        compose.onNodeWithText("₹2,500 to Priya Nair").performClick()
        compose.onNodeWithText("Mark as repaid").performClick()
        compose.onNodeWithText("Add a repayment").performClick()
        compose.onNodeWithText("Remind").performClick()
        compose.onNodeWithText("Edit").performClick()
        assertEquals(
            listOf(LoanEvent.OpenPayment(40), LoanEvent.MarkRepaid, LoanEvent.AddRepayment, LoanEvent.Remind, LoanEvent.Edit),
            events,
        )
    }

    @Test fun aPartRepaidLoanListsItsRepaymentWithRemove() {
        val events = mutableListOf<LoanEvent>()
        show { LoanScreen(state = LendSamples.loanRahulPart, onEvent = { events += it }) }
        compose.onNodeWithContentDescription("Part repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹2,000 of ₹5,000 is back").assertExists()
        compose.onNodeWithContentDescription("₹2,000, 16 Nov, from SMS").assertExists()
        compose.onNodeWithContentDescription("Remove this repayment").performClick()
        assertEquals(listOf<LoanEvent>(LoanEvent.RemoveRepayment(1)), events)
    }

    @Test fun aRepaidLoanByHandHasNoFooterAndNoPaymentToOpen() {
        show { LoanScreen(state = LendSamples.loanKiran, onEvent = {}) }
        compose.onNodeWithContentDescription("Repaid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Paid back in full").assertExists()
        compose.onNodeWithText("On 1 Nov").assertExists()
        compose.onNodeWithText("Added by hand").assertExists()
        compose.onNodeWithText("No payment behind it").assertExists()
        compose.onNodeWithContentDescription("₹3,000, 1 Nov, by hand").assertExists()
        compose.onAllNodesWithText("Mark as repaid").assertCountEquals(0)
        compose.onAllNodesWithText("Remind").assertCountEquals(0)
    }

    @Test fun aLoanWhosePaymentIsGoneSaysSo() {
        val events = mutableListOf<LoanEvent>()
        show { LoanScreen(state = LendSamples.loanPaymentGone, onEvent = { events += it }) }
        compose.onNodeWithText("Payment no longer on this phone").performClick()
        compose.onNodeWithText("The loan stays as it is").assertExists()
        assertTrue(events.isEmpty())
    }
}
