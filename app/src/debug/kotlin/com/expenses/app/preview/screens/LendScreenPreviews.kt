package com.expenses.app.preview.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.expenses.app.lend.LoanDirection
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.activity.ActivityScreen
import com.expenses.app.ui.screens.activity.ActivityUiState
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.lend.AddLoanScreen
import com.expenses.app.ui.screens.lend.AddLoanUiState
import com.expenses.app.ui.screens.lend.BorrowPaymentScreen
import com.expenses.app.ui.screens.lend.BorrowPaymentUiState
import com.expenses.app.ui.screens.lend.EditLoanScreen
import com.expenses.app.ui.screens.lend.EditLoanUiState
import com.expenses.app.ui.screens.lend.LendPaymentScreen
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.LentPersonScreen
import com.expenses.app.ui.screens.lend.LentPersonUiState
import com.expenses.app.ui.screens.lend.LentScreen
import com.expenses.app.ui.screens.lend.LentUiState
import com.expenses.app.ui.screens.lend.LoanAddedScreen
import com.expenses.app.ui.screens.lend.LoanRepaidScreen
import com.expenses.app.ui.screens.lend.LoanRepaidUiState
import com.expenses.app.ui.screens.lend.LoanScreen
import com.expenses.app.ui.screens.lend.LoanUiState
import com.expenses.app.ui.screens.lend.PaidBackScreen
import com.expenses.app.ui.screens.lend.PaidBackUiState
import com.expenses.app.ui.screens.lend.PayBackScreen
import com.expenses.app.ui.screens.lend.PayBackUiState
import com.expenses.app.ui.screens.lend.RepaidMatchScreen
import com.expenses.app.ui.screens.lend.RepaidMatchUiState
import com.expenses.app.ui.screens.month.MonthScreen
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.review.ReviewPaymentsScreen
import com.expenses.app.ui.screens.split.SplitScreen
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.shell.MainScaffold

/**
 * Money lent to friends, parts A to D (design/spec/README.md, "0.4.0 merged", maps the numbers to screens): one entry
 * per drawn state, named after its design number, "lend-a00-home-payment-waiting" to "lend-a22-split-it-lent-payment",
 * "lend-b31-money-received-a-loan-part"
 * to "lend-b46-expense-detail-money-in-repays-two-loans" and "lend-c50-home-lent-card" to
 * "lend-c80-lent-long-names-large-amounts" (C 53 is "lend-c53-you-more-lent-to-friends" scrolled to its end; C 74, C 76
 * and C 77 are drawn scrolled to their ends). Part D's states not drawn: "lend-c69-loan-add-a-repayment-blank",
 * "lend-c77-edit-loan-below-back" and "lend-c78-edit-loan-not-lent-asked" (Delete loan on a loan from a payment). The loan
 * row of Expense detail ends in a chevron, as drawn: it opens the loan page. Not drawn:
 * "lend-a14-expense-detail-lent-part-repaid" (the row's second line for a loan with some back),
 * "lend-a15-expense-detail-not-lent-asked-added" (the text for an added payment with one repayment) and
 * "lend-c57-lent-nobody-repaid" (Repaid chosen while nobody has paid back in full) and "lend-c60-person-large-text" (C 60
 * at Android's font size 130%: each Loan Row's status under its text).
 *
 * 1.0.0 part E1 (build/keep/v1.0.0/spec-E.md, S11): "lend-e100-expense-detail-money-in-can-be-borrowed" to
 * "lend-e111-money-received-rahul-lent-me-this" (E 101 and E 111 are drawn scrolled to their ends). Not drawn:
 * "lend-e106-borrowed-from-a-friend-nobody-known-yet", "lend-e109-expense-detail-money-in-borrowed-part-repaid",
 * "lend-e109-expense-detail-money-in-borrowed-deleted", "lend-e110-expense-detail-not-borrowed-asked-repaid" and
 * "lend-e1-activity-borrowed-row".
 *
 * 1.0.0 part E2 (W4 lane 2): "lend-e115-lent-or-paid-back-a-match" to "lend-e120-paid-back-result-part" and
 * "lend-e107-paying-back-nothing-to-mark-here" (E 107 with a payment's words). Not drawn: E 115's "same-amount",
 * "less-than-the-loan", "over-two-loans", "lent-chosen" and "more-than-owed"; E 116's "no-match-one-lender" and
 * "several-lenders-match"; E 117's "none-chosen" and "loan-changed"; E 118's "none-chosen"; E 107's
 * "moved-to-another-currency"; E 120's "over-two-loans", "the-rest-lent" and "the-rest-not-counted".
 *
 * 1.0.0 part E3 (S13a): "lend-e128-lent-and-borrowed-lent-side" to "lend-e145-edit-loan-borrowed-from-money-in" and
 * "lend-e149-loan-lent-the-extra-of-a-paying-back-payment" (E 145 is drawn scrolled to its end). From E3 on, C 54 to C 59
 * and C 80 show the toggle and the title "Lent and borrowed", and C 73 to C 75 and C 77 the toggle, as the merge notes
 * of E 128, E 142 and E 144 say. Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S13a"): E 129's "loading" and
 * "one-lender"; E 133's "part-given-back"; E 134's "more-to-give-back" and "lent-all-back"; E 136's
 * "money-in-no-longer-on-this-phone"; E 140's "not-valid"; E 141's "waiting-other-loan-and-lent"; E 142's "not-valid"
 * and "no-money-in"; E 144's "side-can-change" and "delete-asked"; E 145's "not-borrowed-asked"; E 149's "edit-loan" and
 * "delete-asked".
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
    // Part B (B 30, the notifications, is the system's shade: it has no preview).
    repaidPreview("lend-b31-money-received-a-loan-part", LendSamples.repaidPart),
    repaidPreview("lend-b32-money-received-a-loan-in-full", LendSamples.repaidInFull),
    repaidPreview("lend-b33-money-received-more-than-the-loan", LendSamples.repaidSpread),
    repaidPreview("lend-b34-money-received-more-than-everything", LendSamples.repaidLeftOver),
    repaidPreview("lend-b35-money-received-a-loan-or-a-group", LendSamples.repaidLoanOrGroup),
    repaidPreview("lend-b36-money-received-who-paid-you-back", LendSamples.repaidChoose),
    repaidPreview("lend-b37-money-received-nothing-to-mark", LendSamples.repaidNothing),
    repaidPreview("lend-b38-money-received-who-paid-you-back-none-chosen", LendSamples.repaidChooseNone),
    // Not drawn (W3 deep review, questions.md BW3-10): money into a card or wallet cannot be borrowed, so no third answer.
    repaidPreview("lend-b31-money-received-a-refund-no-third-answer", LendSamples.repaidPart.copy(canBorrow = false)),
    paidBackPreview("lend-b39-paid-back-result-in-full", LendSamples.paidBackInFull),
    paidBackPreview("lend-b40-paid-back-result-part", LendSamples.paidBackPart),
    PreviewEntry(name = "lend-b41-expense-detail-money-in-can-be-marked", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailMoneyInMarkable, onEvent = {})
    },
    PreviewEntry(name = "lend-b42-expense-detail-money-in-a-repayment", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailMoneyInRepayment, onEvent = {}, canOpenLoan = true, canOpenPerson = true)
    },
    PreviewEntry(name = "lend-b43-expense-detail-not-a-repayment-asked", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailNotRepaymentAsked, onEvent = {}, canOpenLoan = true, canOpenPerson = true)
    },
    paidBackPreview("lend-b44-paid-back-result-two-loans", LendSamples.paidBackTwoLoans),
    paidBackPreview("lend-b45-paid-back-result-money-left-over", LendSamples.paidBackLeftOver),
    PreviewEntry(name = "lend-b46-expense-detail-money-in-repays-two-loans", fullScreen = true) {
        ExpenseDetailScreen(state = LendSamples.detailMoneyInTwoLoans, onEvent = {}, canOpenLoan = true, canOpenPerson = true)
    },
    // Part C (C 51 is the option not chosen; it has no preview).
    lendHomePreview("lend-c50-home-lent-card", LendSamples.homeLentCard),
    lendHomePreview("lend-c52-home-lent-not-signed-in", LendSamples.homeLentNotSignedIn),
    PreviewEntry(name = "lend-c53-you-more-lent-to-friends", fullScreen = true) {
        MainScaffold(active = MainTab.You, onSelect = {}) { padding -> YouScreen(state = LendSamples.youMoreLent, contentPadding = padding) }
    },
    lentPreview("lend-c54-lent", LendSamples.lentOpen),
    lentPreview("lend-c55-lent-repaid", LendSamples.lentRepaid),
    lentPreview("lend-c56-lent-all", LendSamples.lentAll),
    lentPreview("lend-c57-lent-nothing-still-out", LendSamples.lentNothingOut),
    lentPreview("lend-c57-lent-nobody-repaid", LendSamples.lentNobodyRepaid),
    lentPreview("lend-c58-lent-nothing-lent-yet", LentUiState.Empty()),
    lentPreview("lend-c59-lent-loading", LentUiState.Loading),
    PreviewEntry(name = "lend-c60-person", fullScreen = true) { LentPersonScreen(state = LendSamples.personRahul, onEvent = {}) },
    PreviewEntry(name = "lend-c61-person-all-repaid", fullScreen = true) { LentPersonScreen(state = LendSamples.personKiran, onEvent = {}) },
    PreviewEntry(name = "lend-c60-person-large-text", fullScreen = true) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, LARGE_TEXT_SCALE)) {
            LentPersonScreen(state = LendSamples.personRahul, onEvent = {})
        }
    },
    loanPreview("lend-c62-loan-not-repaid-from-a-payment", LendSamples.loanPriya),
    loanPreview("lend-c63-loan-part-repaid", LendSamples.loanRahulPart),
    loanPreview("lend-c64-loan-repaid", LendSamples.loanKiran),
    loanPreview("lend-c65-loan-by-hand-not-repaid", LendSamples.loanRahulByHand),
    loanPreview("lend-c66-loan-payment-no-longer-on-this-phone", LendSamples.loanPaymentGone),
    lentPreview("lend-c80-lent-long-names-large-amounts", LendSamples.lentLongNames),
    // Part D.
    loanPreview("lend-c67-loan-mark-as-repaid-asked", LendSamples.loanMarkRepaidAsked),
    loanPreview("lend-c68-loan-add-a-repayment", LendSamples.loanAddRepayment),
    loanPreview("lend-c69-loan-add-a-repayment-not-valid", LendSamples.loanAddRepaymentTooMuch),
    loanPreview("lend-c69-loan-add-a-repayment-blank", LendSamples.loanAddRepaymentBlank),
    loanPreview("lend-c70-loan-remove-a-repayment-asked", LendSamples.loanRemoveAsked),
    loanPreview("lend-c71-remind-one-loan", LendSamples.loanRemind),
    PreviewEntry(name = "lend-c72-remind-a-person-several-loans", fullScreen = true) {
        LentPersonScreen(state = LendSamples.personRemind, onEvent = {})
    },
    addLoanPreview("lend-c73-add-a-loan", LendSamples.addLoan),
    addLoanPreview("lend-c74-add-a-loan-filled", LendSamples.addLoanFilled),
    addLoanPreview("lend-c75-add-a-loan-not-valid", LendSamples.addLoanNotValid),
    editLoanPreview("lend-c76-edit-loan-from-a-payment", LendSamples.editLoanFromPayment),
    editLoanPreview("lend-c77-edit-loan-by-hand", LendSamples.editLoanByHand),
    editLoanPreview("lend-c77-edit-loan-below-back", LendSamples.editLoanBelowBack),
    editLoanPreview("lend-c78-edit-loan-delete-asked", LendSamples.editLoanDeleteAsked),
    editLoanPreview("lend-c78-edit-loan-not-lent-asked", LendSamples.editLoanNotLentAsked),
    // The version step: What's new in 0.4.0 over Home.
    lendHomePreview("lend-c79-whats-new-in-0-4-0", LendSamples.homeWhatsNew040),
    // 1.0.0 part E1 (S11): money in marked as borrowed.
    detailPreview("lend-e100-expense-detail-money-in-can-be-borrowed", LendSamples.detailCanBeBorrowed),
    detailPreview("lend-e101-expense-detail-money-in-can-be-borrowed-or-marked-as-repaid", LendSamples.detailCanBeBorrowedOrRepaid),
    borrowPreview("lend-e102-borrowed-from-a-friend-a-known-person-matches", LendSamples.borrowMatches),
    borrowPreview("lend-e103-borrowed-from-a-friend-name-from-the-money-in", LendSamples.borrowNameFromMoneyIn),
    borrowPreview("lend-e104-borrowed-from-a-friend-only-a-upi-id", LendSamples.borrowUpiOnly),
    borrowPreview("lend-e105-borrowed-from-a-friend-two-people-match", LendSamples.borrowTwoMatch),
    borrowPreview("lend-e106-borrowed-from-a-friend-nobody-chosen", LendSamples.borrowNobodyChosen),
    borrowPreview("lend-e106-borrowed-from-a-friend-nobody-known-yet", LendSamples.borrowNobodyYet),
    borrowPreview("lend-e107-nothing-to-mark-here", LendSamples.borrowCannot),
    PreviewEntry(name = "lend-e108-borrowed-result", fullScreen = true) {
        LoanAddedScreen(state = LendSamples.borrowedResult, onEvent = {})
    },
    detailPreview("lend-e109-expense-detail-money-in-borrowed", LendSamples.detailBorrowed),
    detailPreview("lend-e109-expense-detail-money-in-borrowed-part-repaid", LendSamples.detailBorrowedPartRepaid),
    detailPreview("lend-e109-expense-detail-money-in-borrowed-deleted", LendSamples.detailBorrowedDeleted),
    detailPreview("lend-e110-expense-detail-not-borrowed-asked", LendSamples.detailNotBorrowedAsked),
    detailPreview("lend-e110-expense-detail-not-borrowed-asked-repaid", LendSamples.detailNotBorrowedAskedRepaid),
    repaidPreview("lend-e111-money-received-rahul-lent-me-this", LendSamples.repaidRahulLentMe),
    lendActivityPreview("lend-e1-activity-borrowed-row", LendSamples.activityBorrowed),
    // 1.0.0 part E2 (W4 lane 2): a payment paying back money borrowed.
    payBackPreview("lend-e115-lent-or-paid-back-a-match", LendSamples.payBackMatch),
    payBackPreview("lend-e115-lent-or-paid-back-same-amount", LendSamples.payBackSameAmount),
    payBackPreview("lend-e115-lent-or-paid-back-less-than-the-loan", LendSamples.payBackLess),
    payBackPreview("lend-e115-lent-or-paid-back-over-two-loans", LendSamples.payBackTwoLoans),
    payBackPreview("lend-e115-lent-or-paid-back-lent-chosen", LendSamples.payBackLentChosen),
    payBackPreview("lend-e115-lent-or-paid-back-more-than-owed", LendSamples.payBackMoreThanOwed),
    payBackPreview("lend-e116-lent-or-paid-back-no-match", LendSamples.payBackNoMatch),
    payBackPreview("lend-e116-lent-or-paid-back-no-match-one-lender", LendSamples.payBackNoMatchOneLender),
    payBackPreview("lend-e116-lent-or-paid-back-several-lenders-match", LendSamples.payBackSeveralMatch),
    payBackPreview("lend-e117-who-did-you-pay-back", LendSamples.payBackWhoChosen),
    payBackPreview("lend-e117-who-did-you-pay-back-none-chosen", LendSamples.payBackWhoNone),
    payBackPreview("lend-e117-who-did-you-pay-back-loan-changed", LendSamples.payBackWhoChanged),
    payBackPreview("lend-e118-more-than-you-owed", LendSamples.payBackMoreThanYouOwed),
    payBackPreview("lend-e118-more-than-you-owed-none-chosen", LendSamples.payBackMoreThanYouOwedNone),
    payBackPreview("lend-e107-paying-back-nothing-to-mark-here", LendSamples.payBackCannot),
    payBackPreview("lend-e107-paying-back-moved-to-another-currency", LendSamples.payBackCannotMoved),
    gaveBackPreview("lend-e119-paid-back-result-in-full", LendSamples.gaveBackInFull),
    gaveBackPreview("lend-e120-paid-back-result-part", LendSamples.gaveBackPart),
    gaveBackPreview("lend-e120-paid-back-result-over-two-loans", LendSamples.gaveBackTwoLoans),
    gaveBackPreview("lend-e120-paid-back-result-the-rest-lent", LendSamples.gaveBackRestLent),
    gaveBackPreview("lend-e120-paid-back-result-the-rest-not-counted", LendSamples.gaveBackRestNotCounted),
    // 1.0.0 part E3 (S13a).
    lentPreview("lend-e128-lent-and-borrowed-lent-side", LendSamples.lentSideLent),
    lentPreview("lend-e129-lent-and-borrowed-borrowed-side", LendSamples.borrowedOpen),
    lentPreview("lend-e129-lent-and-borrowed-borrowed-side-loading", LentUiState.Loading, LoanDirection.BORROWED),
    lentPreview("lend-e129-lent-and-borrowed-borrowed-side-one-lender", LendSamples.borrowedOneLender),
    lentPreview("lend-e130-borrowed-all", LendSamples.borrowedAll),
    lentPreview("lend-e130-borrowed-repaid", LendSamples.borrowedRepaid),
    lentPreview("lend-e131-borrowed-nothing-still-to-give-back", LendSamples.borrowedNothingOut),
    lentPreview("lend-e131-borrowed-nothing-given-back-yet", LendSamples.borrowedNobodyGivenBack),
    lentPreview("lend-e132-borrowed-nothing-borrowed-yet", LendSamples.borrowedEmpty),
    personPreview("lend-e133-person-borrowed-only", LendSamples.personSneha),
    personPreview("lend-e133-person-borrowed-only-part-given-back", LendSamples.personSnehaPart),
    personPreview("lend-e134-person-lent-and-borrowed", LendSamples.personRahulBothWays),
    personPreview("lend-e134-person-lent-and-borrowed-more-to-give-back", LendSamples.personRahulMoreToGive),
    personPreview("lend-e134-person-lent-and-borrowed-lent-all-back", LendSamples.personRahulLentBack),
    personPreview("lend-e135-person-all-given-back", LendSamples.personVikram),
    loanPreview("lend-e136-loan-borrowed-not-repaid", LendSamples.loanSneha),
    loanPreview("lend-e136-loan-borrowed-money-in-no-longer-on-this-phone", LendSamples.loanSnehaMoneyInGone),
    loanPreview("lend-e137-loan-borrowed-part-repaid-by-a-payment", LendSamples.loanSnehaPart),
    loanPreview("lend-e138-loan-borrowed-by-hand-given-back", LendSamples.loanVikram),
    loanPreview("lend-e139-loan-mark-as-repaid-asked", LendSamples.loanSnehaMarkRepaidAsked),
    loanPreview("lend-e140-loan-add-a-repayment", LendSamples.loanSnehaAddRepayment),
    loanPreview("lend-e140-loan-add-a-repayment-not-valid", LendSamples.loanSnehaAddRepaymentTooMuch),
    loanPreview("lend-e141-loan-remove-a-repayment-from-a-payment-asked", LendSamples.loanSnehaRemoveAsked),
    loanPreview("lend-e141-loan-remove-a-repayment-waiting-other-loan-and-lent", LendSamples.loanSnehaRemoveAskedWaiting),
    addLoanPreview("lend-e142-add-a-loan-borrowed", LendSamples.addLoanBorrowed),
    addLoanPreview("lend-e142-add-a-loan-borrowed-not-valid", LendSamples.addLoanBorrowedNotValid),
    addLoanPreview("lend-e142-add-a-loan-borrowed-no-money-in", LendSamples.addLoanBorrowedNoMoneyIn),
    addLoanPreview("lend-e143-add-a-loan-money-in-from-your-bank", LendSamples.addLoanMoneyIn),
    editLoanPreview("lend-e144-edit-loan-by-hand-either-side", LendSamples.editLoanVikramLocked),
    editLoanPreview("lend-e144-edit-loan-by-hand-side-can-change", LendSamples.editLoanVikramOpen),
    editLoanPreview("lend-e144-edit-loan-delete-asked", LendSamples.editLoanVikramDeleteAsked),
    editLoanPreview("lend-e145-edit-loan-borrowed-from-money-in", LendSamples.editLoanSnehaMoneyIn),
    editLoanPreview("lend-e145-edit-loan-not-borrowed-asked", LendSamples.editLoanSnehaNotBorrowedAsked),
    loanPreview("lend-e149-loan-lent-the-extra-of-a-paying-back-payment", LendSamples.loanRestLent),
    editLoanPreview("lend-e149-edit-loan", LendSamples.editLoanRestLent),
    editLoanPreview("lend-e149-edit-loan-delete-asked", LendSamples.editLoanRestLentDeleteAsked),
)

/** A full-screen preview of a person's page in [state] (C 60, C 61; 1.0.0, E 133 to E 135). */
private fun personPreview(name: String, state: LentPersonUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    LentPersonScreen(state = state, onEvent = {})
}

/** A full-screen preview of Lent or paid back in [state] (1.0.0, E 115 to E 118, E 107). */
private fun payBackPreview(name: String, state: PayBackUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    PayBackScreen(state = state, onEvent = {})
}

/** A full-screen preview of Paid back (result) of a payment in [state] (1.0.0, E 119, E 120), its row as drawn. */
private fun gaveBackPreview(name: String, state: PaidBackUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    PaidBackScreen(state = state, onEvent = {})
}

/** A full-screen preview of Expense detail in [state] with the loan page in the app (1.0.0, E 100, E 101, E 109, E 110). */
private fun detailPreview(name: String, state: ExpenseDetailUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    ExpenseDetailScreen(state = state, onEvent = {}, canOpenLoan = true)
}

/** A full-screen preview of Borrowed from a friend in [state] (1.0.0, E 102 to E 107). */
private fun borrowPreview(name: String, state: BorrowPaymentUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    BorrowPaymentScreen(state = state, onEvent = {})
}

/** A full-screen preview of Add a loan in [state] (C 73 to C 75), with no keyboard. */
private fun addLoanPreview(name: String, state: AddLoanUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    AddLoanScreen(state = state, onEvent = {}, focusAmount = false)
}

/** A full-screen preview of Edit loan in [state] (C 76 to C 78). */
private fun editLoanPreview(name: String, state: EditLoanUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    EditLoanScreen(state = state, onEvent = {})
}

/**
 * A full-screen preview of the Lent screen in [state] (C 54 to C 59, C 80; 1.0.0, E 128 to E 132), the toggle on [side]
 * (the state's own side when it has one).
 */
private fun lentPreview(name: String, state: LentUiState, side: LoanDirection? = null): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    if (side != null) LentScreen(state = state, onEvent = {}, side = side) else LentScreen(state = state, onEvent = {})
}

/** A full-screen preview of a loan's page in [state] (C 62 to C 71). */
private fun loanPreview(name: String, state: LoanUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    LoanScreen(state = state, onEvent = {})
}

/** A full-screen preview of Money received for a loan in [state] (B 31 to B 38). */
private fun repaidPreview(name: String, state: RepaidMatchUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    RepaidMatchScreen(state = state, onEvent = {})
}

/** A full-screen preview of Paid back (result) in [state] (B 39, B 40, B 44, B 45), its "See everything you lent" as drawn. */
private fun paidBackPreview(name: String, state: LoanRepaidUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    LoanRepaidScreen(state = state, onEvent = {})
}

/** A full-screen preview of Home in [state], inside the main scaffold with Home active. */
private fun lendHomePreview(name: String, state: HomeUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Home, onSelect = {}) { padding -> HomeScreen(state = state, contentPadding = padding) }
}

/** A full-screen preview of Activity in [state], inside the main scaffold with Activity active. */
private fun lendActivityPreview(name: String, state: ActivityUiState): PreviewEntry = PreviewEntry(name = name, fullScreen = true) {
    MainScaffold(active = MainTab.Activity, onSelect = {}) { padding -> ActivityScreen(state = state, contentPadding = padding) }
}

/** Android's font size "Large" (130%), for the states that change with it. */
private const val LARGE_TEXT_SCALE = 1.3f
