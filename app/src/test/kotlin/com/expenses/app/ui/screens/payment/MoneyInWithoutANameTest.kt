package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Money that came in and names nobody (1.0.0; design/spec/README.md I 291c, I 284b): the From row says "No name" on every
 * page of it, never "Unknown merchant" and never its category, and so does a message to check that reports money in. A
 * payment out without a name keeps "Unknown merchant".
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1600dp-mdpi")
class MoneyInWithoutANameTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(state: ExpenseDetailUiState) = compose.setContent {
        AppTheme(dark = false) { ExpenseDetailScreen(state = state, onEvent = {}, canOpenLoan = true) }
    }

    /** [this] page with nobody named, as the app stores it (null) or as a cleared field could leave it (blank). */
    private fun ExpenseDetailUiState.Shown.unnamed(name: String? = null) = copy(details = details.copy(merchant = name))

    private fun fromSaysNoName() {
        compose.onNode(hasText("No name") and hasText("From")).assertExists()
        compose.onAllNodesWithText("Unknown merchant", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    @Test fun anIncomesPageSaysNoNameAndKeepsItsCategoryOnItsOwnRow() {
        show(IncomeSamples.detailTypedNoName)

        fromSaysNoName()
        compose.onAllNodesWithText("Pocket money").assertCountEquals(1)
    }

    @Test fun aBlankNameIsNoName() {
        show(IncomeSamples.detailTyped.unnamed(" "))
        fromSaysNoName()
    }

    @Test fun theDeleteQuestionOfAnIncomeNamesNobody() {
        show(IncomeSamples.detailTypedNoName.copy(confirmingDelete = true))
        fromSaysNoName()
    }

    @Test fun theNotIncomeQuestionNamesNobody() {
        show(IncomeSamples.detailNotIncomeAsked.unnamed().copy(notIncome = NotIncomeAsk(canStop = false)))
        fromSaysNoName()
    }

    @Test fun moneyInThatIsNotCountedSaysNoName() {
        show(IncomeSamples.detailCountable.unnamed())
        fromSaysNoName()
    }

    @Test fun aDeletedIncomeSaysNoName() {
        show(IncomeSamples.detailDeleted.unnamed())
        fromSaysNoName()
    }

    @Test fun moneyInMarkedAsBorrowedSaysNoName() {
        show(LendSamples.detailBorrowed.unnamed())
        fromSaysNoName()
    }

    @Test fun moneyInThatPaidALoanBackSaysNoName() {
        show(LendSamples.detailMoneyInRepayment.unnamed())
        fromSaysNoName()
    }

    @Test fun aPaymentOutKeepsUnknownMerchant() {
        val out = IncomeSamples.detailCountable.unnamed()
        show(out.copy(details = out.details.copy(direction = Direction.DEBIT, status = ExpenseStatus.ADDED), countable = false, borrowable = false))

        compose.onNode(hasText("Unknown merchant") and hasText("Paid to")).assertExists()
        compose.onNodeWithText("No name").assertDoesNotExist()
    }

    /** The folded rows of Needs review: a message that reports money in is saved as money in. */
    @Test fun aMessageToCheckIsNoNameOnlyWhenItReportsMoneyIn() {
        val day = LocalDate.of(2026, 11, 15)
        val items = listOf(
            ReviewEntry(1, "VM-TESTBK", "Rs 100 debited from A/c XX4521", day, 10_000),
            ReviewEntry(2, "VM-TESTBK", "Rs 200 debited from A/c XX4521", day, 20_000),
            ReviewEntry(3, "VM-TESTBK", "Rs 300 credited to A/c XX4521", day, 30_000),
        )
        compose.setContent {
            AppTheme(dark = false) {
                NeedsReviewScreen(state = NeedsReviewUiState.Shown(items = items, form = null, today = day, added = null), onEvent = {})
            }
        }

        compose.onAllNodesWithText("Unknown merchant").assertCountEquals(2)
        compose.onNode(hasText("No name") and hasText("₹300")).assertExists()
    }
}
