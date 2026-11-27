package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.data.category.Category
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Expense detail of a card bill payment (v0.3.3 18): not counted, said in words, and never split. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class ExpenseDetailCardBillTest {
    @get:Rule
    val compose = createComposeRule()

    private val cardBill = PaymentSamples.expenseDetailCardBill as ExpenseDetailUiState.Shown

    @Test fun saysNotCountedInPlaceOfWhoItCountsForAndOffersNoSplit() {
        compose.setContent { AppTheme(dark = true) { ExpenseDetailScreen(state = cardBill, onEvent = {}) } }
        compose.onNodeWithText("Not counted: pays a card bill", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("What the card bought is already counted.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Card bill", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Split this expense", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("Just me", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("No note", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Delete expense", useUnmergedTree = true).assertExists()
    }

    @Test fun canSplitOnlyWhatCounts() {
        assertTrue(cardBill.paysCardBillRowShown())
        assertFalse(cardBill.canSplit)
        val food = cardBill.copy(details = cardBill.details.copy(category = Category.FOOD))
        assertTrue(food.canSplit)
        assertFalse(food.details.paysCardBill)
    }

    private fun ExpenseDetailUiState.Shown.paysCardBillRowShown(): Boolean = details.paysCardBill
}
