package com.expenses.app.ui.components

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.ActivityItemRow
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.0 part G (build/keep/v1.0.0/spec-G.md "Accessibility names"): TalkBack reads every amount outside rupees with its
 * currency's name, "$54.10" as "54 US dollars 10 cents": in the open currency, and in a row's own currency (a yen
 * payment among rupee rows). Rupees are read as written, as before. Checked on what Android hands TalkBack (the
 * accessibility node of the amount: its description is read in place of its text; the row has none of its own, so
 * TalkBack reads its parts).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-mdpi")
class SpokenAmountsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(open: String, content: @Composable () -> Unit) = compose.setContent {
        AppTheme(dark = false) {
            CompositionLocalProvider(LocalOpenCurrency provides open, content = content)
        }
    }

    /** What TalkBack gets for the node of [text] ([merged]: the row it is read in). */
    private fun nodeInfo(text: String, merged: Boolean = false): AccessibilityNodeInfo {
        val node = compose.onNodeWithText(text, useUnmergedTree = !merged).fetchSemanticsNode()
        return composeView().accessibilityNodeProvider.createAccessibilityNodeInfo(node.id)!!
    }

    private fun composeView(): View {
        fun find(view: View): View? {
            if (view.javaClass.simpleName == "AndroidComposeView") return view
            if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
            return null
        }
        return find(compose.activity.window.decorView)!!
    }

    @Composable
    private fun row(amount: String) =
        ExpenseRow(title = "Whole Foods", subtitle = "Groceries · Card", amount = amount, meta = "Just you", onClick = {})

    @Test fun theOpenCurrencysAmountsAreReadByName() {
        show("USD") { row("\$54.10") }
        val amount = nodeInfo("\$54.10")
        assertEquals("\$54.10", amount.text.toString())
        assertEquals("54 US dollars 10 cents", amount.contentDescription)
        // The row says nothing itself: TalkBack reads its title, subtitle, amount and note in turn.
        val row = nodeInfo("\$54.10", merged = true)
        assertTrue(row.isScreenReaderFocusable)
        assertNull(row.contentDescription)
    }

    @Test fun rupeesAreReadAsWritten() {
        show("INR") { row("₹450") }
        assertNull(nodeInfo("₹450").contentDescription)
    }

    @Test fun aRowInItsOwnCurrencyIsReadInIt() {
        val yen = ActivityItem(
            id = ActivityItemId.Expense(9),
            title = "Lawson",
            icon = AppIcon.Food,
            amountPaise = 4_500,
            detail = ActivityItemDetail.Personal(category = Category.FOOD, paidWith = PaidWithLabel.Method(PaidWith.CARD)),
            currency = "JPY",
        )
        show("INR") { ActivityItemRow(item = yen, onClick = {}) }
        assertEquals("4,500 Japanese yen", nodeInfo("JP¥4,500").contentDescription)
    }

    @Test fun theBigAmountOfABalanceCardIsReadByName() {
        show("USD") { BalanceCard(label = "Still to come back", amount = "\$50", caption = "from Sam Carter") }
        assertEquals("50 US dollars", nodeInfo("\$50").contentDescription)
    }

    @Test fun aRowsOwnDescriptionIsReadByName() {
        show("USD") {
            BalanceRow(
                name = "Sam Carter",
                detail = "1 loan · Not repaid yet",
                amount = "+\$50",
                initial = "S",
                onClick = {},
                description = "Sam Carter, still owes you \$50, 1 loan",
            )
        }
        compose.onNodeWithContentDescription("Sam Carter, still owes you 50 US dollars, 1 loan").assertExists()
    }
}
