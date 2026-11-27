package com.expenses.app.ui.screens.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Payment ignored" with Undo in the payment card's place (v0.3.3 70, 71). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class IgnoredBannerTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private fun show(state: HomeUiState) {
        compose.setContent { AppTheme(dark = false) { HomeScreen(state = state, onEvent = { events += it }) } }
    }

    @Test fun theBarNamesThePaymentAndUndoSendsItBack() {
        show(HomeSamples.ignored)

        compose.onNodeWithText("Payment ignored").assertIsDisplayed()
        compose.onNodeWithText("₹450 at Swiggy").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.UndoIgnore(2)), events)
    }

    @Test fun withMoreWaitingTheNextPaymentIsUnderTheBar() {
        show(HomeSamples.ignoredMoreWaiting)

        compose.onNodeWithText("Payment ignored").assertIsDisplayed()
        // The card's buttons are measured twice (EqualActions), so a label is counted, not clicked.
        assertEquals(true, compose.onAllNodesWithText("Review all 13").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun noBarWithoutAnIgnoredPayment() {
        show(HomeSamples.default)

        assertEquals(0, compose.onAllNodesWithText("Payment ignored").fetchSemanticsNodes().size)
    }
}
