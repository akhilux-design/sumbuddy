package com.expenses.app.lend

import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import java.time.LocalDate

/** Where a loan stands (spec b2): nothing back, some back, or everything back. Always said in words on screen. */
enum class LoanStatus {
    /** Nothing has come back. */
    NOT_REPAID,

    /** Some has come back, some is still out. */
    PART_REPAID,

    /** Everything has come back. */
    REPAID,
}

/**
 * Who a loan is for, as a screen picked it (b9).
 */
sealed interface PersonChoice {
    /** Someone lent to before ([LendPerson.id]). */
    data class Existing(val personId: Long) : PersonChoice

    /** A friend from the person's groups ([com.expenses.app.groups.data.Person.key] and name). */
    data class Known(val key: String, val name: String) : PersonChoice

    /** A name the person typed. */
    data class Typed(val name: String) : PersonChoice
}

/** Why a payment cannot be marked as lent ([LendMath.whyNotLend]; A 12 has a sentence for each but [NOT_A_PAYMENT]). */
enum class CannotLend {
    /** The payment is not stored any more. */
    GONE,

    /** It is split: delete the split first. */
    SPLIT,

    /** A card bill payment is not lent to anyone. */
    CARD_BILL,

    /** It is already marked as lent. */
    ALREADY_LENT,

    /** Only rupee payments can be lent. */
    NOT_RUPEES,

    /** Money in, or a friend's expense mirrored here: not the person's payment. */
    NOT_A_PAYMENT,
}

/**
 * One part of money placed on loans ([LendMath.allocate]).
 *
 * @param loanId the loan it repays.
 * @param amountMinor how much of it, in paise, above 0.
 */
data class AllocationPart(val loanId: Long, val amountMinor: Long)

/**
 * Where an amount went (b5): the chosen loan first, then the same friend's other open loans, oldest first.
 *
 * @param parts one part per loan, in the order they were filled.
 * @param leftoverMinor what no loan took: it stays plain money in.
 */
data class Allocation(val parts: List<AllocationPart>, val leftoverMinor: Long) {
    /** What the loans took in all. */
    val placedMinor: Long get() = parts.sumOf { it.amountMinor }
}

/**
 * A loan with something still out, and its person: what a credit may repay.
 *
 * @param loan the loan.
 * @param person who it was lent to.
 * @param outMinor what is still to come back on it, above 0.
 * @param payee the name of the payment it was made from (the SMS name or the typed one), or null.
 * @param payeeVpa the UPI ID that payment printed, or null.
 */
data class OpenLoan(
    val loan: Loan,
    val person: LendPerson,
    val outMinor: Long,
    val payee: String? = null,
    val payeeVpa: String? = null,
)

/**
 * What [LendMath.suggest] reads of a credit: never its SMS text.
 *
 * @param amountMinor the money that came in, in paise.
 * @param counterparty the name the SMS prints, or null.
 * @param counterpartyVpa the UPI ID the SMS prints, or null.
 * @param paidWith how it came: amount alone counts only for UPI, bank transfer or an unknown way.
 */
data class CreditFacts(
    val amountMinor: Long,
    val counterparty: String?,
    val counterpartyVpa: String?,
    val paidWith: PaidWith,
)

/** Why a friend was suggested for a credit (B 31, B 32). */
enum class MatchReason {
    /** The SMS names them, or names who a payment lent to them went to. */
    SAME_NAME,

    /** The amount is exactly what is out on one of their loans, or everything they owe. */
    SAME_AMOUNT,
}

/** Who a credit may be from (b6). */
sealed interface RepaidSuggestion {
    /** No friend with an open loan matches. */
    data object None : RepaidSuggestion

    /**
     * Exactly one friend matches.
     *
     * @param personId the friend.
     * @param loanId the loan suggested: the open one whose out equals the amount, else their oldest open loan.
     * @param reason why.
     */
    data class One(val personId: Long, val loanId: Long, val reason: MatchReason) : RepaidSuggestion

    /** More than one friend matches ([personIds], oldest person first): the person says who. */
    data class Several(val personIds: List<Long>) : RepaidSuggestion
}

/**
 * A loan with what came back on it.
 *
 * @param loan the loan.
 * @param backMinor the sum of its repayments.
 * @param outMinor what is still to come back, never below 0.
 * @param status where it stands.
 * @param payment the payment it was made from, with its account; null by hand or when that row is gone.
 * @param repaidOn the day of its last repayment once it is [LoanStatus.REPAID], else null.
 */
data class LoanView(
    val loan: Loan,
    val backMinor: Long,
    val outMinor: Long,
    val status: LoanStatus,
    val payment: ExpenseWithAccount?,
    val repaidOn: LocalDate?,
) {
    /** True for a loan added by hand: it never had a payment ([Loan.priorStatus] is set on every loan from a payment). */
    val byHand: Boolean get() = loan.priorStatus == null

    /** True for a loan made from a payment that is no longer on this phone (C 66): "Payment no longer on this phone". */
    val paymentGone: Boolean get() = !byHand && payment == null
}

/**
 * One person on the Lent screen (C 54 to C 56).
 *
 * @param person who.
 * @param shortName their name in rows and sentences ([com.expenses.app.ui.format.shortName] among everyone lent to).
 * @param lentMinor the sum of their loans.
 * @param backMinor the sum of their repayments.
 * @param outMinor lent minus back: above 0 while they are Open.
 * @param loanCount how many loans they have.
 * @param latestLentOn the day of their newest loan.
 * @param repaidOn when [outMinor] is 0: the day of their last repayment (latest repaid first on Repaid); else null.
 */
data class LentPersonRow(
    val person: LendPerson,
    val shortName: String,
    val lentMinor: Long,
    val backMinor: Long,
    val outMinor: Long,
    val loanCount: Int,
    val latestLentOn: LocalDate,
    val repaidOn: LocalDate?,
) {
    /** True while something is still to come back. */
    val open: Boolean get() = outMinor > 0
}

/**
 * The totals of the Lent screen (b2): lent in all = got back + still to come back, always.
 *
 * @param stillOutMinor the sum of what is out on every loan.
 * @param lentInAllMinor the sum of every loan ever made, repaid ones too.
 * @param gotBackMinor the sum of every repayment.
 * @param openPeople how many people still owe something.
 * @param people how many people have a loan.
 * @param loans how many loans there are.
 * @param onlyOpenName the short name of the one person who still owes, or null when it is not exactly one ("From
 * Rahul" on Home's entry, C 50).
 */
data class LentSummary(
    val stillOutMinor: Long,
    val lentInAllMinor: Long,
    val gotBackMinor: Long,
    val openPeople: Int,
    val people: Int,
    val loans: Int,
    val onlyOpenName: String?,
) {
    /** True when nothing was ever lent (C 58). */
    val nothingLent: Boolean get() = loans == 0

    /** Constants. */
    companion object {
        /** Nothing lent. */
        val Empty: LentSummary = LentSummary(0, 0, 0, 0, 0, 0, null)
    }
}

/**
 * One person's page (C 60, C 61).
 *
 * @param person who.
 * @param shortName their short name for the card and the footer ("RAHUL STILL OWES YOU", "Remind Rahul").
 * @param loans their loans, newest first (day, then id).
 * @param lentMinor the sum of their loans.
 * @param backMinor the sum of their repayments.
 * @param outMinor what is still to come back.
 */
data class LentPersonDetail(
    val person: LendPerson,
    val shortName: String,
    val loans: List<LoanView>,
    val lentMinor: Long,
    val backMinor: Long,
    val outMinor: Long,
)

/**
 * One repayment on the loan page (C 63, C 64).
 *
 * @param repayment the row.
 * @param credit the money in it came from, with its account; null by hand or when that row is gone.
 */
data class RepaymentView(val repayment: LoanRepayment, val credit: ExpenseWithAccount?) {
    /** True when it was made from money in ("from SMS"), even when that row is gone now. */
    val fromCredit: Boolean get() = credit != null
}

/**
 * The loan page (C 62 to C 66).
 *
 * @param view the loan with what is back.
 * @param person who it was lent to.
 * @param shortName their short name.
 * @param repayments its repayments, oldest first.
 */
data class LoanDetail(
    val view: LoanView,
    val person: LendPerson,
    val shortName: String,
    val repayments: List<RepaymentView>,
) {
    /** The loan. */
    val loan: Loan get() = view.loan
}

/**
 * One loan money in paid back, and how much of the money went to it (B 39, B 40, B 42, B 44).
 *
 * @param view the loan as it stands now, this part included.
 * @param amountMinor the part of the money in that went to it, in paise.
 */
data class CreditPart(val view: LoanView, val amountMinor: Long)

/**
 * What money in paid back (spec b5): the friend, each loan it went to in the order the money was placed (the chosen loan
 * first, then the others oldest first), and what the friend still owes now.
 *
 * @param person who paid.
 * @param shortName their short name.
 * @param parts the loans, in the order the money was placed; never empty.
 * @param personOutMinor everything the friend still owes after it.
 */
data class CreditRepayment(
    val person: LendPerson,
    val shortName: String,
    val parts: List<CreditPart>,
    val personOutMinor: Long,
) {
    /** What went to loans in all. */
    val placedMinor: Long get() = parts.sumOf { it.amountMinor }

    /** True when every loan this money went to is repaid now. */
    val allRepaid: Boolean get() = parts.all { it.view.status == LoanStatus.REPAID }
}

/** What a payment row in Activity, Home's Latest, Month view or Expense detail says about lending (A 14, A 16, B 42). */
sealed interface LendLabel {
    /** The person's short name. */
    val shortName: String

    /**
     * A payment marked as lent ("Lent to Priya").
     *
     * @param loanId its loan.
     * @param status where the loan stands.
     * @param outMinor what is still out on it.
     * @param note the loan's note, or null; Activity's search finds the payment by it.
     */
    data class Lent(
        val personId: Long,
        val name: String,
        override val shortName: String,
        val loanId: Long,
        val status: LoanStatus,
        val outMinor: Long,
        val note: String? = null,
    ) : LendLabel

    /**
     * Money in marked as a repayment ("Rahul paid you back").
     *
     * @param loanIds the loans it repaid, oldest part first.
     * @param amountMinor how much of it went to loans.
     */
    data class PaidBack(
        val personId: Long,
        val name: String,
        override val shortName: String,
        val loanIds: List<Long>,
        val amountMinor: Long,
    ) : LendLabel
}

/** Where a picker row comes from (A 06). */
enum class PickerSource {
    /** Lent to before: "₹6,500 still to come back" or "Paid back everything". */
    LENT_BEFORE,

    /** A friend from the person's groups never lent to: "From your groups". */
    GROUP,
}

/**
 * One row of the person picker (A 06, C 73).
 *
 * @param choice what to pass to [LendRepository.lendPayment] or [LendRepository.addLoan] when it is chosen.
 * @param name the whole name.
 * @param shortName the name the row shows.
 * @param source where it comes from.
 * @param outMinor what they still owe (0 for a group friend).
 * @param matchesPayment true for the person the payment's payee names: listed first, "Matches the name on the
 * payment", and chosen to start with.
 */
data class PickerPerson(
    val choice: PersonChoice,
    val name: String,
    val shortName: String,
    val source: PickerSource,
    val outMinor: Long,
    val matchesPayment: Boolean,
)
