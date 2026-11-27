package com.expenses.app.ui.screens.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Home's "Payment detected" card: Add, Split and Ignore, and no Split for a card bill payment, which is not spending. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class DetectedPaymentCardTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(state: HomeUiState) {
        compose.setContent { AppTheme(dark = false) { HomeScreen(state = state, onEvent = {}) } }
    }

    // The card's buttons share their width (EqualActions), which measures each label once more off screen, so a label is
    // counted, not clicked.
    private fun count(label: String): Int = compose.onAllNodesWithText(label).fetchSemanticsNodes().size

    @Test fun aSpendingPaymentOffersSplit() {
        show(HomeSamples.default)

        assertTrue(count("Split") > 0)
    }

    @Test fun aCardBillPaymentOffersAddAndIgnoreOnly() {
        show(HomeSamples.cardBillWaiting)

        assertEquals(0, count("Split"))
        assertTrue(count("Add") > 0)
        assertTrue(count("Ignore") > 0)
    }
}
