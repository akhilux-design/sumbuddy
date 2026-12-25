package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.assertWhole
import com.expenses.app.ui.components.textLines
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.PayBackScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.SwipeCard
import com.expenses.app.ui.screens.review.SwipeStamp
import com.expenses.app.ui.screens.settle.PaymentMatchScreen
import com.expenses.app.ui.screens.settle.SettleSamples
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tag "FROM A NOTIFICATION" over a payment's amount is never cut (W14 review, BW14-16, BW14-20): at the largest text it
 * takes two lines, as Home's payment card does (F 157b). 328 and 288 are the space on a phone 360 and 320 wide.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits is known
class NotificationTagWholeTest {
    @get:Rule
    val compose = createComposeRule()

    private val gmail: PaymentApp = PaymentApps.of(PaymentApps.GMAIL)!!
    private var width by mutableStateOf(328.dp)

    private fun check(fontScale: Float, widths: List<Dp>, content: @Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) { Box(Modifier.width(width).testTag("box")) { content() } }
        }
        for (each in widths) {
            width = each
            compose.waitForIdle()
            tag().assertWhole()
        }
    }

    private fun tag() = compose.onNode(hasText("FROM A NOTIFICATION"), useUnmergedTree = true).fetchSemanticsNode()

    private val insides = listOf(328.dp, 288.dp)
    private val phones = listOf(360.dp, 320.dp)

    @Test fun overAnAmount() = check(2f, insides) { AmountHeader("From a notification", TagTone.Purple, "₹180", "Today 9:12 · Gmail") }

    @Test fun onOneLineAtTheNormalSize() {
        check(1f, insides) { AmountHeader("From a notification", TagTone.Purple, "₹180", "Today 9:12 · Gmail") }
        assertEquals(1, tag().textLines().lineCount)
    }

    @Test fun onAReviewCard() = check(2f, insides) { ReviewCard(SwipeStamp.None) }

    @Test fun onMoneyReceived() = check(2f, phones) { PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(app = gmail), onEvent = {}) }

    @Test fun onLentOrPaidBack() = check(2f, phones) {
        val sample = LendSamples.payBackSameAmount
        PayBackScreen(state = sample.copy(header = sample.header.copy(payee = null, app = gmail)), onEvent = {})
    }

    /** The card is as high while its stamp shows as at rest, so it does not move under the finger. */
    @Test fun theReviewCardKeepsItsHeightUnderAStamp() {
        var stamp by mutableStateOf(SwipeStamp.None)
        check(2f, insides) { ReviewCard(stamp) }
        val atRest = compose.onNodeWithTag("box").fetchSemanticsNode().size.height
        for (each in listOf(SwipeStamp.Add, SwipeStamp.Ignore)) {
            stamp = each
            compose.waitForIdle()
            // Read by nobody meanwhile.
            compose.onNode(hasText("FROM A NOTIFICATION")).assertDoesNotExist()
            assertEquals("$each", atRest, compose.onNodeWithTag("box").fetchSemanticsNode().size.height)
        }
    }

    @Composable
    private fun ReviewCard(stamp: SwipeStamp) = SwipeCard(
        card = ReviewPaymentsSamples.reviewing.card.copy(app = gmail),
        stamp = stamp,
        onChangeCategory = {},
        onEditDetails = {},
        onSplit = {},
    )
}
