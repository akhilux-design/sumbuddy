package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.BorrowRefusal
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime

/** What Borrowed from a friend (1.0.0, build/keep/v1.0.0/spec-E.md E 102 to E 107) shows. */
sealed interface BorrowPaymentUiState {
    /** The money in and the people are being read. */
    data object Loading : BorrowPaymentUiState

    /**
     * Nothing to mark here (E 107): the money in cannot be marked as borrowed (any more).
     *
     * @param reason why (spec-E.md b3); [BorrowRefusal.NOT_MONEY_IN] says what [BorrowRefusal.GONE] says.
     */
    data class Cannot(val reason: BorrowRefusal) : BorrowPaymentUiState

    /**
     * The money in was just marked as borrowed: the caller moves on to Borrowed (result, E 108).
     *
     * @param loanId the new borrowed loan.
     */
    data class Borrowed(val loanId: Long) : BorrowPaymentUiState

    /**
     * The form (E 102 to E 106).
     *
     * @param header the money in, read-only, at the top.
     * @param picker the Name field and the PEOPLE rows, on the Borrowed side.
     * @param note the note field as typed.
     * @param upiOnly true when the SMS printed only a UPI ID, nobody matches it, nobody is chosen and the Name field is
     * empty (E 104): "The bank showed only a UPI ID. Type who it was from." under Name.
     * @param matching how many people match the money in while two or more do, nobody is chosen and nothing is typed
     * (E 105): "2 people match. Choose who it was from." under PEOPLE; 0 otherwise.
     * @param showError true after "Mark as borrowed" with nobody chosen (E 106): "Choose who you borrowed it from." until
     * someone is chosen.
     * @param saving true while the loan is written; "Mark as borrowed" does nothing more meanwhile.
     * @param refusedSubmits how many times "Mark as borrowed" was refused for want of a person; each one plays the reject
     * haptic.
     */
    @Immutable
    data class Form(
        val header: BorrowHeader,
        val picker: PersonPickerState,
        val note: String,
        val upiOnly: Boolean = false,
        val matching: Int = 0,
        val showError: Boolean = false,
        val saving: Boolean = false,
        val refusedSubmits: Int = 0,
    ) : BorrowPaymentUiState
}

/**
 * The money in at the top of Borrowed from a friend: "FROM SMS", "+₹1,000", "Today 8:15 · HDFC Bank ••4521", "From Rahul
 * Menon".
 *
 * @param amountMinor the whole amount, in minor units of [currency]; the loan's amount.
 * @param time when it came in.
 * @param account the account it came into, or null.
 * @param paidWith how it came in, named when there is no account.
 * @param from who it came from as the SMS printed it (the name, else the UPI ID), or null (the "From" line is then left
 * out).
 * @param typed true for money in typed in by hand: the tag reads "Added by hand".
 * @param currency the money in's currency, the loan's (spec-E.md b13).
 * @param app 1.0.0 part A: the listed app whose notification the money in was read from, or null: the tag reads "From a
 * notification" and the line under the amount names the app, as on Lent to a friend.
 */
@Immutable
data class BorrowHeader(
    val amountMinor: Long,
    val time: PaymentTime,
    val account: PaymentAccount?,
    val paidWith: PaidWith,
    val from: String?,
    val typed: Boolean = false,
    val currency: String = Expense.INR,
    val app: PaymentApp? = null,
)

/** Everything the person can do on Borrowed from a friend. */
sealed interface BorrowPaymentEvent {
    /** The Name field changed to [text]. */
    data class QueryChanged(val text: String) : BorrowPaymentEvent

    /** A person's row was tapped. */
    data class PersonPicked(val key: String) : BorrowPaymentEvent

    /** "Add “Sneha Rao”" was tapped. */
    data object NewPersonPicked : BorrowPaymentEvent

    /** The note field changed to [text]. */
    data class NoteChanged(val text: String) : BorrowPaymentEvent

    /** "Mark as borrowed". */
    data object Mark : BorrowPaymentEvent

    /** The back button, or "Go back" on Nothing to mark here. Handled by the caller. */
    data object Back : BorrowPaymentEvent
}
