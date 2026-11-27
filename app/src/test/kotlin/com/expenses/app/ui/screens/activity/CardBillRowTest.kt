package com.expenses.app.ui.screens.activity

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A payment in the Card bill category is listed with "Not counted" under its amount (v0.3.3 17), in words, wherever
 * rows are listed (Activity, Home, Month view): it is not spending.
 */
@RunWith(RobolectricTestRunner::class)
class CardBillRowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun row(category: Category, status: ExpenseStatus = ExpenseStatus.ADDED, scope: ExpenseScope = ExpenseScope.ME) =
        ExpenseWithAccount(
            expense = Expense(
                id = 7,
                amountMinor = 2_430_000,
                direction = Direction.DEBIT,
                counterparty = "HDFC Millennia",
                category = category,
                occurredAt = Instant.parse("2026-11-18T04:35:00Z"),
                source = ExpenseSource.SMS,
                status = status,
                paidWith = PaidWith.UPI,
                scope = scope,
            ),
            account = null,
        )

    @Test fun aCardBillPaymentIsNotCounted() {
        val item = row(Category.CARD_BILL).toActivityItem()
        assertEquals(ActivityItemDetail.CardBill(Category.CARD_BILL, PaidWithLabel.Method(PaidWith.UPI)), item.detail)
        assertEquals(AppIcon.Card, item.icon)
        // Tagged Family, it is still not counted: it never goes to the family month.
        assertEquals(item.detail, row(Category.CARD_BILL, scope = ExpenseScope.FAMILY).toActivityItem().detail)
    }

    @Test fun anIgnoredCardBillPaymentSaysIgnoredAndOtherCategoriesStayAsTheyWere() {
        assertEquals(ActivityItemDetail.Ignored(Category.CARD_BILL, PaidWithLabel.Method(PaidWith.UPI)), row(Category.CARD_BILL, ExpenseStatus.IGNORED).toActivityItem().detail)
        assertEquals(ActivityItemDetail.Personal(Category.MEDICAL, PaidWithLabel.Method(PaidWith.UPI)), row(Category.MEDICAL).toActivityItem().detail)
    }

    @Test fun theRowSaysNotCountedInWords() {
        val item = row(Category.CARD_BILL).toActivityItem()
        compose.setContent { AppTheme(dark = true) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Not counted", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Card bill · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹24,300", useUnmergedTree = true).assertExists()
    }
}
