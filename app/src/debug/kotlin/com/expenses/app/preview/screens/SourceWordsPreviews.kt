package com.expenses.app.preview.screens

import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.PayBackScreen
import com.expenses.app.ui.screens.lend.RepaidMatchScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsSamples
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.settle.BalanceClearedScreen
import com.expenses.app.ui.screens.settle.PaymentMatchScreen
import com.expenses.app.ui.screens.settle.SettleSamples

private val googlePay: PaymentApp = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!
private val gmail: PaymentApp = PaymentApps.of(PaymentApps.GMAIL)!!

/**
 * 1.0.0 W4 review (build/keep/v1.0.0/questions.md BW4-1 to BW4-5, not-drawn.md "Build W4 review"; not drawn): the
 * screens that said "SMS" for money read from a notification, in the style of their drawn states.
 * - "settle-payment-match-from-a-notification" (03-getting-paid-back/02 for ₹1,200 read from Google Pay), with no
 *   account ("...-no-account"), for an email whose name was clear ("...-email-name-clear") and for an SMS whose name
 *   was clear, asked because a loan is open with Rahul ("settle-payment-match-name-clear");
 * - "settle-balance-cleared-from-a-notification" (03-getting-paid-back/03 after it);
 * - "lend-b31-money-received-from-a-notification" and "lend-b32-money-received-from-a-notification" (B 31, B 32);
 * - "lend-e115-lent-or-paid-back-same-amount-from-a-notification" and "...-same-amount-typed" (E 115 by amount);
 * - "review-payments-all-sorted-from-notifications" and "review-payments-all-sorted-mixed" (design 38).
 */
val sourceWordsPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "settle-payment-match-from-a-notification", fullScreen = true) {
        PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(app = googlePay), onEvent = {})
    },
    PreviewEntry(name = "settle-payment-match-from-a-notification-no-account", fullScreen = true) {
        PaymentMatchScreen(
            state = SettleSamples.paymentMatch.copy(accountName = null, accountLast4 = null, minutesAgo = 12, app = googlePay),
            onEvent = {},
        )
    },
    PreviewEntry(name = "settle-payment-match-from-a-notification-email-name-clear", fullScreen = true) {
        PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(app = gmail, payerName = "Rahul Menon"), onEvent = {})
    },
    PreviewEntry(name = "settle-payment-match-name-clear", fullScreen = true) {
        PaymentMatchScreen(state = SettleSamples.paymentMatch.copy(payerName = "RAHUL MENON"), onEvent = {})
    },
    PreviewEntry(name = "settle-balance-cleared-from-a-notification", fullScreen = true) {
        BalanceClearedScreen(state = SettleSamples.balanceCleared.copy(app = googlePay), onEvent = {})
    },
    PreviewEntry(name = "lend-b31-money-received-from-a-notification", fullScreen = true) {
        val sample = LendSamples.repaidPart
        RepaidMatchScreen(
            state = sample.copy(header = sample.header.copy(accountName = null, accountLast4 = null, app = googlePay)),
            onEvent = {},
        )
    },
    PreviewEntry(name = "lend-b32-money-received-from-a-notification", fullScreen = true) {
        val sample = LendSamples.repaidInFull
        RepaidMatchScreen(state = sample.copy(header = sample.header.copy(app = googlePay)), onEvent = {})
    },
    PreviewEntry(name = "lend-e115-lent-or-paid-back-same-amount-from-a-notification", fullScreen = true) {
        val sample = LendSamples.payBackSameAmount
        PayBackScreen(state = sample.copy(header = sample.header.copy(payee = null, app = gmail)), onEvent = {})
    },
    PreviewEntry(name = "lend-e115-lent-or-paid-back-same-amount-typed", fullScreen = true) {
        val sample = LendSamples.payBackSameAmount
        PayBackScreen(state = sample.copy(header = sample.header.copy(account = null, payee = "Landlord", typed = true)), onEvent = {})
    },
    PreviewEntry(name = "review-payments-all-sorted-from-notifications", fullScreen = true) {
        val sample = ReviewPaymentsSamples.sorted.copy(addedCount = 3, addedMinor = 68_000, ignoredCount = 0)
        ReviewPaymentsScreen(state = sample.copy(notificationCount = sample.sortedCount), onEvent = {})
    },
    PreviewEntry(name = "review-payments-all-sorted-mixed", fullScreen = true) {
        ReviewPaymentsScreen(state = ReviewPaymentsSamples.sorted.copy(notificationCount = 3), onEvent = {})
    },
)
