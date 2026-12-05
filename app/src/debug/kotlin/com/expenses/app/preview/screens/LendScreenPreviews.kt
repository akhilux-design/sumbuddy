package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.lend.LendPaymentScreen
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.LoanAddedScreen
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.split.SplitScreen
import com.expenses.app.ui.shell.MainScaffold

/**
 * Money lent to friends, part A (design/spec/v0.4.0/README.md, part A): one entry per drawn state, named after its design
 * number, "lend-a00-home-payment-waiting" to "lend-a22-split-it-lent-payment". The loan row of Expense detail ends in a
 * chevron here, as drawn: in the app it opens the loan page once the Lent section is in the app. Not drawn:
 * "lend-a14-expense-detail-lent-part-repaid" (the row's second line for a loan with some back) and
 * "lend-a15-expense-detail-not-lent-asked-added" (the text for an added payment with one repayment).
 */
val lendScreenPreviews: List<PreviewEntry> = listOf(
    lendHomePreview("lend-a00-home-payment-waiting", LendSamples.homeWaiting),
    lendHomePreview("lend-a01-home-several-waiting", LendSamples.homeSeveralWaiting),
    PreviewEntry(name = "lend-a02-review-payments-lent-in-the-footer", fullScreen = true) {
        ReviewPaymentsScreen(state = LendSamples.reviewLendable, onEvent = {}, reduceMotion = false)
    },
    PreviewEntry(name = "lend-a03-add-to-expenses-lent-to-a-friend", fullScreen = true) {
        AddToExpensesScreen(state = LendSamples.addToExpenses, onEvent = {})
    },
    PreviewEntry(name = "lend-a04-expense-detail-added-lent-to-a-friend", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailAdded, onEvent = {})
    },
    PreviewEntry(name = "lend-a05-expense-detail-ignored-lent-to-a-friend", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailIgnored, onEvent = {})
    },
    PreviewEntry(name = "lend-a06-lent-to-a-friend", fullScreen = true) {
        LendPaymentScreen(state = LendSamples.lendForm, onEvent = {})
    },
    PreviewEntry(name = "lend-a07-lent-to-a-friend-typing-a-new-name", fullScreen = true) {
        LendPaymentScreen(state = LendSamples.lendTypingNewName, onEvent = {})
    },
    PreviewEntry(name = "lend-a08-lent-to-a-friend-nobody-known-yet", fullScreen = true) {
        LendPaymentScreen(state = LendSamples.lendNobodyYet, onEvent = {})
    },
    PreviewEntry(name = "lend-a09-lent-to-a-friend-nobody-chosen", fullScreen = true) {
        LendPaymentScreen(state = LendSamples.lendNobodyChosen, onEvent = {})
    },
    PreviewEntry(name = "lend-a10-lent-to-a-friend-note-typed", fullScreen = true) {
        LendPaymentScreen(state = LendSamples.lendNoteTyped, onEvent = {})
    },
    PreviewEntry(name = "lend-a12-nothing-to-mark-here", fullScreen = true) {
        LendPaymentScreen(state = LendSamples.lendCannot, onEvent = {})
    },
    PreviewEntry(name = "lend-a13-lent-result", fullScreen = true) {
        LoanAddedScreen(state = LendSamples.loanAdded, onEvent = {})
    },
    PreviewEntry(name = "lend-a14-expense-detail-lent", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailLent, onEvent = {}, canOpenLoan = true)
    },
    PreviewEntry(name = "lend-a14-expense-detail-lent-part-repaid", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailLentPartRepaid, onEvent = {}, canOpenLoan = true)
    },
    PreviewEntry(name = "lend-a15-expense-detail-not-lent-asked", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailNotLentAsked, onEvent = {}, canOpenLoan = true)
    },
    PreviewEntry(name = "lend-a15-expense-detail-not-lent-asked-added", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailNotLentAskedAdded, onEvent = {}, canOpenLoan = true)
    },
    lendActivityPreview("lend-a16-activity-lent-and-paid-back-rows", LendSamples.activityLent),
    lendHomePreview("lend-a17-home-latest-with-a-lent-row", LendSamples.homeLatestLent),
    PreviewEntry(name = "lend-a18-month-view-lent-not-counted", fullScreen = true) {
        MonthScreen(state = LendSamples.monthLent)
    },
    PreviewEntry(name = "lend-a19-review-payments-all-sorted-one-lent", fullScreen = true) {
        ReviewPaymentsScreen(state = LendSamples.reviewSortedLent, onEvent = {})
    },
    PreviewEntry(name = "lend-a20-add-to-expenses-already-sorted-lent", fullScreen = true) {
        AddToExpensesScreen(state = LendSamples.addToExpensesLent, onEvent = {})
    },
    lendActivityPreview("lend-a21-activity-search-a-lent-payment-found", LendSamples.activitySearchLent),
    PreviewEntry(name = "lend-a22-split-it-lent-payment", fullScreen = true) {
        SplitScreen(state = LendSamples.splitLent, onEvent = {})
    },
)

/** A full-screen preview of Home in [state], inside the main scaffold with Home active. */
private fun lendHomePreview(name: String, state: HomeUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Home, onSelect = {}) { padding -> HomeScreen(state = state, contentPadding = padding) }
}

/** A full-screen preview of Activity in [state], inside the main scaffold with Activity active. */
private fun lendActivityPreview(name: String, state: ActivityUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Activity, onSelect = {}) { padding -> ActivityScreen(state = state, contentPadding = padding) }
}
