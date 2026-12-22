package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.month.MonthUiState
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.split.SplitScreen
import com.expenses.app.ui.shell.MainScaffold

/**
 * 1.0.0 part E2 wired in (S12; build/keep/v1.0.0/spec-E.md E 112 to E 114, E 121 to E 127): one entry per drawn state,
 * named after its design number, "lend-e112-home-a-payment-to-someone-you-borrowed-from" to
 * "lend-e127-month-view-paid-back-not-counted". Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S12"):
 * "lend-e112-home-no-match", "lend-e112-home-two-loans-open", E 121's "over-two-loans", "the-rest-not-counted" and
 * "the-rest-lent", E 122's "added", "ignored" and "the-rest-lent", "lend-e126-activity-search-sneha", E 127's
 * "lent-and-paid-back", "card-bill-and-paid-back" and "paid-back-only", and "lend-e2-expense-detail-added-lent-or-paid-back"
 * (plan-1.0.md 2.4).
 */
val payBackWiringPreviews: List<PreviewEntry> = listOf(
    homePreview("lend-e112-home-a-payment-to-someone-you-borrowed-from", LendSamples.homePayBack),
    homePreview("lend-e112-home-no-match", LendSamples.homePayBackNoMatch),
    homePreview("lend-e112-home-two-loans-open", LendSamples.homePayBackTwoLoans),
    PreviewEntry(name = "lend-e113-review-payments-something-borrowed-open", fullScreen = true) {
        ReviewPaymentsScreen(state = LendSamples.reviewPayBack, onEvent = {}, reduceMotion = false)
    },
    PreviewEntry(name = "lend-e114-add-to-expenses-something-borrowed-open", fullScreen = true) {
        AddToExpensesScreen(state = LendSamples.addToExpensesPayBack, onEvent = {})
    },
    detailPreview("lend-e121-expense-detail-paid-back", LendSamples.detailGaveBack),
    detailPreview("lend-e121-expense-detail-paid-back-over-two-loans", LendSamples.detailGaveBackTwoLoans),
    detailPreview("lend-e121-expense-detail-paid-back-the-rest-not-counted", LendSamples.detailGaveBackRestNotCounted),
    detailPreview("lend-e121-expense-detail-paid-back-the-rest-lent", LendSamples.detailGaveBackRestLent),
    detailPreview("lend-e122-expense-detail-not-a-repayment-asked", LendSamples.detailNotGaveBackAsked),
    detailPreview("lend-e122-expense-detail-not-a-repayment-asked-added", LendSamples.detailNotGaveBackAskedAdded),
    detailPreview("lend-e122-expense-detail-not-a-repayment-asked-ignored", LendSamples.detailNotGaveBackAskedIgnored),
    detailPreview("lend-e122-expense-detail-not-a-repayment-asked-the-rest-lent", LendSamples.detailNotGaveBackAskedRestLent),
    detailPreview("lend-e2-expense-detail-added-lent-or-paid-back", LendSamples.detailAddedPayBack),
    PreviewEntry(name = "lend-e123-review-payments-all-sorted-one-paid-back", fullScreen = true) {
        ReviewPaymentsScreen(state = LendSamples.reviewSortedPaidBack, onEvent = {})
    },
    PreviewEntry(name = "lend-e124-add-to-expenses-already-sorted-paid-back", fullScreen = true) {
        AddToExpensesScreen(state = LendSamples.addToExpensesPaidBack, onEvent = {})
    },
    PreviewEntry(name = "lend-e125-split-it-paid-back", fullScreen = true) {
        SplitScreen(state = LendSamples.splitPaidBack, onEvent = {})
    },
    activityPreview("lend-e126-activity-borrowed-and-paid-back-rows", LendSamples.activityGaveBack),
    activityPreview("lend-e126-activity-search-sneha", LendSamples.activitySearchGaveBack),
    monthPreview("lend-e127-month-view-paid-back-not-counted", LendSamples.monthPaidBack),
    monthPreview("lend-e127-month-view-lent-and-paid-back", LendSamples.monthPaidBackAndLent),
    monthPreview("lend-e127-month-view-card-bill-and-paid-back", LendSamples.monthPaidBackAndCardBill),
    monthPreview("lend-e127-month-view-paid-back-only", LendSamples.monthPaidBackOnly),
)

/** A full-screen preview of Home in [state], inside the main scaffold with Home active. */
private fun homePreview(name: String, state: HomeUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Home, onSelect = {}) { padding -> HomeScreen(state = state, contentPadding = padding) }
}

/** A full-screen preview of Expense detail in [state] with the loan and person pages in the app. */
private fun detailPreview(name: String, state: ExpenseDetailUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    ExpenseDetailScreen(state = state, onEvent = {}, canOpenLoan = true, canOpenPerson = true)
}

/** A full-screen preview of Activity in [state], inside the main scaffold with Activity active. */
private fun activityPreview(name: String, state: ActivityUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Activity, onSelect = {}) { padding -> ActivityScreen(state = state, contentPadding = padding) }
}

/** A full-screen preview of Month view in [state]. */
private fun monthPreview(name: String, state: MonthUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MonthScreen(state = state)
}
