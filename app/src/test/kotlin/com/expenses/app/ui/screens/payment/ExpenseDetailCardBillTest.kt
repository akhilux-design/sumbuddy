package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.data.category.Category
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Expense detail of a card bill payment (v0.3.3 18, 19): not counted, said in words, never split, and the bill it pays
 * or that it pays none.
 */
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

    @Test fun namesTheBillItPaysAndOpensIt() {
        val events = mutableListOf<ExpenseDetailEvent>()
        compose.setContent { AppTheme(dark = true) { ExpenseDetailScreen(state = cardBill, onEvent = { events += it }) } }
        compose.onNodeWithText("₹24,300 due 21 Nov · now paid", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Pays the HDFC Millennia bill", useUnmergedTree = true).performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.OpenCardBill(1)), events)
    }

    @Test fun anOpenBillIsNotCalledPaid() {
        val open = cardBill.copy(cardBill = (cardBill.cardBill as PaysCardBill.Bill).copy(paid = false))
        compose.setContent { AppTheme(dark = true) { ExpenseDetailScreen(state = open, onEvent = {}) } }
        compose.onNodeWithText("₹24,300 due 21 Nov", useUnmergedTree = true).assertExists()
    }

    @Test fun saysWhenItPaysNoBillAndWhatToDo() {
        val state = PaymentSamples.expenseDetailCardBillNotMatched as ExpenseDetailUiState.Shown
        compose.setContent { AppTheme(dark = true) { ExpenseDetailScreen(state = state, onEvent = {}) } }
        compose.onNodeWithText("Not matched to a card bill", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("If it paid one, open that bill and tap Mark as paid.", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Pays the HDFC Millennia bill", useUnmergedTree = true).assertCountEquals(0)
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
