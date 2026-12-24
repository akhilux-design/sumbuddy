package com.expenses.app.lend

import com.expenses.app.data.model.ExpenseStatus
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

    /** Only rupee payments can be lent (part G: rupees or a currency the person added). */
    NOT_RUPEES,

    /** Money in, or a friend's expense mirrored here: not the person's payment. */
    NOT_A_PAYMENT,

    /** It is marked as paying back money the person borrowed (1.0.0, GAVE_BACK): take that back first. */
    PAYING_BACK,

    /** It is marked as moved to another currency (1.0.0, MOVED): take that back first. */
    MOVED,
}

/**
 * Why money in cannot be marked as borrowed ([LendMath.whyNotBorrow]; 1.0.0, build/keep/v1.0.0/spec-E.md b3). E 107 has
 * a sentence for each but [NOT_MONEY_IN], which is never offered.
 */
enum class BorrowRefusal {
    /** The row is not stored any more. */
    GONE,

    /** Not money in, a friend's expense mirrored here, or nothing: "Borrowed from a friend" is never offered. */
    NOT_MONEY_IN,

    /** "Delete expense" made it IGNORED: count it again first. */
    DELETED,

    /** Money into a credit card or wallet, or one paid by card or wallet: a refund. */
    REFUND,

    /** Not rupees (part G: not rupees or a currency the person added). */
    CURRENCY,

    /** It is marked as a friend paying a lent loan back: take that back first (Not a repayment). */
    REPAYMENT,

    /** It is already the money in of a borrowed loan. */
    ALREADY,
}

/**
 * Why money in cannot be counted as income ([LendMath.whyNotIncome]; 1.0.0 part I, build/keep/v1.0.0/spec-I.md b4).
 * None has a sentence: "Count as income" is simply not offered, and its sheet closes when one turns true meanwhile.
 */
enum class IncomeRefusal {
    /** The row is not stored any more. */
    GONE,

    /** Not money in, a friend's expense mirrored here, or nothing. */
    NOT_MONEY_IN,

    /** "Delete expense" or "Delete income" made it IGNORED: count it again first. */
    DELETED,

    /** Money into a credit card or wallet, or one paid by card or wallet: a refund, cashback or a card's payment received. */
    REFUND,

    /** Not rupees or a currency the person added: "Add US dollars" comes first (part G). */
    CURRENCY,

    /** It is marked as a friend paying a lent loan back: the link wins (Not a repayment first). */
    REPAYMENT,

    /** It is the money in of a borrowed loan: the link wins (Not borrowed first). */
    BORROWED,

    /** It is in an income category already. */
    ALREADY,
}

/**
 * Why a payment cannot be marked as paying back money borrowed ([LendMath.whyNotPayBack]; 1.0.0, spec-E.md b6). E 107
 * has a sentence for each but [NOT_A_PAYMENT], which is never offered.
 */
enum class PayBackRefusal {
    /** The payment is not stored any more. */
    GONE,

    /** Money in, a friend's expense mirrored here, or nothing: never offered. */
    NOT_A_PAYMENT,

    /** It is split (by hand or by an automatic split): delete the split first. */
    SPLIT,

    /** A card bill payment does not pay back a friend. */
    CARD_BILL,

    /** It is marked as lent: take that back first (Not lent). */
    LENT,

    /** It is already marked as paying back a loan. */
    ALREADY,

    /** It is marked as moved to another currency: take that back first (Not moved). */
    MOVED,

    /** Not rupees (part G: not rupees or a currency the person added). */
    CURRENCY,

    /** Nothing borrowed is still to give back in its currency. */
    NOTHING_OPEN,

    /**
     * The borrowed loan chosen is gone, has nothing out any more, or is in another currency, while other borrowed money
     * is still open (a by-hand change came between the tap and the save). Build S1's own value: spec-E.md b8 step 1 has
     * no sentence for it.
     */
    LOAN_CLOSED,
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
 * What [LendMath.suggestPayBack] reads of a payment out (1.0.0, spec-E.md b7): never its SMS text.
 *
 * @param amountMinor the payment, in minor units of its currency.
 * @param counterparty the payee's name as the SMS printed it or the person typed it, or null.
 * @param counterpartyVpa the payee's UPI ID, or null.
 * @param paidWith how it was paid: amount alone counts only for UPI, bank transfer or an unknown way.
 */
data class DebitFacts(
    val amountMinor: Long,
    val counterparty: String?,
    val counterpartyVpa: String?,
    val paidWith: PaidWith,
)

/**
 * Someone money in may be borrowed from ([LendMath.borrowMatches]; 1.0.0, spec-E.md b5): a person with a loan either
 * way, or a friend from the person's groups.
 *
 * @param choice what to pass to [LendRepository.borrowPayment] when they are chosen.
 * @param name their whole name.
 * @param upiIds the UPI IDs of money in borrowed from them and of payments lent to them, as the SMS printed them.
 */
data class Candidate(val choice: PersonChoice, val name: String, val upiIds: Set<String> = emptySet())

/** Who a payment out may be paying back ([LendMath.suggestPayBack]; 1.0.0, spec-E.md b7): results as [RepaidSuggestion]. */
sealed interface PayBackSuggestion {
    /** No lender with something open in its currency matches. */
    data object None : PayBackSuggestion

    /**
     * Exactly one lender matches: "Paying Sneha back" starts chosen.
     *
     * @param personId the lender.
     * @param loanId the loan suggested: the open one whose out equals the amount, else their oldest open loan.
     * @param reason why.
     */
    data class One(val personId: Long, val loanId: Long, val reason: MatchReason) : PayBackSuggestion

    /** More than one lender matches ([personIds], oldest person first): "Paying a friend back" starts chosen. */
    data class Several(val personIds: List<Long>) : PayBackSuggestion
}

/**
 * The person page's overall line for a friend both ways (1.0.0, spec-E.md b2 and decision 11), in one currency.
 * Display only: no total, row, card or reminder is netted.
 */
sealed interface Overall {
    /** "Overall, Rahul owes you ₹3,500": more is still to come back than to give back, by [amountMinor]. */
    data class TheyOwe(val amountMinor: Long) : Overall

    /** "Overall, ₹500 to give back to Rahul": more is still to give back, by [amountMinor]. */
    data class ToGiveBack(val amountMinor: Long) : Overall

    /** "Overall, you and Rahul are even". */
    data object Even : Overall
}

/** The answer to "What about the rest?" when a payment gives back more than is owed (1.0.0, spec-E.md b8, E 118). */
enum class ExtraAnswer {
    /** "Lent to Sneha": the rest becomes a lent loan linked to the payment ([Loan.fromDebitId]). */
    LEND_IT,

    /** "Not a loan": the rest is in no total and no loan. */
    LEAVE_OUT,
}

/** What [LendRepository.repayFromDebit] did (1.0.0, spec-E.md b8). */
sealed interface PayBackResult {
    /**
     * Marked: the payment is GAVE_BACK and its parts are stored.
     *
     * @param parts where the money went: the chosen loan first, then the lender's other open loans, oldest first.
     * @param extraLoanId the lent loan made from the rest ([ExtraAnswer.LEND_IT]), or null.
     */
    data class Done(val parts: List<AllocationPart>, val extraLoanId: Long?) : PayBackResult

    /**
     * The payment is more than everything still to give back to that lender, by [leftoverMinor]: nothing was written,
     * and the screen asks what the rest was (E 118).
     */
    data class NeedsAnswer(val leftoverMinor: Long) : PayBackResult

    /** Nothing was written, for [reason] (E 107). */
    data class CannotMark(val reason: PayBackRefusal) : PayBackResult
}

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
 * @param paidBackPayment 1.0.0 part E3 (S13a; spec-E.md E 149): for the lent loan made from what a paying-back payment
 * paid over ([Loan.fromDebitId]), that payment with its account, which the loan page's fourth row names and opens; null
 * for any other loan.
 */
data class LoanView(
    val loan: Loan,
    val backMinor: Long,
    val outMinor: Long,
    val status: LoanStatus,
    val payment: ExpenseWithAccount?,
    val repaidOn: LocalDate?,
    val paidBackPayment: ExpenseWithAccount? = null,
) {
    /** True for a loan added by hand: it never had a payment ([Loan.priorStatus] is set on every loan from a payment). */
    val byHand: Boolean get() = loan.priorStatus == null

    /**
     * 1.0.0 (spec-E.md b10, E 149): true for the lent loan made from what a paying-back payment paid over
     * ([Loan.fromDebitId]). It has no prior status, so it is [byHand], but its amount and day are the payment's and
     * [LendRepository.editLoan] keeps them; its Edit loan has them read-only and no Lent | Borrowed switch (E 149).
     * False again once that payment is gone (`afterDeleting` clears [Loan.fromDebitId]): it is then a loan by hand.
     */
    val fromPaidBack: Boolean get() = loan.fromDebitId != null

    /** True for a loan made from a payment that is no longer on this phone (C 66): "Payment no longer on this phone". */
    val paymentGone: Boolean get() = !byHand && payment == null
}

/**
 * One person on the Lent screen (C 54 to C 56), or (1.0.0) on the Borrowed side, where the fields read the other way:
 * borrowed in all, gave back, still to give back.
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
 * The totals of the Lent screen (b2): lent in all = got back + still to come back, always. The Borrowed side (1.0.0,
 * spec-E.md b2) has the same shape: still to give back, borrowed in all and gave back, with borrowed in all = gave back +
 * still to give back, and [openPeople] the lenders still to be paid back.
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
 * Both sides of lending in one currency (1.0.0, spec-E.md b2 and b12): what Home's LENT AND BORROWED card, You's row and
 * the section read. A borrowed loan never changes the lent side, and the other way round.
 *
 * @param lent the Lent side: still to come back, lent in all, got back.
 * @param borrowed the Borrowed side: still to give back, borrowed in all, gave back.
 */
data class LendSummary(val lent: LentSummary, val borrowed: LentSummary) {
    /** True when nothing was ever lent or borrowed in this currency. */
    val nothingEitherWay: Boolean get() = lent.nothingLent && borrowed.nothingLent

    /** Constants. */
    companion object {
        /** Nothing either way. */
        val Empty: LendSummary = LendSummary(LentSummary.Empty, LentSummary.Empty)
    }
}

/**
 * One person's page with both sides (1.0.0, spec-E.md E 133 to E 135), in one currency.
 *
 * @param person who.
 * @param shortName their short name.
 * @param lent their lent loans and totals, or null when none was lent to them in this currency.
 * @param borrowed their borrowed loans and totals (lent = borrowed, back = gave back, out = still to give back), or null
 * when nothing was borrowed from them in this currency.
 * @param overall the overall line, only while something is out on both sides ([LendMath.overall]).
 */
data class PersonDetail(
    val person: LendPerson,
    val shortName: String,
    val lent: LentPersonDetail?,
    val borrowed: LentPersonDetail?,
    val overall: Overall?,
)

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

/**
 * What a paying-back payment paid (1.0.0, spec-E.md E 119 to E 122): the lender, each borrowed loan it went to in the
 * order the money was placed, what is still to give back to them now, and the lent loan made from the rest.
 *
 * @param person the lender.
 * @param shortName their short name.
 * @param parts the borrowed loans, in the order the money was placed; never empty.
 * @param personOutMinor everything still to give back to them after it, in this currency.
 * @param extraLoan the lent loan made from what the payment paid over ([Loan.fromDebitId]), or null.
 * @param priorStatus 1.0.0 S12 (E 122): the payment's status before it was marked, which "Not a repayment" puts back
 * (waiting when none was kept).
 */
data class DebitRepayment(
    val person: LendPerson,
    val shortName: String,
    val parts: List<CreditPart>,
    val personOutMinor: Long,
    val extraLoan: LoanView?,
    val priorStatus: ExpenseStatus = ExpenseStatus.DETECTED,
) {
    /** What went to borrowed loans in all. */
    val placedMinor: Long get() = parts.sumOf { it.amountMinor }

    /** True when every loan this payment went to is repaid now. */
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

    /**
     * Money in marked as borrowed (1.0.0, spec-E.md b11): "Borrowed from Rahul".
     *
     * @param loanId its borrowed loan.
     * @param note the loan's note, or null; Activity's search finds the money in by it.
     */
    data class Borrowed(
        val personId: Long,
        val name: String,
        override val shortName: String,
        val loanId: Long,
        val note: String? = null,
    ) : LendLabel

    /**
     * A payment marked as paying back money borrowed (1.0.0, spec-E.md b11): "Paid Sneha back".
     *
     * @param loanIds the borrowed loans it paid, oldest part first.
     * @param amountMinor how much of it went to them.
     * @param notes the notes of those loans; Activity's search finds the payment by them.
     */
    data class GaveBack(
        val personId: Long,
        val name: String,
        override val shortName: String,
        val loanIds: List<Long>,
        val amountMinor: Long,
        val notes: List<String> = emptyList(),
    ) : LendLabel
}

/** Where a picker row comes from (A 06; 1.0.0, spec-E.md b5). */
enum class PickerSource {
    /**
     * Lent to before: "₹6,500 still to come back" or "Paid back everything"; on the Borrowed side, someone only lent to:
     * "Lent to before".
     */
    LENT_BEFORE,

    /** A friend from the person's groups with no loan either way: "From your groups". */
    GROUP,

    /**
     * 1.0.0: borrowed from before: "₹3,000 still to give back" or "Gave back everything"; on the Lent side, someone only
     * borrowed from: "Borrowed from before".
     */
    BORROWED_BEFORE,
}

/**
 * One row of the person picker (A 06, C 73).
 *
 * @param choice what to pass to [LendRepository.lendPayment] or [LendRepository.addLoan] when it is chosen.
 * @param name the whole name.
 * @param shortName the name the row shows.
 * @param source where it comes from.
 * @param outMinor what is still out with them on [source]'s side: what they still owe for [PickerSource.LENT_BEFORE],
 * what is still to give back to them for [PickerSource.BORROWED_BEFORE], 0 for a group friend. In one currency, the
 * payment's or the open one.
 * @param outInAnotherCurrency 1.0.0 (W14 review, BW14a-12): true when something is still out on [source]'s side in another
 * currency, so [outMinor] 0 does not mean that everything was paid back.
 * @param matchesPayment true for the person the payment's payee names: listed first, "Matches the name on the
 * payment", and chosen to start with (on the Borrowed side only when exactly one matches, spec-E.md R2).
 */
data class PickerPerson(
    val choice: PersonChoice,
    val name: String,
    val shortName: String,
    val source: PickerSource,
    val outMinor: Long,
    val outInAnotherCurrency: Boolean,
    val matchesPayment: Boolean,
)
