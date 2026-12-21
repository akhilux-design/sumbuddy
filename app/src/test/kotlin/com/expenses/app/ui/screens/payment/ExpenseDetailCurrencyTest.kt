package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.0 (build/keep/v1.0.0/spec-G.md decision 14): Expense detail writes a payment in another currency with that
 * currency's mark and decimals. 0.4.0 wrote "USD 12.50", and a yen payment of ¥4,500 as "JPY 45" (read as hundredths).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-mdpi")
class ExpenseDetailCurrencyTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(currency: String, amountMinor: Long) {
        val sample = PaymentSamples.expenseDetail as ExpenseDetailUiState.Shown
        compose.setContent {
            AppTheme(dark = false) {
                ExpenseDetailScreen(
                    state = sample.copy(details = sample.details.copy(amountMinor = amountMinor, currency = currency)),
                    onEvent = {},
                )
            }
        }
    }

    @Test fun yenAreWholeYen() {
        show("JPY", 4_500)
        compose.onNodeWithText("JP¥4,500").assertExists()
        compose.onNodeWithText("JPY 45").assertDoesNotExist()
    }

    @Test fun dollarsHaveTheirSign() {
        show("USD", 5_410)
        compose.onNodeWithText("\$54.10").assertExists()
    }

    @Test fun rupeesAreAsBefore() {
        show("INR", 45_000)
        compose.onNodeWithText("₹450").assertExists()
    }
}
