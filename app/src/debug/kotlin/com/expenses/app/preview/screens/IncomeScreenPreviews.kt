package com.expenses.app.preview.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.income.CountAsIncomeSheet
import com.expenses.app.ui.screens.income.CountAsIncomeUiState
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.payment.ChooseCategoryScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import java.time.LocalDateTime

/** H 246's money in: ₹200 from Rahul Menon, read from a Google Pay notification today at 8:40. */
private val rahulFromGooglePay = IncomeSamples.sunita
    .copy(payer = "Rahul Menon", amountMinor = 20_000, category = null, at = LocalDateTime.of(2026, 11, 16, 8, 40))
    .details()

/**
 * Money in and income pages (1.0.0 part I, build/keep/v1.0.0/spec-I.md; design/spec/v1.0.0 I 283 to I 296; S21), one
 * entry per drawn state, named after the design's number: "income-i283-money-in-s-page-with-count-as-income",
 * "income-i284-count-as-income-salary-every-time-on", "income-i285-count-as-income-a-person-gift",
 * "income-i286-count-as-income-typed-already", "income-i287-count-as-income-looks-like-a-refund",
 * "income-i288-counted-the-page-as-income", "income-i289-income-s-page-counted-by-itself",
 * "income-i290-income-s-page-from-a-notification-by-your-rule", "income-i291-income-s-page-typed-by-hand",
 * "income-i291c-income-s-page-no-name", "income-i292-not-income-asked", "income-i293-income-s-page-in-edit-typed",
 * "income-i294-delete-this-income-asked", "income-i295-count-as-income-from-an-email" and
 * "income-i296-choose-category-on-an-income". The sample is [IncomeSamples]: Monday 16 Nov 2026, Lumen's ₹12,000,
 * Bluepeak's ₹85,000 salary, Mom's ₹2,000.
 *
 * The frames of A, E and H this step changes keep their own names: "payment-a15-…", "lend-e100-…", "lend-e101-…",
 * "payment-h246-…", "lend-e108-borrowed-result", "lend-e143-…" and "currency-g187-…"; E 101 and H 246 are drawn at the
 * end of their page as "income-e101-…-end-of-the-page" and "income-h246-…-end-of-the-page".
 *
 * Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S21"): "income-i285-nothing-chosen" (the sheet's error line),
 * "income-i284-own-account", "income-i284-no-payer", "income-i284-us-dollars", "income-i288-counted-once" (without
 * Every time), "income-i292-not-counted" (the bar after "Not income"), "income-i292-switch-on", "income-i292-no-switch",
 * "income-i293-edit-read", "income-i294-delete-read", "income-i294-deleted" (the page of a deleted income),
 * "income-i291-us-dollars" and "income-i296-choose-category-on-a-typed-income" (no line about "Not income").
 */
val incomeScreenPreviews: List<PreviewEntry> = listOf(
    detail("income-i283-money-in-s-page-with-count-as-income", IncomeSamples.detailCountable),
    sheet("income-i284-count-as-income-salary-every-time-on", IncomeSamples.detailCountable, IncomeSamples.sheetSalary),
    sheet(
        "income-i285-count-as-income-a-person-gift",
        IncomeSamples.detailCountable.copy(details = IncomeSamples.priya.details()),
        IncomeSamples.sheetGift,
    ),
    sheet(
        "income-i286-count-as-income-typed-already",
        IncomeSamples.detailCountable.copy(details = IncomeSamples.bluepeak.copy(category = null).details()),
        IncomeSamples.sheetTypedAlready,
    ),
    sheet(
        "income-i287-count-as-income-looks-like-a-refund",
        IncomeSamples.detailCountable.copy(details = IncomeSamples.amazon.details()),
        IncomeSamples.sheetRefund,
    ),
    detail("income-i288-counted-the-page-as-income", IncomeSamples.detailCounted),
    detail("income-i289-income-s-page-counted-by-itself", IncomeSamples.detailCountedByItself),
    detail("income-i290-income-s-page-from-a-notification-by-your-rule", IncomeSamples.detailFromNotification),
    detail("income-i291-income-s-page-typed-by-hand", IncomeSamples.detailTyped),
    detail("income-i291c-income-s-page-no-name", IncomeSamples.detailTypedNoName),
    detail("income-i292-not-income-asked", IncomeSamples.detailNotIncomeAsked),
    detail("income-i293-income-s-page-in-edit-typed", IncomeSamples.detailEditTyped),
    detail("income-i294-delete-this-income-asked", IncomeSamples.detailDeleteAsked),
    sheet("income-i295-count-as-income-from-an-email", IncomeSamples.detailFromEmail, IncomeSamples.sheetEmail),
    PreviewEntry(name = "income-i296-choose-category-on-an-income", fullScreen = true) {
        ChooseCategoryScreen(state = IncomeSamples.chooseCategory, onEvent = {})
    },
    // The changed frames that are drawn scrolled to their end.
    detail("income-e101-expense-detail-money-in-end-of-the-page", LendSamples.detailCanBeBorrowedOrRepaid, atEnd = true),
    detail(
        "income-h246-expense-detail-money-in-from-a-notification-end-of-the-page",
        LendSamples.detailCanBeBorrowedOrRepaid.copy(details = rahulFromGooglePay),
        atEnd = true,
    ),
    // Not drawn.
    sheet("income-i285-nothing-chosen", IncomeSamples.detailCountable.copy(details = IncomeSamples.priya.details()), IncomeSamples.sheetNothingChosen),
    sheet("income-i284-own-account", IncomeSamples.detailCountable, IncomeSamples.sheetOwnAccount),
    sheet("income-i284-no-payer", IncomeSamples.detailNoPayer, IncomeSamples.sheetNoPayer),
    sheet("income-i284-us-dollars", IncomeSamples.detailDollars.copy(income = null, countable = true), IncomeSamples.sheetDollars),
    detail("income-i288-counted-once", IncomeSamples.detailCountedOnce),
    detail("income-i292-not-counted", IncomeSamples.detailNotCounted),
    detail("income-i292-switch-on", IncomeSamples.detailNotIncomeAskedStop),
    detail("income-i292-no-switch", IncomeSamples.detailNotIncomeAskedNoSwitch),
    detail("income-i293-edit-read", IncomeSamples.detailEditRead),
    detail("income-i294-delete-read", IncomeSamples.detailDeleteAskedRead),
    detail("income-i294-deleted", IncomeSamples.detailDeleted),
    detail("income-i291-us-dollars", IncomeSamples.detailDollars),
    PreviewEntry(name = "income-i296-choose-category-on-a-typed-income", fullScreen = true) {
        ChooseCategoryScreen(state = IncomeSamples.chooseCategoryTyped, onEvent = {})
    },
)

/** A full-screen preview of Expense detail in [state], with the loan page in the app; [atEnd] draws the end of the page. */
private fun detail(name: String, state: ExpenseDetailUiState, atEnd: Boolean = false): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        val scroll = rememberScrollState()
        // Once the page is measured its end is known; scroll there before the capture.
        if (atEnd) LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        ExpenseDetailScreen(state = state, onEvent = {}, canOpenLoan = true, scrollState = scroll)
    }

/** A full-screen preview of the Count as income sheet in [state] over money in's page [under], as the design draws it. */
private fun sheet(name: String, under: ExpenseDetailUiState, state: CountAsIncomeUiState.Shown): PreviewEntry =
    PreviewEntry(name = name, fullScreen = true) {
        Box(modifier = Modifier.fillMaxSize()) {
            ExpenseDetailScreen(state = under, onEvent = {}, canOpenLoan = true)
            CountAsIncomeSheet(state = state, onEvent = {})
        }
    }
