package com.expenses.app.ui.screens.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home's "Payment detected" card for a payment read from a notification (1.0.0 part A; design/spec/README.md A 11, A 17):
 * "Gmail · now" in place of the account, and a screen reader hears "Payment detected from a Gmail notification, ₹180 at
 * Swiggy". In manual mode the card shows under the spent card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class DetectedNotificationCardTest {
    @get:Rule
    val compose = createComposeRule()

    private val swiggy = DetectedPayment(
        id = 2,
        merchant = "Swiggy",
        amountMinor = 18_000,
        accountLast4 = "8890",
        seenAt = SeenAt.Now,
        lastSplitWith = null,
        othersWaiting = 0,
        app = PaymentApps.of(PaymentApps.GMAIL),
    )

    private fun show(state: HomeUiState) {
        compose.setContent { AppTheme(dark = false) { HomeScreen(state = state, onEvent = {}) } }
    }

    private fun texts(text: String): Int = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun spoken(text: String): Int = compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes().size

    private fun sourceOf(payment: DetectedPayment): String {
        var source = ""
        compose.setContent { AppTheme(dark = false) { source = detectedSourceText(payment) } }
        compose.waitForIdle()
        return source
    }

    @Test fun theCardNamesTheAppNotTheAccount() {
        assertEquals("Gmail · now", sourceOf(swiggy))
    }

    @Test fun anSmsPaymentStillNamesItsAccount() {
        assertEquals("••8890 · now", sourceOf(swiggy.copy(app = null)))
    }

    @Test fun aScreenReaderHearsWhichNotification() {
        show(HomeSamples.default.copy(content = (HomeSamples.default.content as HomeContent.Tracking).copy(detected = swiggy)))

        assertEquals(1, spoken("Payment detected from a Gmail notification, ₹180 at Swiggy"))
    }

    @Test fun anSmsCardIsReadFromItsWords() {
        show(HomeSamples.default.copy(content = (HomeSamples.default.content as HomeContent.Tracking).copy(detected = swiggy.copy(app = null))))

        assertEquals(0, spoken("Payment detected from a Gmail notification, ₹180 at Swiggy"))
        assertTrue(texts("₹180 at Swiggy") > 0)
    }

    @Test fun manualModeShowsTheCard() {
        show(HomeSamples.manualMode.copy(content = (HomeSamples.manualMode.content as HomeContent.Manual).copy(detected = swiggy)))

        assertEquals(1, spoken("Payment detected from a Gmail notification, ₹180 at Swiggy"))
        assertTrue(texts("Add") > 0)
    }
}
