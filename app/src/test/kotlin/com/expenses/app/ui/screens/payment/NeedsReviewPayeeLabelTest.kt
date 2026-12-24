package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Needs review's second field (1.0.0; design/spec/v1.0.0 G 228d): "From" for a message read as money that came in, "Paid
 * to" for every other one. Nothing else on the form changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1600dp-mdpi")
class NeedsReviewPayeeLabelTest {
    @get:Rule
    val compose = createComposeRule()

    private fun open(message: String) {
        val sample = PaymentSamples.needsReview as NeedsReviewUiState.Shown
        val entry = sample.items.first().copy(body = message)
        compose.setContent {
            AppTheme(dark = false) { NeedsReviewScreen(state = sample.copy(items = listOf(entry) + sample.items.drop(1)), onEvent = {}) }
        }
    }

    private fun assertLabel(shown: String, notShown: String) {
        compose.onNodeWithText(shown).assertIsDisplayed()
        compose.onNodeWithText(notShown).assertDoesNotExist()
        listOf("Amount", "Save", "Not a spend").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test fun moneyInIsFromSomeone() {
        open("Your a/c no. XXXXXXXX7788 is credited by Rs. on 10-11-26 by a/c linked to mobile 8XXXXXX456-KAVITA RAO (IMPS Ref no 631445612378). -SBI")
        assertLabel("From", notShown = "Paid to")
    }

    @Test fun moneyOutIsPaidToSomeone() {
        open("Rs debited from A/c XX4521 and credited to VPA rk.menon@okaxis")
        assertLabel("Paid to", notShown = "From")
    }

    /** Neither came in nor went out for sure: kept as a payment made, so the words stay. */
    @Test fun aMessageThatSaysNeitherIsPaidTo() {
        open("Your A/c XX4521 was used. Call us if not you.")
        assertLabel("Paid to", notShown = "From")
    }
}
