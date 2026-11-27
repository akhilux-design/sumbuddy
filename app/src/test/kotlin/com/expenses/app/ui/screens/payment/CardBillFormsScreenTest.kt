package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * App follow-ups 2, 3 and 6 on a 360dp phone: a card bill payment has no Count it in on Add to expenses (v0.3.3 102)
 * or Expense detail's edit (103), and Add to expenses says "Add"; the quick chips and More stay on one line; Choose category for a split says that the others in the split see Other for your own categories (101).
 * Text is measured with the real fonts (native graphics), so the chips are as wide as on a phone. The COUNT IT IN
 * label is read by its spoken name, as its text is upper case.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h2000dp")
class CardBillFormsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(dark = false) { content() }
            }
        }
    }

    private fun top(text: String): Float = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    /** True when no chip with [text] is placed (it may still be composed, measured and left out). */
    private fun leftOut(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().none { it.layoutInfo.isPlaced }

    private fun assertOneLine(vararg chips: String) {
        chips.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        val first = top(chips.first())
        chips.forEach { assertEquals("$it is on the first line", first, top(it), 0.5f) }
    }

    @Test fun addToExpensesForACardBillPaymentHasNoCountItInAndSaysAdd() {
        show { AddToExpensesScreen(state = PaymentSamples.addToExpensesCardBill, onEvent = {}) }
        compose.onAllNodesWithContentDescription("Count it in").assertCountEquals(0)
        compose.onAllNodesWithText("Just me").assertCountEquals(0)
        compose.onNodeWithText("Add").assertIsDisplayed()
        compose.onAllNodesWithText("Add to November").assertCountEquals(0)
        compose.onAllNodesWithText("Split it instead").assertCountEquals(0)
        assertOneLine("Card bill", "Food", "More")
        assertTrue(leftOut("Groceries"))
    }

    @Test fun addToExpensesForSpendingIsUnchanged() {
        show { AddToExpensesScreen(state = PaymentSamples.addToExpenses, onEvent = {}) }
        compose.onNodeWithContentDescription("Count it in").assertIsDisplayed()
        compose.onNodeWithText("Just me").assertIsDisplayed()
        compose.onNodeWithText("Add to November").assertIsDisplayed()
        compose.onNodeWithText("Split it instead").assertIsDisplayed()
        assertOneLine("Food", "Groceries", "Travel", "More")
    }

    @Test fun expenseDetailsEditOfACardBillPaymentKeepsTheChipsOnOneLine() {
        show { ExpenseDetailScreen(state = PaymentSamples.expenseDetailEditCardBill, onEvent = {}) }
        compose.onAllNodesWithContentDescription("Count it in").assertCountEquals(0)
        compose.onAllNodesWithText("Just me").assertCountEquals(0)
        assertOneLine("Card bill", "Food", "More")
        assertTrue(leftOut("Groceries"))
    }

    @Test fun aLargeFontLeavesOutMoreChipsButKeepsTheChosenOneAndMore() {
        show(fontScale = 2f) { AddToExpensesScreen(state = PaymentSamples.addToExpensesCardBill, onEvent = {}) }
        assertOneLine("Card bill", "More")
        assertTrue(leftOut("Groceries"))
    }

    @Test fun chooseCategoryForASplitSaysWhoSeesYourOwn() {
        show { ChooseCategoryScreen(state = PaymentSamples.chooseCategorySplit, onEvent = {}) }
        compose.onNodeWithText("Only you see these. The others in this split see Other.").assertExists()
        compose.onAllNodesWithText("Card bill").assertCountEquals(0)
        compose.onNodeWithText("Pets").assertExists()
    }

    @Test fun chooseCategoryForYourOwnPaymentSaysNothingMore() {
        show { ChooseCategoryScreen(state = PaymentSamples.chooseCategory, onEvent = {}) }
        compose.onAllNodesWithText("Only you see these. The others in this split see Other.").assertCountEquals(0)
    }
}
