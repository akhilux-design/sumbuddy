package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.CannotLend
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime

/** What Lent to a friend (design/spec/screens/02-everyday 254, 256 to 260) shows. */
sealed interface LendPaymentUiState {
    /** The payment and the people are being read. */
    data object Loading : LendPaymentUiState

    /**
     * Nothing to mark here (A 12): the payment cannot be lent (any more).
     *
     * @param reason why; [CannotLend.NOT_A_PAYMENT] says what [CannotLend.GONE] says (questions.md D4).
     */
    data class Cannot(val reason: CannotLend) : LendPaymentUiState

    /**
     * The payment was just marked as lent: the caller moves on to Lent (result, A 13).
     *
     * @param loanId the new loan.
     */
    data class Lent(val loanId: Long) : LendPaymentUiState

    /**
     * The form (A 06 to A 10).
     *
     * @param header the payment, read-only, at the top.
     * @param picker the Name field and the PEOPLE rows.
     * @param note the note field as typed.
     * @param showError true after "Mark as lent" with nobody chosen (A 09): "Choose who you lent it to." until someone
     * is chosen.
     * @param saving true while the loan is written; "Mark as lent" does nothing more meanwhile.
     * @param refusedSubmits how many times "Mark as lent" was refused for want of a person; each one plays the reject
     * haptic.
     */
    @Immutable
    data class Form(
        val header: LendHeader,
        val picker: PersonPickerState,
        val note: String,
        val showError: Boolean = false,
        val saving: Boolean = false,
        val refusedSubmits: Int = 0,
    ) : LendPaymentUiState
}

/**
 * The payment at the top of Lent to a friend: "FROM SMS", "₹2,500", "Today 9:12 · HDFC Bank ••4521", "Paid to Priya
 * Nair".
 *
 * @param amountMinor the whole amount, in paise; the loan's amount.
 * @param time when it was paid.
 * @param account the account it came from, or null.
 * @param paidWith how it was paid, named when there is no account.
 * @param payee who was paid, or null when the payment names nobody (the "Paid to" line is then left out).
 * @param typed true for a payment typed in by hand: the tag reads "Added by hand".
 * @param currency 1.0.0: the payment's currency, the loan's (spec-G.md b10).
 * @param app 1.0.0 part A: the listed app whose notification the payment was read from, or null: the tag reads "From a
 * notification" and the line under the amount names the app, as on Add to expenses (design/spec/README.md A 16).
 */
@Immutable
data class LendHeader(
    val amountMinor: Long,
    val time: PaymentTime,
    val account: PaymentAccount?,
    val paidWith: PaidWith,
    val payee: String?,
    val typed: Boolean = false,
    val currency: String = Expense.INR,
    val app: PaymentApp? = null,
)

/**
 * The person picker (A 06 to A 09; Add a loan and Edit loan use it again): the Name field, and the people it lists.
 *
 * @param query the Name field as typed.
 * @param rows the people listed, filtered by [query]: the person the payment names first, then people lent to before,
 * then friends from the person's groups.
 * @param newName the typed name when it is nobody listed: the row "Add “Sneha”" / "New person" shows first; null for none.
 * @param newChosen true when that new person is the one chosen.
 * @param nobodyYet true when there is nobody to list at all and nothing is typed (A 08): the PEOPLE label and rows are
 * left out, and a line says to type the name.
 * @param newFromMoneyIn 1.0.0 (spec-E.md b5, E 103): true while [newName] is the name cleaned from the money in: its row
 * says "Name on the money in" in place of "New person".
 */
@Immutable
data class PersonPickerState(
    val query: String,
    val rows: List<PickerRow>,
    val newName: String? = null,
    val newChosen: Boolean = false,
    val nobodyYet: Boolean = false,
    val newFromMoneyIn: Boolean = false,
) {
    /** True when someone is chosen: a listed person or the new one. */
    val anyoneChosen: Boolean get() = newChosen || rows.any { it.chosen }
}

/**
 * One person in the picker, as a Person Choice row: "Priya" / "Matches the name on the payment".
 *
 * @param key tells the rows apart and is sent back when the row is tapped.
 * @param name the name the row shows (the short name).
 * @param initial the letter in the avatar.
 * @param avatarColor the avatar's colour.
 * @param line the line under the name.
 * @param chosen true for the person chosen.
 */
@Immutable
data class PickerRow(
    val key: String,
    val name: String,
    val initial: String,
    val avatarColor: AvatarColor,
    val line: PickerLine,
    val chosen: Boolean,
)

/** The line under a person's name in the picker. */
@Immutable
sealed interface PickerLine {
    /** "Matches the name on the payment". */
    data object MatchesPayment : PickerLine

    /** "₹6,500 still to come back" ([outMinor] in minor units of [currency], 1.0.0). */
    data class StillOut(val outMinor: Long, val currency: String = Expense.INR) : PickerLine

    /** "Paid back everything", in every currency. */
    data object PaidBack : PickerLine

    /** "From your groups": a friend from a group never lent to. */
    data object FromGroups : PickerLine

    /** 1.0.0 (spec-E.md b5), the Borrowed side: "Matches the name on the money in" (E 102). */
    data object MatchesMoneyIn : PickerLine

    /** The Borrowed side: "₹3,000 still to give back" ([outMinor] in minor units of [currency]). */
    data class StillToGiveBack(val outMinor: Long, val currency: String = Expense.INR) : PickerLine

    /** The Borrowed side: "Gave back everything", in every currency. */
    data object GaveBack : PickerLine

    /**
     * "Lent to before": on the Borrowed side someone only lent to; on the Lent side someone who owes nothing in the
     * currency open but does in another.
     */
    data object LentBefore : PickerLine

    /**
     * "Borrowed from before": on the Lent side someone only borrowed from (b11: never their borrowed figure); on the
     * Borrowed side someone with nothing to give back in the currency open but something in another.
     */
    data object BorrowedBefore : PickerLine
}

/** Everything the person can do on Lent to a friend. */
sealed interface LendPaymentEvent {
    /** The Name field changed to [text]. */
    data class QueryChanged(val text: String) : LendPaymentEvent

    /** A person's row was tapped. */
    data class PersonPicked(val key: String) : LendPaymentEvent

    /** "Add “Sneha”" was tapped. */
    data object NewPersonPicked : LendPaymentEvent

    /** The note field changed to [text]. */
    data class NoteChanged(val text: String) : LendPaymentEvent

    /** "Mark as lent". */
    data object Mark : LendPaymentEvent

    /** The back button, or "Go back" on Nothing to mark here. Handled by the caller. */
    data object Back : LendPaymentEvent
}
