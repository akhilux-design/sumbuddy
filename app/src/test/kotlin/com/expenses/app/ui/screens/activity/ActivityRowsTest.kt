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
 * A payment marked as lent as a row (design/spec/v0.4.0 A 16): the cash icon, its whole amount, "Lent to Priya · UPI"
 * and "Not spending" under the amount, whatever its category or split label.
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

    @Test fun withoutItsLoanTheRowSaysLentToAFriend() {
        val item = lent.toActivityItem()
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Lent to a friend · UPI", useUnmergedTree = true).assertExists()
    }
}
