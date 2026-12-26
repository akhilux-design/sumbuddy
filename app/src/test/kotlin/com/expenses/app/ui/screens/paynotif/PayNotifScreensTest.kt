package com.expenses.app.ui.screens.paynotif

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentSamples
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.you.WhatWeReadScreen
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The words of part A on the shared screens (1.0.0, S8; design/spec/README.md A 12, A 14 to A 16, A 18): the Tag "From a
 * notification", the app in the line under the amount, Review's "Read from" row, Expense detail's WHERE IT CAME FROM in
 * place of ORIGINAL MESSAGE, and What we've read's PAYMENT NOTIFICATIONS.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class PayNotifScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 16)
    private val gmail = PaymentApps.of(PaymentApps.GMAIL)!!
    private val googlePay = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!
    private val amazonPayCard = PaymentAccount(name = "ICICI Amazon Pay", type = AccountType.WALLET, last4 = "8890", upiId = null)

    private val swiggy = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.ADDED,
        direction = Direction.DEBIT,
        merchant = "Swiggy",
        amountMinor = 18_000,
        currency = "INR",
        category = Category.FOOD,
        scope = ExpenseScope.ME,
        note = null,
        time = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 9, 12), today = today),
        account = amazonPayCard,
        paidWith = PaidWith.CARD,
        originalMessage = null,
        month = YearMonth.of(2026, 11),
        app = gmail,
        readAt = LocalDateTime.of(2026, 11, 16, 9, 12),
    )

    private fun count(text: String): Int = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    /** Lines with a clock time, which Robolectric's locale writes as "9:12 AM": matched from the time on. */
    private fun countFrom(text: String): Int =
        compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    /**
     * The intro (A 02, A 21): "some banks", as not every bank stops, in the words for the date, and "The payment is
     * kept", as more than its amount is.
     */
    private fun introSays(sinceJanuary: Boolean, first: String) {
        compose.setContent {
            AppTheme(dark = false) {
                PayNotifIntroScreen(state = PayNotifIntroUiState(sinceJanuary = sinceJanuary, accessOff = false), onEvent = {})
            }
        }
        assertEquals(
            1,
            count(
                "$first an SMS for small payments. SumBuddy can also look for payments in notifications from a few apps. " +
                    "It may catch only some: many apps post nothing when you pay.",
            ),
        )
        assertEquals(1, count("The payment is kept. The notification's text is never stored or uploaded."))
    }

    @Test fun theIntroSaysSomeBanksStopFromJanuary() = introSays(sinceJanuary = false, first = "From January, some banks stop sending")

    @Test fun theIntroSaysSomeBanksStoppedSinceJanuary() =
        introSays(sinceJanuary = true, first = "Since January, some banks no longer send")

    /** A 14. */
    @Test fun expenseDetailSaysWhereItCameFrom() {
        compose.setContent {
            AppTheme(dark = false) {
                ExpenseDetailScreen(state = ExpenseDetailUiState.Shown(details = swiggy, edit = null, confirmingDelete = false), onEvent = {})
            }
        }
        assertEquals(1, count("FROM A NOTIFICATION"))
        assertEquals(0, count("FROM SMS"))
        assertEquals(1, countFrom(" · ICICI Amazon Pay ••8890"))
        compose.onNodeWithContentDescription("Where it came from").performScrollTo()
        assertEquals(1, count("A Gmail notification"))
        assertEquals(1, countFrom("Read at 9:12"))
        assertEquals(1, countFrom(". The notification's text was not kept."))
        assertEquals(1, count("Kept on this phone only. Never uploaded."))
        assertEquals(0, count("ORIGINAL MESSAGE"))
    }

    /** A 15: money in with no account: the line names the app, and the Tag is the notification's, not MONEY IN. */
    @Test fun moneyInWithNoAccountNamesTheApp() {
        val rahul = swiggy.copy(
            direction = Direction.CREDIT,
            merchant = "Rahul Menon",
            amountMinor = 20_000,
            category = Category.OTHER,
            time = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 8, 40), today = today),
            account = null,
            paidWith = PaidWith.UPI,
            app = googlePay,
            readAt = LocalDateTime.of(2026, 11, 16, 8, 40),
        )
        compose.setContent {
            AppTheme(dark = false) {
                ExpenseDetailScreen(state = ExpenseDetailUiState.Shown(details = rahul, edit = null, confirmingDelete = false), onEvent = {})
            }
        }
        assertEquals(1, count("FROM A NOTIFICATION"))
        assertEquals(0, count("MONEY IN"))
        assertEquals(1, count("+₹200"))
        assertEquals(1, countFrom(" · Google Pay"))
        assertEquals(1, count("A Google Pay notification"))
        assertEquals(1, countFrom("Read at 8:40"))
    }

    /** A 16. */
    @Test fun addToExpensesNamesTheAccountAndTheApp() {
        val form = (PaymentSamples.addToExpenses as AddToExpensesUiState.Form).copy(amountMinor = 18_000, account = amazonPayCard, app = gmail)
        compose.setContent { AppTheme(dark = false) { AddToExpensesScreen(state = form, onEvent = {}) } }
        assertEquals(1, count("FROM A NOTIFICATION"))
        assertEquals(1, countFrom(" · ICICI Amazon Pay ••8890 · Gmail"))
    }

    /** A 12, with an account: When, Account, Read from. */
    @Test fun reviewHasAReadFromRow() {
        val card = ReviewPaymentsSamples.reviewing.card.copy(account = amazonPayCard, app = gmail)
        compose.setContent {
            AppTheme(dark = false) {
                ReviewPaymentsScreen(state = ReviewPaymentsSamples.reviewing.copy(card = card), onEvent = {}, reduceMotion = true)
            }
        }
        assertTrue(count("FROM A NOTIFICATION") > 0)
        assertEquals(0, count("FROM SMS"))
        assertTrue(count("Account") > 0)
        assertTrue(count("ICICI Amazon Pay ••8890") > 0)
        assertTrue(count("Read from") > 0)
        assertTrue(count("Gmail notification") > 0)
    }

    /** A 12 without an account (Google Pay): no Account row. */
    @Test fun reviewLeavesOutTheAccountRowWithNoAccount() {
        val card = ReviewPaymentsSamples.reviewing.card.copy(account = null, paidWith = PaidWith.UPI, app = googlePay)
        compose.setContent {
            AppTheme(dark = false) {
                ReviewPaymentsScreen(state = ReviewPaymentsSamples.reviewing.copy(card = card), onEvent = {}, reduceMotion = true)
            }
        }
        assertEquals(0, count("Account"))
        assertTrue(count("Google Pay notification") > 0)
    }

    /** A 18. */
    @Test fun whatWeReadCountsThePaymentsFound() {
        compose.setContent {
            AppTheme(dark = false) { WhatWeReadScreen(state = YouSamples.whatWeRead.copy(paymentNotificationsFound = 5)) }
        }
        compose.onNodeWithText("5 payments found", useUnmergedTree = true).performScrollTo()
        assertEquals(1, count("PAYMENT NOTIFICATIONS"))
        assertEquals(1, count("Text never stored"))
    }

    @Test fun whatWeReadLeavesTheSectionOutWhenOff() {
        compose.setContent { AppTheme(dark = false) { WhatWeReadScreen(state = YouSamples.whatWeRead) } }
        assertEquals(0, count("PAYMENT NOTIFICATIONS"))
    }
}
