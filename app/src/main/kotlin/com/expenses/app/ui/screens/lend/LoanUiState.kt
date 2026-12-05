package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.LocalDate

/** What a loan's page (design/spec/v0.4.0 C 62 to C 66) shows. */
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
    ) : LoanUiState {
        /** True while something is still out: the footer offers Mark as repaid, Add a repayment and Remind (C 62). */
        val open: Boolean get() = status != LoanStatus.REPAID
    }
}

/**
 * One repayment under PAID BACK (Repayment Row): "₹2,000" / "16 Nov · from SMS · HDFC Bank ••4521", or "1 Nov · by
 * hand", with "Remove".
 *
 * @param repaymentId the repayment.
 * @param amountMinor how much came back.
 * @param paidOn the day.
 * @param fromSms true when it came from money in read from an SMS.
 * @param account the account the money came into, or null.
 */
@Immutable
data class LoanRepaymentRow(
    val repaymentId: Long,
    val amountMinor: Long,
    val paidOn: LocalDate,
    val fromSms: Boolean,
    val account: PaymentAccount?,
)

/**
 * Everything the person can do on a loan's page. Edit, Mark as repaid, Add a repayment, Remind and Remove open the
 * screens, sheets and dialogs of part D (C 67 to C 78); until then they are handled by the caller and do nothing.
 */
sealed interface LoanEvent {
    /** The back button. Handled by the caller. */
    data object Back : LoanEvent

    /** "Edit" in the top bar: Edit loan (C 76, C 77). */
    data object Edit : LoanEvent

    /** The payment row: open the payment's Expense detail (A 14). Handled by the caller. */
    data class OpenPayment(val expenseId: Long) : LoanEvent

    /** "Mark as repaid": asked first (C 67). */
    data object MarkRepaid : LoanEvent

    /** "Add a repayment": its sheet (C 68). */
    data object AddRepayment : LoanEvent

    /** "Remind": the reminder sheet for this loan (C 71). */
    data object Remind : LoanEvent

    /** "Remove" on a repayment: asked first (C 70). */
    data class RemoveRepayment(val repaymentId: Long) : LoanEvent
}
