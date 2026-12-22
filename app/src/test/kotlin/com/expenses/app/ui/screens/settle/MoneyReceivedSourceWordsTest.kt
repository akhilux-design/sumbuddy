package com.expenses.app.ui.screens.settle

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.RepaidMatchScreen
import com.expenses.app.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.0 W4 review (build/keep/v1.0.0/questions.md BW4-1 to BW4-3): Money received (settle up and lending) and All
 * square say where the money was read from. An SMS's keep the drawn words (03-getting-paid-back/02, 03; B 31, B 32);
 * money read from a notification says "From a notification", names the app and never claims an SMS said anything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class MoneyReceivedSourceWordsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val googlePay: PaymentApp = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!
    private val gmail: PaymentApp = PaymentApps.of(PaymentApps.GMAIL)!!

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
    }

    /** The line under the amount keeps its parts whole: its spaces are no-break spaces. */
    private fun whole(text: String): String = text.replace(' ', '\u00A0')

    private fun saysNothingOfAnSms() {
        compose.onNodeWithText("FROM SMS", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("SMS", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun anSmsKeepsTheDrawnWords() {
        show { PaymentMatchScreen(state = SettleSamples.paymentMatch, onEvent = {}) }

        compose.onNodeWithText("FROM SMS", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("FROM A NOTIFICATION", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("HDFC Bank ••4521 ·\u00A0just\u00A0now", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Same amount", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It matches what Rahul owes, but the name on the SMS was unclear.", useUnmergedTree = true).assertExists()
    }

    @Test fun moneyFromAPaymentAppsNotificationSaysSoAndNamesTheApp() {
        show { PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(app = googlePay), onEvent = {}) }

        compose.onNodeWithText("FROM A NOTIFICATION", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("HDFC Bank ••4521 ·\u00A0just\u00A0now ·\u00A0${whole("Google Pay")}", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Same amount", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It matches what Rahul owes, but the name in the notification was unclear.", useUnmergedTree = true)
            .assertExists()
        saysNothingOfAnSms()
    }

    /** BS8-5: with no account the app takes the account's place. */
    @Test fun withNoAccountTheAppTakesItsPlace() {
        val state = SettleSamples.paymentMatch.copy(accountName = null, accountLast4 = null, minutesAgo = 12, app = googlePay)
        show { PaymentMatchScreen(state = state, onEvent = {}) }

        compose.onNodeWithText("${whole("Google Pay")} ·\u00A0${whole("12 min ago")}", useUnmergedTree = true).assertExists()
        saysNothingOfAnSms()
    }

    /** BW4-2: an email naming Rahul clearly is asked about only because it came by email (BW3-6), and says so. */
    @Test fun anEmailWithAClearNameIsSameNameAndSaysWhyItAsks() {
        show { PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(app = gmail, payerName = "Rahul Menon"), onEvent = {}) }

        compose.onNodeWithText("Same name", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "The Gmail notification says it came from Rahul Menon. Anyone can send an email, so we always ask.",
            useUnmergedTree = true,
        ).assertExists()
        compose.onNodeWithText("Same amount", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("unclear", substring = true, useUnmergedTree = true).assertDoesNotExist()
        saysNothingOfAnSms()
    }

    /** BW4-2: an SMS naming Rahul clearly (asked because a loan is open with him) is "Same name", as B 31 is. */
    @Test fun anSmsWithAClearNameIsSameName() {
        show { PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(payerName = "RAHUL MENON"), onEvent = {}) }

        compose.onNodeWithText("Same name", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The SMS says it came from RAHUL MENON.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("unclear", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    /** BW4-3: All square after money read from a notification. */
    @Test fun allSquareNamesTheNotification() {
        show { BalanceClearedScreen(state = SettleSamples.balanceCleared.copy(app = googlePay), onEvent = {}) }

        compose.onNodeWithText("We matched the Google Pay notification to what Rahul owed.", useUnmergedTree = true).assertExists()
        saysNothingOfAnSms()
    }

    @Test fun allSquareAfterAnSmsKeepsTheDrawnWords() {
        show { BalanceClearedScreen(state = SettleSamples.balanceCleared, onEvent = {}) }

        compose.onNodeWithText("We matched the payment SMS to what Rahul owed.", useUnmergedTree = true).assertExists()
    }

    /** BW4-1 (the A 15 / H 246 sample): Money received for a loan, "Same name", from Google Pay with no account. */
    @Test fun aLoansSameNameFromANotification() {
        val sample = LendSamples.repaidPart
        val state = sample.copy(header = sample.header.copy(accountName = null, accountLast4 = null, app = googlePay))
        show { RepaidMatchScreen(state = state, onEvent = {}) }

        compose.onNodeWithText("FROM A NOTIFICATION", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("${whole("Google Pay")} ·\u00A0just\u00A0now", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The Google Pay notification says it came from Rahul Menon.", useUnmergedTree = true).assertExists()
        saysNothingOfAnSms()
    }

    @Test fun aLoansSameAmountFromANotification() {
        val sample = LendSamples.repaidInFull
        show { RepaidMatchScreen(state = sample.copy(header = sample.header.copy(app = googlePay)), onEvent = {}) }

        compose.onNodeWithText(
            "It matches what Priya still owes, but the name in the notification was unclear.",
            useUnmergedTree = true,
        ).assertExists()
        saysNothingOfAnSms()
    }

    @Test fun aLoansWordsFromAnSmsAreTheDrawnOnes() {
        show { RepaidMatchScreen(state = LendSamples.repaidPart, onEvent = {}) }
        compose.onNodeWithText("FROM SMS", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("The SMS says it came from Rahul Menon.", useUnmergedTree = true).assertExists()
    }
}
