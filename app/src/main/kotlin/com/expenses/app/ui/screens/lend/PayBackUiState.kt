package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.MatchReason
import com.expenses.app.lend.PayBackRefusal
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import java.time.LocalDate

/**
 * What Lent or paid back (1.0.0, build/keep/v1.0.0/spec-E.md E 115 to E 118; Nothing to mark here, E 107) shows for a
 * payment out that may pay back money borrowed.
 */
sealed interface PayBackUiState {
    /** The payment and the borrowed loans are being read. */
    data object Loading : PayBackUiState

    /**
     * Nothing to mark here (E 107): the payment cannot pay back money borrowed (any more).
     *
     * @param reason why ([com.expenses.app.lend.LendMath.whyNotPayBack]); [PayBackRefusal.NOT_A_PAYMENT] says what
     * [PayBackRefusal.GONE] says, and [PayBackRefusal.LOAN_CLOSED] never shows here (Who did you pay back? says it).
     * @param movedTo the code of the currency the payment was moved to, for [PayBackRefusal.MOVED]'s words; else null.
     */
    data class Cannot(val reason: PayBackRefusal, val movedTo: String? = null) : PayBackUiState

    /** The payment was marked as paying back: the caller opens Paid back (result) in this screen's place. */
    data object Marked : PayBackUiState

    /**
     * Continue with "Lent to Sneha" or "Lent to a friend": nothing is written; the caller opens Lent to a friend (A 06)
     * for the payment in this screen's place.
     *
     * @param personId the lender suggested ([com.expenses.app.lend.LendPerson.id]), the friend to choose there; null
     * when none was named.
     */
    data class OpenLend(val personId: Long?) : PayBackUiState

    /**
     * The payment and the step the person is on.
     *
     * @param header the payment at the top.
     * @param step the question asked.
     * @param canStepBack true when Back returns to the step before (Who did you pay back? or More than you owed opened
     * inside the screen), not out.
     * @param saving true while the payment is marked; the buttons do nothing more meanwhile.
     * @param refusedSubmits how many times "Mark as repaid" was refused (no loan chosen, the loan changed, no answer
     * chosen); each one plays the reject haptic.
     */
    @Immutable
    data class Shown(
        val header: PayBackHeader,
        val step: PayBackStep,
        val canStepBack: Boolean = false,
        val saving: Boolean = false,
        val refusedSubmits: Int = 0,
    ) : PayBackUiState
}

/**
 * The payment at the top of Lent or paid back: "FROM SMS", "₹3,000", "Today 9:12 · HDFC Bank ••4521", and on More than
 * you owed (E 118) "Paid to Sneha Rao".
 *
 * @param amountMinor the whole payment, in minor units of [currency].
 * @param time when it was paid.
 * @param account the account it came from, or null.
 * @param paidWith how it was paid, named when there is no account.
 * @param payee who was paid (the SMS name, else its UPI ID, else the typed name), or null: the heading then reads "What
 * was this ₹450?".
 * @param typed true for a payment typed in by hand: the tag reads "Added by hand".
 * @param currency the payment's currency, the one of every loan offered (spec-E.md b13).
 * @param app 1.0.0 part A: the listed app whose notification the payment was read from, or null: the tag reads "From a
 * notification" and the line under the amount names the app, as on Lent to a friend (design/spec/v1.0.0 A 16).
 */
@Immutable
data class PayBackHeader(
    val amountMinor: Long,
    val time: PaymentTime,
    val account: PaymentAccount?,
    val paidWith: PaidWith,
    val payee: String?,
    val typed: Boolean = false,
    val currency: String = Expense.INR,
    val app: PaymentApp? = null,
)

/** The question Lent or paid back asks. */
@Immutable
sealed interface PayBackStep {
    /**
     * "What was this ₹3,000 to Sneha Rao?" (E 115, E 116): lent, or paying back.
     *
     * @param match the one lender suggested (spec-E.md b7, One): "Lent to Sneha" / "Paying Sneha back", the reason row
     * and what Continue would do; null for none or several ("Lent to a friend" / "Paying a friend back").
     * @param owedMinor everything still to give back in the payment's currency, to every lender.
     * @param lenders how many lenders that is.
     * @param onlyLender the short name of the one lender when [lenders] is 1 ("₹3,000 still to give back to Sneha"), else
     * null.
     * @param chosen the card chosen.
     */
    data class Choose(
        val match: PayBackMatch?,
        val owedMinor: Long,
        val lenders: Int,
        val onlyLender: String?,
        val chosen: PayBackSide,
    ) : PayBackStep

    /**
     * "Who did you pay back?" (E 117): one card per open borrowed loan in the payment's currency.
     *
     * @param loans the loans: the suggested one first, then the suggested lenders' others, then the rest; each by lender,
     * then oldest first.
     * @param chosenLoanId the loan chosen, or null.
     * @param outcome what "Mark as repaid" would do to the chosen loan (the pill and line of E 115), or null with none
     * chosen.
     * @param error the line in the outcome's place after "Mark as repaid" was refused, or null.
     */
    data class Who(
        val loans: List<LoanOption>,
        val chosenLoanId: Long?,
        val outcome: PayBackOutcome?,
        val error: WhoError? = null,
    ) : PayBackStep

    /**
     * "You owed Sneha ₹3,000. What was the other ₹1,000?" (E 118): the payment is more than everything still to give
     * back to the lender.
     *
     * @param friend the lender's short name.
     * @param owedMinor everything that was still to give back to them, all of it given back now.
     * @param leftoverMinor the rest.
     * @param parts where [owedMinor] goes: "₹3,000 gives back the loan of 2 Nov.".
     * @param chosen the answer chosen, or null (none to start with).
     * @param showError true after "Mark as repaid" with no answer chosen: "Choose one.".
     */
    data class Extra(
        val friend: String,
        val owedMinor: Long,
        val leftoverMinor: Long,
        val parts: List<PartFace>,
        val chosen: ExtraAnswer?,
        val showError: Boolean = false,
    ) : PayBackStep
}

/** The two cards of E 115 and E 116. */
enum class PayBackSide {
    /** "Lent to Sneha" or "Lent to a friend": Continue opens Lent to a friend (A 06). */
    LENT,

    /** "Paying Sneha back" or "Paying a friend back". */
    PAYING_BACK,
}

/** Why Who did you pay back? refused "Mark as repaid". */
enum class WhoError {
    /** No loan chosen: "Choose a loan." (E 117). */
    CHOOSE,

    /** The loan chosen closed or went before it could be marked: "That loan is not open any more. Choose a loan.". */
    CHANGED,
}

/**
 * The one lender suggested on E 115 (spec-E.md b7, One) and their loan suggested.
 *
 * @param personId the lender.
 * @param friend their short name.
 * @param loanId the loan suggested: the one whose out equals the payment, else their oldest open loan.
 * @param loanMinor that loan's amount ("You borrowed ₹3,000 from Sneha on 2 Nov.").
 * @param borrowedOn that loan's day.
 * @param lenderOutMinor everything still to give back to them in the payment's currency.
 * @param lenderLoans how many of their loans are open: with more than one the reason reads "₹4,000 still to give back to
 * Sneha.".
 * @param reason why: "Matches what you borrowed" (by name) or "Same amount".
 * @param outcome what Continue with "Paying Sneha back" would do.
 */
@Immutable
data class PayBackMatch(
    val personId: Long,
    val friend: String,
    val loanId: Long,
    val loanMinor: Long,
    val borrowedOn: LocalDate,
    val lenderOutMinor: Long,
    val lenderLoans: Int,
    val reason: MatchReason,
    val outcome: PayBackOutcome,
)

/** What marking the payment would do to a borrowed loan (E 115, E 117): its Loan Status pill and the line under it. */
@Immutable
sealed interface PayBackOutcome {
    /** What the loan becomes. */
    val status: LoanStatus

    /** Exactly what is out goes back: "This gives back the loan in full.". */
    data object InFull : PayBackOutcome {
        override val status: LoanStatus get() = LoanStatus.REPAID
    }

    /** Part of the loan goes back: "₹1,000 of this loan will still be out.". */
    data class StillOut(val outAfterMinor: Long) : PayBackOutcome {
        override val status: LoanStatus get() = LoanStatus.PART_REPAID
    }

    /** More than the loan: "₹3,000 gives back the loan of 2 Nov. ₹1,000 goes to the loan of 10 Nov.". */
    data class Spread(val parts: List<PartFace>) : PayBackOutcome {
        override val status: LoanStatus get() = LoanStatus.REPAID
    }

    /**
     * More than everything still to give back to the lender: [parts] as [Spread] says them, and More than you owed
     * (E 118) asks what the other [leftoverMinor] was. Not drawn on E 115.
     */
    data class MoreThanOwed(val parts: List<PartFace>, val leftoverMinor: Long) : PayBackOutcome {
        override val status: LoanStatus get() = LoanStatus.REPAID
    }
}

/** Everything the person can do on Lent or paid back. */
sealed interface PayBackEvent {
    /** The back arrow or the system Back. Handled by the caller ([StepBack] when the state says it can). */
    data object Back : PayBackEvent

    /** Back on a step opened inside the screen: the step before. */
    data object StepBack : PayBackEvent

    /** "Cancel": leaves and writes nothing. Handled by the caller. */
    data object Cancel : PayBackEvent

    /** A card of E 115 or E 116 was tapped. */
    data class SidePicked(val side: PayBackSide) : PayBackEvent

    /** "Another loan or person" (E 115): Who did you pay back? with the suggested loan chosen. */
    data object AnotherLoan : PayBackEvent

    /** "Continue" on E 115 or E 116. */
    data object Continue : PayBackEvent

    /** A loan's card was tapped (E 117). */
    data class LoanPicked(val loanId: Long) : PayBackEvent

    /** An answer's card was tapped (E 118). */
    data class ExtraPicked(val answer: ExtraAnswer) : PayBackEvent

    /** "Mark as repaid" on E 117 or E 118. */
    data object MarkAsRepaid : PayBackEvent
}
