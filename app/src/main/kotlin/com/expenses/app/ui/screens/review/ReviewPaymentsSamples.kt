package com.expenses.app.ui.screens.review

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Sample Review payments states with the payments and amounts drawn in the design, for previews. */
object ReviewPaymentsSamples {
    private val swiggy = ReviewCard(
        id = 2,
        amountMinor = 45_000,
        payee = "Swiggy",
        time = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 21, 12), today = LocalDate.of(2026, 11, 16)),
        account = PaymentAccount(name = "HDFC", type = AccountType.CREDIT_CARD, last4 = "4521", upiId = null),
        paidWith = PaidWith.CARD,
        category = Category.FOOD,
    )

    /** Design 34: the third of 14 payments, with Undo. */
    val reviewing: ReviewPaymentsUiState.Reviewing = ReviewPaymentsUiState.Reviewing(
        card = swiggy,
        cardsBehind = 2,
        position = 3,
        total = 14,
        canUndo = true,
        addAll = null,
    )

    /** v0.3.3 design 09: the Edit payment sheet over the card, with Family and a note chosen. */
    val editPayment: ReviewPaymentsUiState.Reviewing = reviewing.copy(
        edit = ReviewEdit(
            card = swiggy,
            payee = "Swiggy",
            category = Category.FOOD,
            scope = ExpenseScope.FAMILY,
            note = "Friday dinner",
            alwaysThisCategory = false,
        ),
    )

    /**
     * Not drawn: the Edit payment sheet for the card bill payment of v0.3.3 97 (₹24,300 from HDFC Bank ••4521 to the
     * HDFC Millennia card): Card bill, Food and More on one line, no Count it in, and "Do this every time" without
     * Family although the payment waited as Family.
     */
    val editCardBillPayment: ReviewPaymentsUiState.Reviewing = run {
        val card = swiggy.copy(
            id = 4,
            amountMinor = 2_430_000,
            payee = "HDFC Millennia ••2217",
            time = PaymentTime(at = LocalDateTime.of(2026, 11, 18, 10, 5), today = LocalDate.of(2026, 11, 18)),
            account = PaymentAccount(name = "HDFC", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null),
            paidWith = PaidWith.BANK_TRANSFER,
            category = Category.CARD_BILL,
            scope = ExpenseScope.FAMILY,
        )
        reviewing.copy(
            card = card,
            edit = ReviewEdit(
                card = card,
                payee = "HDFC Millennia ••2217",
                category = Category.CARD_BILL,
                scope = ExpenseScope.FAMILY,
                note = "",
                alwaysThisCategory = true,
            ),
        )
    }

    /** v0.3.3 design 10: the card after Save, with the Count it in and Note rows. */
    val detailsSaved: ReviewPaymentsUiState.Reviewing = reviewing.copy(
        card = swiggy.copy(scope = ExpenseScope.FAMILY, note = "Friday dinner"),
    )

    /** v0.3.3 design 11: a payment that waits as Family (a "Do this every time" rule), with no note. */
    val countsInFamily: ReviewPaymentsUiState.Reviewing = reviewing.copy(
        card = swiggy.copy(
            id = 3,
            amountMinor = 234_000,
            payee = "BigBasket",
            time = PaymentTime(at = LocalDateTime.of(2026, 11, 16, 18, 40), today = LocalDate.of(2026, 11, 16)),
            category = Category.GROCERIES,
            scope = ExpenseScope.FAMILY,
        ),
        position = 4,
    )

    /** Design 37: the Add all sheet over the first of 14 payments. */
    val addAll: ReviewPaymentsUiState.Reviewing = reviewing.copy(
        position = 1,
        canUndo = false,
        addAll = AddAllSummary(
            count = 14,
            totalMinor = 864_000,
            byCategory = listOf(
                CategoryTotal(Category.FOOD, 6, 218_000),
                CategoryTotal(Category.GROCERIES, 3, 392_000),
                CategoryTotal(Category.TRAVEL, 4, 114_000),
                CategoryTotal(Category.SHOPPING, 1, 140_000),
            ),
        ),
    )

    /** Design 38: 12 added and 2 ignored. */
    val sorted: ReviewPaymentsUiState.Sorted = ReviewPaymentsUiState.Sorted(
        addedCount = 12,
        addedMinor = 719_000,
        ignoredCount = 2,
        month = YearMonth.of(2026, 11),
        addedAllInMonth = true,
        monthTotalMinor = 2_543_000,
    )

    /**
     * Not drawn: All sorted after a run that added a ₹450 Swiggy payment and a ₹24,300 card bill payment. The card bill
     * is added but not counted, so the amount leaves it out (as "November so far" does) and the line says so in words.
     */
    val sortedWithCardBill: ReviewPaymentsUiState.Sorted = ReviewPaymentsUiState.Sorted(
        addedCount = 2,
        addedMinor = 45_000,
        ignoredCount = 0,
        month = YearMonth.of(2026, 11),
        addedAllInMonth = true,
        monthTotalMinor = 1_824_000,
        notCountedCount = 1,
    )
}
