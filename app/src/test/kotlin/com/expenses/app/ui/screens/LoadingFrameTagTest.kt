package com.expenses.app.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.ui.screens.lend.LentScreen
import com.expenses.app.ui.screens.lend.LentUiState
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (G 213, G 215): with another currency open, Review payments and Lent show the currency's Tag in their
 * very first frame, before anything is read, so the Top Bar is 80 from the start and never grows from 64 under the
 * person's eyes.
 */
@RunWith(RobolectricTestRunner::class)
class LoadingFrameTagTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun reviewPaymentsLoadingInDollarsShowsTheTag() {
        compose.setContent {
            AppTheme(dark = false) {
                ReviewPaymentsScreen(state = ReviewPaymentsUiState.Loading, onEvent = {}, reduceMotion = true, currency = "USD")
            }
        }
        compose.onNodeWithContentDescription("Review payments, US dollars").assertExists()
    }

    @Test fun lentLoadingInDollarsShowsTheTag() {
        compose.setContent {
            AppTheme(dark = false) { LentScreen(state = LentUiState.Loading, onEvent = {}, currency = "USD") }
        }
        compose.onNodeWithContentDescription("Lent and borrowed, US dollars").assertExists()
    }

    /** Dollars were just opened and the rupee side is still the one read: the Tag comes with the dollar loans, not before. */
    @Test fun whatWasReadOfLentShowsTheTagOfItsOwnCurrency() {
        var state: LentUiState by mutableStateOf(LentUiState.Empty())
        compose.setContent {
            AppTheme(dark = false) { LentScreen(state = state, onEvent = {}, currency = "USD") }
        }
        compose.onNodeWithText("Lent and borrowed").assertExists()
        compose.onNodeWithContentDescription("Lent and borrowed, US dollars").assertDoesNotExist()
        compose.onNodeWithText("Nothing lent in US dollars yet").assertDoesNotExist()
        state = LentUiState.Empty(currency = "USD")
        compose.onNodeWithContentDescription("Lent and borrowed, US dollars").assertExists()
        compose.onNodeWithText("Nothing lent in US dollars yet").assertExists()
    }

    @Test fun withRupeesTheLoadingFramesHaveNoTag() {
        compose.setContent {
            AppTheme(dark = false) {
                ReviewPaymentsScreen(state = ReviewPaymentsUiState.Loading, onEvent = {}, reduceMotion = true)
            }
        }
        compose.onNodeWithText("Review payments").assertExists()
        compose.onNodeWithContentDescription("Review payments, Indian rupees").assertDoesNotExist()
    }
}
