package com.expenses.app.ui.screens.activity

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.LendLabel
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A payment marked as lent as a row (design/spec/screens/02-everyday 274): the cash icon, its whole amount, "Lent to
 * Priya · UPI" and "Not spending" under the amount, whatever its category or split label. Money in that paid a loan
 * back: "Rahul paid you back · UPI", "+₹2,000", "Not spending".
 */
@RunWith(RobolectricTestRunner::class)
class ActivityRowsTest {
    @get:Rule
    val compose = createComposeRule()

    private val lent = ExpenseWithAccount(
        expense = Expense(
            id = 7, amountMinor = 250_000, direction = Direction.DEBIT, counterparty = "Priya Nair", category = Category.FOOD,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.LENT, paidWith = PaidWith.UPI,
            myShareMinor = 250_000,
        ),
        account = null,
    )

    private val label = LendLabel.Lent(
        personId = 1, name = "Priya Nair", shortName = "Priya", loanId = 3, status = LoanStatus.NOT_REPAID, outMinor = 250_000,
    )

    @Test fun aLentPaymentIsALentRowNamingItsFriend() {
        val item = lent.toActivityItem(lendLabels = mapOf(7L to label))
        assertEquals(
            ActivityItem(
                id = ActivityItemId.Expense(7),
                title = "Priya Nair",
                icon = AppIcon.Cash,
                amountPaise = 250_000,
                detail = ActivityItemDetail.Lent("Priya", PaidWithLabel.Method(PaidWith.UPI)),
            ),
            item,
        )
    }

    @Test fun beforeItsLoanIsReadItSaysLentToAFriend() {
        assertEquals(ActivityItemDetail.Lent(null, PaidWithLabel.Method(PaidWith.UPI)), lent.toActivityItem().detail)
    }

    @Test fun theRowSaysLentToPriyaAndNotSpending() {
        val item = lent.toActivityItem(lendLabels = mapOf(7L to label))
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Lent to Priya · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹2,500", useUnmergedTree = true).assertExists()
    }

    private val moneyIn = ExpenseWithAccount(
        expense = Expense(
            id = 8, amountMinor = 200_000, direction = Direction.CREDIT, counterparty = "Rahul Menon", category = Category.OTHER,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
            myShareMinor = 200_000,
        ),
        account = null,
    )

    private val paidBack = LendLabel.PaidBack(personId = 2, name = "Rahul Menon", shortName = "Rahul", loanIds = listOf(5), amountMinor = 200_000)

    @Test fun moneyInThatPaidALoanBackIsAPaidBackRowWithTheCashIcon() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to paidBack))
        assertEquals(ActivityItemDetail.PaidBack("Rahul", PaidWithLabel.Method(PaidWith.UPI)), item.detail)
        assertEquals(AppIcon.Cash, item.icon)
        assertEquals(200_000L, item.amountPaise)
        // Plain money in stays as it was.
        assertEquals(ActivityItemDetail.MoneyIn(PaidWithLabel.Method(PaidWith.UPI)), moneyIn.toActivityItem().detail)
    }

    @Test fun thePaidBackRowSaysWhoPaidAndNotSpending() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to paidBack))
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Rahul paid you back · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
    }

    @Test fun withoutItsLoanTheRowSaysLentToAFriend() {
        val item = lent.toActivityItem()
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Lent to a friend · UPI", useUnmergedTree = true).assertExists()
    }

    // ---- 1.0.0 part E1 (spec-E.md b1, b11): money in marked as borrowed. ----

    private val borrowedLabel = LendLabel.Borrowed(personId = 4, name = "Sneha Rao", shortName = "Sneha", loanId = 9, note = "Rent share")

    @Test fun moneyInMarkedAsBorrowedIsABorrowedRowWithTheCashIcon() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to borrowedLabel))
        assertEquals(ActivityItemDetail.Borrowed("Sneha", PaidWithLabel.Method(PaidWith.UPI)), item.detail)
        assertEquals(AppIcon.Cash, item.icon)
        assertEquals(200_000L, item.amountPaise)
    }

    @Test fun theBorrowedRowSaysFromWhomAndNotSpending() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to borrowedLabel))
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Borrowed from Sneha · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
    }
}
