package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.PayBackFace
import com.expenses.app.notify.PaymentApp
import java.time.YearMonth

/** What Add to expenses (design 02-everyday/05-add-to-expenses) shows. */
sealed interface AddToExpensesUiState {
    /** The payment is being read. */
    data object Loading : AddToExpensesUiState

    /** No payment has this id any more. */
    data object Gone : AddToExpensesUiState

    /**
     * The payment was already added or ignored, for example from the notification.
     *
     * @param expenseId the payment's id.
     * @param added true when it is in the expenses, false when it was ignored or lent.
     * @param lent true when it was marked as lent to a friend (design/spec/screens/02-everyday 253).
     * @param paidBack 1.0.0 part E2 (S12, E 124): true when it was marked as paying back money borrowed.
     * @param movedTo 1.0.0 part G (S18, plan-1.0.md 1.4): the currency it was marked as moved to, or null.
     */
    data class AlreadySorted(
        val expenseId: Long,
        val added: Boolean,
        val lent: Boolean = false,
        val paidBack: Boolean = false,
        val movedTo: String? = null,
    ) : AddToExpensesUiState

    /**
     * The person just added the payment; the screen moves on to Expense added.
     *
     * @param expenseId the payment's id.
     */
    data class Added(val expenseId: Long) : AddToExpensesUiState

    /**
     * The form for a payment waiting for a decision.
     *
     * @param amountMinor the amount paid, in paise.
     * @param time when it was paid.
     * @param account the account it came from, or null.
     * @param paidWith how it was paid, shown when there is no account.
     * @param payee the "Paid to" field as typed; filled with the merchant from the SMS.
     * @param category the chosen category; the guess at first.
     * @param scope Just me or Family.
     * @param note the note field as typed.
     * @param alwaysThisCategory whether "Do this every time" is on.
     * @param month the month the payment counts in, for "Add to November".
     * @param saving true while the payment is being added; the button ignores more taps.
     * @param custom the person's own category the payment is in, shown in place of [category]; null for a built-in one.
     * @param currency 1.0.0: the payment's own currency (an ISO 4217 code), whose mark the amount is written with.
     * @param app 1.0.0 part A: the listed app whose notification the payment was read from, or null for an SMS's: the
     * Tag reads "From a notification" and the line under the amount names the app (design/spec/v1.0.0 A 16).
     * @param payBack 1.0.0 part E2 (S12; build/keep/v1.0.0/spec-E.md b6, b7, E 114): non-null when the payment can be
     * paying back money borrowed: the second Ghost reads "Lent or paid back" and opens the chooser, and the hint shows
     * under the header's account line.
     * @param lendable 1.0.0 part G (S18; questions.md CL-2): true when the payment can be lent ("Lent to a friend" or "Lent
     * or paid back" shows): in rupees or a currency the person added ([com.expenses.app.lend.LendMath.canLend]).
     */
    @Immutable
    data class Form(
        val amountMinor: Long,
        val time: PaymentTime,
        val account: PaymentAccount?,
        val paidWith: PaidWith,
        val payee: String,
        val category: Category,
        val scope: ExpenseScope,
        val note: String,
        val alwaysThisCategory: Boolean,
        val month: YearMonth,
        val saving: Boolean,
        val custom: CustomCategory? = null,
        val currency: String = Expense.INR,
        val app: PaymentApp? = null,
        val payBack: PayBackFace? = null,
        val lendable: Boolean = true,
    ) : AddToExpensesUiState {
        /** 1.0.0 part G (S18, R2): "Split it instead" only for a rupee payment; groups are in rupees. */
        val splittable: Boolean get() = currency == Expense.INR

        /**
         * Whether Count it in (Just me / Family) is offered: for spending in rupees only. A card bill payment counts for
         * nobody, and Family is rupees only (W9 review, BW9-2; spec-G.md decision 7, R12): a payment in another currency
         * is added Just me.
         */
        val choosesScope: Boolean get() = category.countsAsSpending && currency == Expense.INR

        /** Who it is added for, as [choosesScope] allows: Just me where Count it in is not offered. */
        val countedScope: ExpenseScope get() = countedScope(category, scope, currency)
    }
}

/** Everything the person can do on Add to expenses. */
sealed interface AddToExpensesEvent {
    /** The "Paid to" field changed to [text]. */
    data class PayeeChanged(val text: String) : AddToExpensesEvent

    /**
     * The category chip [category] was tapped.
     *
     * @param customId the person's own category, with [category] Other; null for a built-in one.
     */
    data class CategoryChosen(val category: Category, val customId: Long? = null) : AddToExpensesEvent

    /** "More" was tapped: open Choose category. */
    data object MoreCategories : AddToExpensesEvent

    /** Just me or Family was tapped. */
    data class ScopeChosen(val scope: ExpenseScope) : AddToExpensesEvent

    /** The note field changed to [text]. */
    data class NoteChanged(val text: String) : AddToExpensesEvent

    /** "Do this every time" was switched to [on]. */
    data class AlwaysThisCategoryChanged(val on: Boolean) : AddToExpensesEvent

    /** "Add to <month>" was tapped. */
    data object Add : AddToExpensesEvent

    /** "Split it instead" was tapped: open Split it for the payment. Handled by the caller. */
    data object Split : AddToExpensesEvent

    /** "Lent to a friend" was tapped: open Lent to a friend for the payment (A 03). Handled by the caller. */
    data object Lend : AddToExpensesEvent

    /**
     * 1.0.0 part E2 (S12, E 114): "Lent or paid back" was tapped on a payment that can be paying back: open Lent or paid
     * back for it. Handled by the caller.
     */
    data object PayBack : AddToExpensesEvent

    /** "See expense" on an already added payment was tapped. */
    data object SeeExpense : AddToExpensesEvent

    /** The back button was tapped. */
    data object Back : AddToExpensesEvent
}
