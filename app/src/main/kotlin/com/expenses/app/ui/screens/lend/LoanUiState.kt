package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanStatus
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.LocalDate
import java.time.YearMonth

/** What a loan's page (design/spec/screens/03-getting-paid-back 47, 48, 50 to 52) shows. */
@Immutable
sealed interface LoanUiState {
    /** The loan is being read. */
    data object Loading : LoanUiState

    /** The loan is deleted ("Delete loan", "Not lent"): the caller goes back to the person's page, or to Lent. */
    data object Gone : LoanUiState

    /**
     * The loan: who, how much and where it stands at the top; what is still out, the day, the note and the payment it
     * came from in one card; what came back under PAID BACK.
     *
     * @param loanId the loan.
     * @param personId who it was lent to.
     * @param shortName their short name ("Lent to Priya").
     * @param initial the letter in the avatar.
     * @param avatarColor the avatar's colour.
     * @param amountMinor the loan's amount.
     * @param status where it stands (the Loan Status pill).
     * @param outMinor what is still to come back.
     * @param backMinor what came back.
     * @param lentOn the day it was lent ("16 Nov 2026" / "Lent on").
     * @param note the loan's note, or null ("No note").
     * @param source the payment it came from, by hand, or a payment no longer on this phone.
     * @param repaidOn the day of the last repayment once it is repaid ("Paid back in full" / "On 1 Nov"), else null.
     * @param repayments what came back, oldest first.
     * @param today today, for the years of the repayments' days.
     * @param asking the question open over the page (C 67, C 70), or null.
     * @param sheet the sheet open over the page (C 68, C 69, C 71), or null.
     * @param done how many repayments the page has written (Mark as repaid, Add a repayment); each plays the confirm
     * haptic.
     * @param currency 1.0.0: the loan's currency (an ISO 4217 code): its amounts, its repayments and the typed repayment
     * are in it (spec-G.md b10).
     * @param direction 1.0.0 part E3 (spec-E.md E 136 to E 141): a borrowed loan says "Borrowed from Sneha", "still to
     * give back", "Borrowed on" and names its money in; its footer has no Remind, and its by-hand actions carry the
     * warning to mark a bank payment instead.
     */
    @Immutable
    data class Shown(
        val loanId: Long,
        val personId: Long,
        val shortName: String,
        val initial: String,
        val avatarColor: AvatarColor,
        val amountMinor: Long,
        val status: LoanStatus,
        val outMinor: Long,
        val backMinor: Long,
        val lentOn: LocalDate,
        val note: String?,
        val source: LoanSource,
        val repaidOn: LocalDate?,
        val repayments: List<LoanRepaymentRow>,
        val today: LocalDate,
        val asking: LoanQuestion? = null,
        val sheet: LoanSheet? = null,
        val done: Int = 0,
        val currency: String = Expense.INR,
        val direction: LoanDirection = LoanDirection.LENT,
    ) : LoanUiState {
        /** True while something is still out: the footer offers Mark as repaid, Add a repayment and Remind (C 62). */
        val open: Boolean get() = status != LoanStatus.REPAID

        /** 1.0.0: true for money borrowed (E 136 to E 141). */
        val borrowed: Boolean get() = direction == LoanDirection.BORROWED
    }
}

/** A question asked over a loan's page, in the confirm dialog. */
@Immutable
sealed interface LoanQuestion {
    /** "Mark as repaid?" (C 67): "Rahul gave back the ₹3,000 still out. You can take this back on the loan." */
    data object MarkRepaid : LoanQuestion

    /**
     * "Remove this repayment?" (C 70): "₹2,000 goes back to still to come back." and, for one from money in, "The
     * money in stays in Activity."
     *
     * @param repaymentId the repayment.
     * @param amountMinor how much it was.
     * @param fromSms true when it came from money in read from an SMS.
     */
    data class RemoveRepayment(val repaymentId: Long, val amountMinor: Long, val fromSms: Boolean) : LoanQuestion
}

/** A bottom sheet over a loan's page. */
@Immutable
sealed interface LoanSheet {
    /**
     * "Add a repayment" (C 68, C 69): the amount, filled with what is still out, and the day.
     *
     * @param amountText the Amount field as typed.
     * @param date the day it was paid back; never after today.
     * @param error what is wrong with the amount after "Add repayment", or null.
     * @param pickingDate true while the phone's date picker is open.
     * @param saving true while the repayment is written.
     * @param refusedSubmits how many times "Add repayment" was refused; each one shakes and plays the reject haptic.
     */
    @Immutable
    data class AddRepayment(
        val amountText: String,
        val date: LocalDate,
        val error: AmountError? = null,
        val pickingDate: Boolean = false,
        val saving: Boolean = false,
        val refusedSubmits: Int = 0,
    ) : LoanSheet

    /** "Remind Rahul" (C 71): the message about this loan and "Share reminder". */
    data object Remind : LoanSheet
}

/** What is wrong with a typed amount on the forms of part D (C 69, C 75, C 77). */
@Immutable
sealed interface AmountError {
    /** Blank or 0: "Type an amount above ₹0." */
    data object AboveZero : AmountError

    /** Not a number, or more than the largest loan: "That does not look right." */
    data object NotRight : AmountError

    /**
     * A repayment above what is out: "That is more than the ₹3,000 still to come back."; 1.0.0, [borrowed]: "…still to
     * give back." (E 140).
     */
    data class MoreThanOut(val outMinor: Long, val borrowed: Boolean = false) : AmountError

    /**
     * A loan below what came back: "Rahul has already paid back ₹2,000. The loan cannot be less."; 1.0.0, [borrowed]:
     * "You have already given back ₹2,000. The loan cannot be less."
     */
    data class BelowBack(val friend: String, val backMinor: Long, val borrowed: Boolean = false) : AmountError
}

/**
 * One repayment under PAID BACK (Repayment Row): "₹2,000" / "16 Nov · from SMS · HDFC Bank ••4521", or "1 Nov · by
 * hand", with "Remove".
 *
 * @param repaymentId the repayment.
 * @param amountMinor how much came back.
 * @param paidOn the day.
 * @param fromSms true when it came from money in read from an SMS (or, 1.0.0 part A, from a notification: [app]).
 * @param account the account the money came into, or null.
 * @param app 1.0.0 part A: the listed app whose notification that money in was read from, or null: "16 Nov · from a
 * Google Pay notification" in place of "from SMS".
 * @param payment 1.0.0 part E3 (E 137, E 141): for a borrowed loan, the paying-back payment this part came from, which
 * "Remove" takes back whole; null for money in, by hand, or a payment no longer on this phone.
 */
@Immutable
data class LoanRepaymentRow(
    val repaymentId: Long,
    val amountMinor: Long,
    val paidOn: LocalDate,
    val fromSms: Boolean,
    val account: PaymentAccount?,
    val app: PaymentApp? = null,
    val payment: RepaymentPayment? = null,
)

/**
 * 1.0.0 part E3 (spec-E.md E 141, b9, R8): what "Remove" on a part paid by a paying-back payment takes back with it: the
 * whole mark of that payment, every part on every loan, and the lent loan made from its extra.
 *
 * @param paymentMinor the whole payment ("The ₹2,000 payment to Sneha Rao").
 * @param payee who it was paid to, or null when it names nobody.
 * @param month its month ("counts in November again").
 * @param before its status before it was marked: waiting, added or ignored.
 * @param otherLoanDays the day of each other loan it also gave back, one per loan, so two loans of one day are two
 * ("It also comes off the loan of 10 Nov.", "It also comes off 2 other loans.").
 * @param restLentMinor what it paid over that was lent ("The ₹1,000 lent to Sneha from it is removed too."), or null.
 */
@Immutable
data class RepaymentPayment(
    val paymentMinor: Long,
    val payee: String?,
    val month: YearMonth,
    val before: ExpenseStatus,
    val otherLoanDays: List<LocalDate> = emptyList(),
    val restLentMinor: Long? = null,
)

/**
 * Everything the person can do on a loan's page (C 62 to C 71). Back, Edit, the payment row and Share reminder are
 * handled by the caller; the rest by [LoanViewModel].
 */
sealed interface LoanEvent {
    /** The back button. Handled by the caller. */
    data object Back : LoanEvent

    /** "Edit" in the top bar: Edit loan (C 76, C 77). Handled by the caller. */
    data object Edit : LoanEvent

    /** The payment row: open the payment's Expense detail (A 14). Handled by the caller. */
    data class OpenPayment(val expenseId: Long) : LoanEvent

    /** "Mark as repaid": asked first (C 67). */
    data object MarkRepaid : LoanEvent

    /** "Mark as repaid" in the question: one repayment of what is still out, today. */
    data object ConfirmMarkRepaid : LoanEvent

    /** "Add a repayment": its sheet (C 68). */
    data object AddRepayment : LoanEvent

    /** The sheet's Amount field changed to [text]. */
    data class RepaymentAmountChanged(val text: String) : LoanEvent

    /** The sheet's date row: open the phone's date picker. */
    data object PickRepaymentDate : LoanEvent

    /** A day was picked in the date picker. */
    data class RepaymentDatePicked(val date: LocalDate) : LoanEvent

    /** The date picker closed, after a pick or without one. */
    data object RepaymentDatePickerClosed : LoanEvent

    /** "Add repayment" on the sheet. */
    data object SaveRepayment : LoanEvent

    /** "Remind": the reminder sheet for this loan (C 71). */
    data object Remind : LoanEvent

    /** "Share reminder": the caller opens Android's share sheet with [text]; the sheet closes. */
    data class ShareReminder(val text: String) : LoanEvent

    /** "Cancel", Back, a tap on the scrim or a drag down: the sheet closes. */
    data object CloseSheet : LoanEvent

    /** "Remove" on a repayment: asked first (C 70). */
    data class RemoveRepayment(val repaymentId: Long) : LoanEvent

    /** "Remove" in the question: the repayment goes. */
    data object ConfirmRemove : LoanEvent

    /** "Not yet" or "Keep it", Back or a tap on the scrim: the question closes. */
    data object DismissQuestion : LoanEvent
}
