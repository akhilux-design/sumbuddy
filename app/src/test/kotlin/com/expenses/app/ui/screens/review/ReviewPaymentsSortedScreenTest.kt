package com.expenses.app.ui.screens.review

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** All sorted (design 38): Done and Back end the run; Undo shows only when there is a decision to take back. */
@RunWith(RobolectricTestRunner::class)
class ReviewPaymentsSortedScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<ReviewPaymentsEvent>()

    private fun show(state: ReviewPaymentsUiState.Sorted) {
        compose.setContent {
            AppTheme(dark = false) { ReviewPaymentsScreen(state = state, onEvent = { events += it }) }
        }
    }

    @Test fun undoTakesBackTheLastDecision() {
        show(ReviewPaymentsSamples.sorted)
        compose.onNodeWithText("Undo").performClick()

        assertEquals(listOf<ReviewPaymentsEvent>(ReviewPaymentsEvent.Undo), events)
    }

    @Test fun aRunOfOnlySplitsShowsNoUndo() {
        show(ReviewPaymentsSamples.sorted.copy(addedCount = 1, addedMinor = 15_000, ignoredCount = 0, canUndo = false))

        compose.onAllNodesWithText("Undo").assertCountEquals(0)
        compose.onNodeWithText("Added 1").assertExists()
    }

    @Test fun aCardBillPaymentAddedIsSaidNotCountedInWords() {
        show(ReviewPaymentsSamples.sortedWithCardBill)

        compose.onNodeWithText("Added 2", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹450 is in your November expenses. Not counted: 1 pays a card bill.", useUnmergedTree = true)
            .assertExists()
    }

    @Test fun onlyCardBillPaymentsAddedNameNoAmount() {
        show(ReviewPaymentsSamples.sortedWithCardBill.copy(addedMinor = 0, notCountedCount = 2))

        compose.onNodeWithText("Not counted: 2 pay card bills.", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("is in your", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    /** Design 38's words for a run of SMS only. */
    @Test fun aRunOfSmsSaysFromYourSms() {
        show(ReviewPaymentsSamples.sorted)
        compose.onNodeWithText("14 payments from your SMS are sorted.", useUnmergedTree = true).assertExists()
    }

    /** W4 review (BW4-4): a run of notification payments only never claims an SMS. */
    @Test fun aRunOfNotificationsSaysFromYourNotifications() {
        show(ReviewPaymentsSamples.sorted.copy(addedCount = 3, ignoredCount = 0, notificationCount = 3))
        compose.onNodeWithText("3 payments from your notifications are sorted.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("SMS", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    /** W4 review (BW4-4): a run of both names neither. */
    @Test fun aMixedRunNamesNoSource() {
        show(ReviewPaymentsSamples.sorted.copy(notificationCount = 3))
        compose.onNodeWithText("14 payments are sorted.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("SMS", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun oneNotificationPayment() {
        show(ReviewPaymentsSamples.sorted.copy(addedCount = 1, ignoredCount = 0, notificationCount = 1))
        compose.onNodeWithText("1 payment from your notifications is sorted.", useUnmergedTree = true).assertExists()
    }

    @Test fun doneAndBackEndTheRun() {
        show(ReviewPaymentsSamples.sorted)
        compose.onNodeWithText("Done").performClick()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(listOf<ReviewPaymentsEvent>(ReviewPaymentsEvent.Done, ReviewPaymentsEvent.Done), events)
    }
}
