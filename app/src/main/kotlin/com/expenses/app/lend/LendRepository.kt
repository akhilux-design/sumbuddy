package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.TransactionRunner
import com.expenses.app.groups.data.Person
import com.expenses.app.groups.match.OwingFriend
import com.expenses.app.ui.format.shortName
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Money lent to friends (0.4.0, spec b and c) and, from 1.0.0, money borrowed from them (build/keep/v1.0.0/spec-E.md):
 * loans, repayments and the people lent to or borrowed from, kept on this phone only. Nothing here is sent to the
 * server, needs sign-in or is cleared on sign-out; SMS text is never read or stored.
 *
 * Every write runs in one transaction. A payment marked as lent gets the status LENT, and one paying back money
 * borrowed GAVE_BACK, through [ExpenseRepository], so it leaves every spending total by construction, and Family
 * follows it there. Money in marked as borrowed is not touched. Reads are [Flow]s that emit again on every change of
 * loans, repayments, people or the payments behind them. Days are in the time zone of [clock].
 *
 * Directions (spec-E.md b11): every read takes a [LoanDirection] (LENT when not given, as in 0.4.0) or returns both
 * sides labelled. A friend paying back, the lending question and the group matcher's step-aside see lent loans only.
 * Currencies (spec-G.md b10): the lists and totals take a currency (rupees when not given); a repayment and a "paid
 * back" are matched only against loans in the currency of the money that moved.
 *
 * @param knownPeople friends from the person's groups (`GroupsRepository.observeKnownPeople`; none when signed out),
 * offered by the picker after the people lent to before.
 * @param openCurrency 1.0.0: the currencies the person added (part G; rupees only until then): which money in can be
 * borrowed and which payments can be lent or pay back (R7).
 */
class LendRepository(
    private val dao: LendDao,
    private val expenses: ExpenseRepository,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val knownPeople: () -> Flow<List<Person>> = { flowOf(emptyList()) },
    private val openCurrency: () -> Flow<OpenCurrency> = { flowOf(OpenCurrency.Rupees) },
) {
    /** Everything lent, as one value; emits again on every change. */
    private val snapshot: Flow<LendSnapshot> = combine(
        dao.observePeople(),
        dao.observeLoans(),
        dao.observeRepayments(),
        dao.observeLinkedPayments(),
    ) { people, loans, repayments, payments ->
        LendSnapshot(people, loans, repayments, payments.associateBy { it.expense.id })
    }

    // ---- Marking a payment as lent (b3, b4) ----

    /**
     * Marks payment [expenseId] as lent to [who] with [note] (b3), in one transaction: the payment becomes LENT (its
     * status before is kept on the loan) and a loan of its whole amount on its day is stored.
     *
     * @return the new loan's id; null when nothing was written: the payment cannot be lent any more
     * ([LendMath.whyNotLend] says why, A 12) or [who] is not a person (a blank or too long name, someone gone).
     */
    suspend fun lendPayment(expenseId: Long, who: PersonChoice, note: String?): Long? =
        transactions.run { lendPaymentNow(expenseId, who, note) }

    private suspend fun lendPaymentNow(expenseId: Long, who: PersonChoice, note: String?): Long? {
        if (dao.loanOfPayment(expenseId) != null) return null
        val row = expenses.get(expenseId) ?: return null
        val added = added()
        if (!LendMath.canLend(row, added)) return null
        val personId = personIdFor(who) ?: return null
        val prior = expenses.markLent(expenseId, added)
        if (prior == null) {
            dao.deleteUnusedPeople()
            return null
        }
        return dao.insertLoan(
            Loan(
                personId = personId,
                amountMinor = row.amountMinor,
                lentOn = dayOf(row.occurredAt),
                note = LendMath.cleanNote(note),
                expenseId = expenseId,
                priorStatus = prior,
                createdAt = clock.instant(),
                currency = row.currency,
            ),
        )
    }

    // ---- Marking money in as borrowed (1.0.0, spec-E.md b3, b4) ----

    /**
     * Why money in [creditId] cannot be marked as borrowed now ([LendMath.whyNotBorrow]), or null when it can: what E 107
     * says when [borrowPayment] wrote nothing.
     */
    suspend fun borrowRefusalFor(creditId: Long): BorrowRefusal? = transactions.run { borrowRefusalNow(creditId) }

    private suspend fun borrowRefusalNow(creditId: Long): BorrowRefusal? {
        val credit = expenses.getWithAccount(creditId)
        return LendMath.whyNotBorrow(
            credit = credit?.expense,
            accountType = credit?.account?.type,
            isRepayment = isLentRepayment(creditId),
            isBorrowed = dao.loanOfPayment(creditId) != null,
            added = added(),
        )
    }

    /**
     * Marks money in [creditId] as borrowed from [who] with [note] (spec-E.md b4), in one transaction: a BORROWED loan of
     * its whole amount on its day in its currency, with [Loan.priorStatus] ADDED. The money in itself is not touched.
     * The screen cancels the lending question for it (`repaid:<creditId>`).
     *
     * @return the new loan's id; null when nothing was written: [borrowRefusalFor] says why, or [who] is not a person.
     */
    suspend fun borrowPayment(creditId: Long, who: PersonChoice, note: String?): Long? = transactions.run {
        val credit = expenses.get(creditId)
        if (credit == null || borrowRefusalNow(creditId) != null) {
            null
        } else {
            personIdFor(who)?.let { personId ->
                dao.insertLoan(
                    Loan(
                        personId = personId,
                        amountMinor = credit.amountMinor,
                        lentOn = dayOf(credit.occurredAt),
                        note = LendMath.cleanNote(note),
                        expenseId = creditId,
                        priorStatus = ExpenseStatus.ADDED,
                        createdAt = clock.instant(),
                        direction = LoanDirection.BORROWED,
                        currency = credit.currency,
                    ),
                )
            }
        }
    }

    /**
     * Money in of the last [days] days in [currency] that could be borrowed by hand's "Came into your bank?" (spec-E.md
     * R1): it passes [LendMath.whyNotBorrow] and is linked to no loan, newest first.
     *
     * 1.0.0 part I (build/keep/v1.0.0/spec-I.md b10): an income typed by hand is never offered (it is the person's own
     * record, with no bank message behind it), nor is money in counted as Salary or Interest (an employer or a bank is
     * not a friend lending). Read money in counted as Pocket money, Gift or Other income stays listed: money from Mom
     * that a rule counted may be money borrowed from her, and linking it takes it out of income.
     */
    suspend fun recentUnlinkedMoneyIn(days: Int = 30, currency: String = Expense.INR): List<ExpenseWithAccount> {
        val today = today()
        val added = added()
        val linked = dao.loans().mapNotNull { it.expenseId }.toSet() + dao.repayments().mapNotNull { it.creditExpenseId }
        return expenses.observeAddedBetween(today.minusDays(days.toLong()), today).first()
            .filter { row ->
                row.expense.currency == currency && row.expense.id !in linked &&
                    row.expense.source != ExpenseSource.MANUAL && row.expense.category !in NEVER_BORROWED &&
                    LendMath.whyNotBorrow(row.expense, row.account?.type, isRepayment = false, isBorrowed = false, added = added) == null
            }
            .sortedWith(compareByDescending<ExpenseWithAccount> { it.expense.occurredAt }.thenByDescending { it.expense.id })
    }

    // ---- Paying back money borrowed (1.0.0, spec-E.md b6 to b9) ----

    /**
     * Places payment [debitId] on borrowed loan [loanId] (spec-E.md b8), in one transaction: the chosen loan takes the
     * smaller of the amount and what is out on it, then the same lender's other open borrowed loans in the payment's
     * currency take what is left, oldest first. Each part is a repayment carrying the payment's id and day and the status
     * it had; the payment becomes GAVE_BACK. What is left over all of that lender's loans needs [extra]: with none,
     * nothing is written and [PayBackResult.NeedsAnswer] says how much; [ExtraAnswer.LEND_IT] also stores a lent loan of
     * it ([Loan.fromDebitId]); [ExtraAnswer.LEAVE_OUT] leaves it in no total.
     */
    suspend fun repayFromDebit(debitId: Long, loanId: Long, extra: ExtraAnswer?): PayBackResult = transactions.run {
        repayFromDebitNow(debitId, loanId, extra)
    }

    private suspend fun repayFromDebitNow(debitId: Long, loanId: Long, extra: ExtraAnswer?): PayBackResult {
        val debit = expenses.get(debitId)
        val added = added()
        val open = debit?.let { openLoansNow(LoanDirection.BORROWED, it.currency) }.orEmpty()
        LendMath.whyNotPayBack(debit, open.isNotEmpty(), added)?.let { return PayBackResult.CannotMark(it) }
        val payment = debit ?: return PayBackResult.CannotMark(PayBackRefusal.GONE)
        val chosen = open.firstOrNull { it.loan.id == loanId } ?: return PayBackResult.CannotMark(PayBackRefusal.LOAN_CLOSED)
        val allocation = LendMath.allocate(payment.amountMinor, loanId, open)
        val leftover = allocation.leftoverMinor
        if (leftover > 0 && extra == null) return PayBackResult.NeedsAnswer(leftover)
        val prior = expenses.markGaveBack(debitId, added) ?: return PayBackResult.CannotMark(PayBackRefusal.GONE)
        val day = dayOf(payment.occurredAt)
        allocation.parts.forEach { part ->
            dao.insertRepayment(
                LoanRepayment(
                    loanId = part.loanId,
                    amountMinor = part.amountMinor,
                    paidOn = day,
                    creditExpenseId = debitId,
                    createdAt = clock.instant(),
                    priorStatus = prior,
                ),
            )
        }
        val extraLoanId = if (leftover > 0 && extra == ExtraAnswer.LEND_IT) {
            dao.insertLoan(
                Loan(
                    personId = chosen.person.id,
                    amountMinor = leftover,
                    lentOn = day,
                    createdAt = clock.instant(),
                    direction = LoanDirection.LENT,
                    currency = payment.currency,
                    fromDebitId = debitId,
                ),
            )
        } else {
            null
        }
        return PayBackResult.Done(allocation.parts, extraLoanId)
    }

    /**
     * "Not a repayment" on a paying-back payment, Undo and Review's Undo (spec-E.md b9), in one transaction: every part
     * payment [debitId] paid goes, the lent loan made from its rest goes (with its repayments, as [deleteLoan]), and the
     * payment goes back to the status it had (DETECTED when none is kept) while it is still GAVE_BACK.
     *
     * @return false when it paid nothing back.
     */
    suspend fun unmarkDebit(debitId: Long): Boolean = transactions.run { unmarkDebitNow(debitId) }

    private suspend fun unmarkDebitNow(debitId: Long): Boolean {
        val loans = dao.loans().associateBy { it.id }
        val parts = dao.repaymentsOfCredit(debitId).filter { loans[it.loanId]?.direction == LoanDirection.BORROWED }
        val extraLoan = dao.loanFromDebit(debitId)
        if (parts.isEmpty() && extraLoan == null) return false
        parts.forEach { dao.deleteRepayment(it.id) }
        extraLoan?.let { deleteLoanNow(it) }
        val prior = parts.firstNotNullOfOrNull { it.priorStatus } ?: ExpenseStatus.DETECTED
        expenses.unmarkGaveBack(debitId, prior)
        dao.deleteUnusedPeople()
        return true
    }

    /**
     * Who payment [debitId] may be paying back ([LendMath.suggestPayBack]), among borrowed loans open in its currency.
     * [PayBackSuggestion.None] when it cannot pay back ([LendMath.whyNotPayBack]).
     */
    suspend fun payBackSuggestionFor(debitId: Long): PayBackSuggestion {
        val debit = expenses.get(debitId) ?: return PayBackSuggestion.None
        val open = openLoansNow(LoanDirection.BORROWED, debit.currency)
        if (LendMath.whyNotPayBack(debit, open.isNotEmpty(), added()) != null) return PayBackSuggestion.None
        return LendMath.suggestPayBack(DebitFacts(debit.amountMinor, debit.counterparty, debit.counterpartyVpa, debit.paidWith), open)
    }

    /**
     * Why payment [debitId] cannot pay back money borrowed now ([LendMath.whyNotPayBack]), or null when it can: whether
     * "Lent or paid back" is offered, and what E 107 says.
     */
    suspend fun payBackRefusalFor(debitId: Long): PayBackRefusal? {
        val debit = expenses.get(debitId)
        val open = debit?.let { openLoansNow(LoanDirection.BORROWED, it.currency) }.orEmpty()
        return LendMath.whyNotPayBack(debit, open.isNotEmpty(), added())
    }

    /**
     * For the group matcher (spec-E.md R11): true when [friend] may have a loan with the person, either way, so a group
     * settle-up is asked, never cleared by itself.
     *
     * A loan keeps the key its friend had when it was made: a phone number, or a typed name. The friend's key changes when
     * they join the group by its link, so a person with a loan is [friend] by any of their keys, or by the first name
     * alone (W14 review, BW14a-15). Another friend of that first name only makes the group ask.
     */
    suspend fun hasLoansWith(friend: OwingFriend): Boolean {
        val firstNames = friend.names.mapNotNullTo(HashSet(), LendMath::firstNameOf)
        return dao.peopleWithLoans().any { it.personKey in friend.keys || LendMath.firstNameOf(it.name) in firstNames }
    }

    // ---- Deleting ----

    /**
     * "Not lent", Undo and "Delete loan" (b4), in one transaction: the loan and its repayments go; its payment, when it
     * is still here, goes back to the status it had (DETECTED when none is kept); money in that was one of its
     * repayments is plain money in again, so the parts of that money in that paid the friend's other loans go too and
     * it can be marked again; a person left with no loan is removed.
     *
     * 1.0.0 (spec-E.md b4, b9): for a borrowed loan ("Not borrowed"), each payment that gave it back is taken back first
     * ([unmarkDebit]), then the loan and its by-hand repayments go; its money in stays plain money in. A lent loan made
     * from a paying-back payment's rest goes alone: the payment stays GAVE_BACK.
     *
     * @return false when the loan was already gone.
     */
    suspend fun deleteLoan(loanId: Long): Boolean = transactions.run {
        val loan = dao.loan(loanId)
        if (loan == null) {
            false
        } else {
            deleteLoanNow(loan)
            dao.deleteUnusedPeople()
            true
        }
    }

    private suspend fun deleteLoanNow(loan: Loan) {
        val payers = dao.repaymentsOf(loan.id).mapNotNull { it.creditExpenseId }.toSet()
        if (loan.direction == LoanDirection.BORROWED) {
            payers.forEach { unmarkDebitNow(it) }
        } else {
            payers.forEach { dao.deleteRepaymentsOfCredit(it) }
        }
        dao.deleteRepaymentsOf(loan.id)
        dao.deleteLoan(loan.id)
        if (loan.direction == LoanDirection.LENT) {
            loan.expenseId?.let { expenses.unmarkLent(it, loan.priorStatus ?: ExpenseStatus.DETECTED) }
        }
    }

    /** Undo on Review payments: [deleteLoan] for the loan made from payment [expenseId], if there is one. */
    suspend fun deleteLoanOfPayment(expenseId: Long): Boolean = transactions.run {
        dao.loanOfPayment(expenseId)?.let { deleteLoan(it.id) } ?: false
    }

    // ---- By hand (b8) ----

    /**
     * Adds a loan by hand: no payment behind it, never an expense.
     *
     * @param amountMinor 1 minor unit to [LendMath.maxAmountMinor] of [currency].
     * @param lentOn not after today.
     * @param direction 1.0.0: lent (as 0.4.0) or borrowed (spec-E.md b10).
     * @param currency 1.0.0: the open currency (part G); rupees when not given.
     * @return the new loan's id, or null when an input is not valid (nothing is written).
     */
    suspend fun addLoan(
        who: PersonChoice,
        amountMinor: Long,
        lentOn: LocalDate,
        note: String?,
        direction: LoanDirection = LoanDirection.LENT,
        currency: String = Expense.INR,
    ): Long? {
        if (amountMinor !in 1..LendMath.maxAmountMinor(currency) || lentOn.isAfter(today())) return null
        return transactions.run {
            personIdFor(who)?.let { personId ->
                dao.insertLoan(
                    Loan(
                        personId = personId,
                        amountMinor = amountMinor,
                        lentOn = lentOn,
                        note = LendMath.cleanNote(note),
                        createdAt = clock.instant(),
                        direction = direction,
                        currency = currency,
                    ),
                )
            }
        }
    }

    /**
     * Edits a loan (b8). The person and the note can always change (moving a loan moves its repayments; a person left
     * with no loan is removed). For a loan made from a payment, and (1.0.0, spec-E.md b10, E 149) for the lent loan
     * made from what a paying-back payment paid over ([Loan.fromDebitId]), the amount and day are the payment's:
     * [amountMinor] and [lentOn] are left alone. By hand, the amount cannot be less than what is already back nor above
     * [LendMath.maxAmountMinor] of its currency, and the day cannot be after today.
     *
     * @param amountMinor the new amount, or null to keep it.
     * @param lentOn the new day, or null to keep it.
     * @param note the note, or null or blank for none.
     * @param direction 1.0.0 (spec-E.md b10, R15): the side to move a loan by hand to, or null to keep it. Only a loan
     * typed by hand with no repayment from a payment or money in and not made from a paying-back payment can move.
     * @return false when nothing was written: the loan is gone or an input is not valid.
     */
    suspend fun editLoan(
        loanId: Long,
        who: PersonChoice,
        amountMinor: Long?,
        lentOn: LocalDate?,
        note: String?,
        direction: LoanDirection? = null,
    ): Boolean = transactions.run { editLoanNow(loanId, who, amountMinor, lentOn, note, direction) }

    private suspend fun editLoanNow(
        loanId: Long,
        who: PersonChoice,
        amountMinor: Long?,
        lentOn: LocalDate?,
        note: String?,
        direction: LoanDirection?,
    ): Boolean {
        val loan = dao.loan(loanId) ?: return false
        val byHand = loan.priorStatus == null
        // The amount and day of a loan from a payment are the payment's, and so are those of the lent loan made from what
        // a paying-back payment paid over (spec-E.md b10, E 149), which has no prior status.
        val typed = byHand && loan.fromDebitId == null
        val amount = if (typed) amountMinor ?: loan.amountMinor else loan.amountMinor
        val day = if (typed) lentOn ?: loan.lentOn else loan.lentOn
        val repayments = dao.repaymentsOf(loanId)
        val back = LendMath.backOf(repayments)
        // A loan from a payment keeps the payment's day, which an SMS may print as tomorrow: only a day typed by hand is
        // checked, so its friend and note can still change.
        if (amount !in 1..LendMath.maxAmountMinor(loan.currency) || amount < back || (typed && day.isAfter(today()))) return false
        val side = direction ?: loan.direction
        val canMove = byHand && loan.expenseId == null && loan.fromDebitId == null && repayments.all { it.creditExpenseId == null }
        if (side != loan.direction && !canMove) return false
        val personId = personIdFor(who) ?: return false
        dao.updateLoan(
            loan.copy(personId = personId, amountMinor = amount, lentOn = day, note = LendMath.cleanNote(note), direction = side),
        )
        dao.deleteUnusedPeople()
        return true
    }

    /**
     * Whether loan [loanId] can move to the other side on Edit loan (spec-E.md b10, R15): typed by hand, with no
     * repayment from a payment or money in, and not made from a paying-back payment. False when it is gone.
     */
    suspend fun canChangeSide(loanId: Long): Boolean {
        val loan = dao.loan(loanId) ?: return false
        return loan.priorStatus == null && loan.expenseId == null && loan.fromDebitId == null &&
            dao.repaymentsOf(loanId).all { it.creditExpenseId == null }
    }

    // ---- Repayments (b5) ----

    /**
     * "Add a repayment" on a loan: [amountMinor] from 1 paisa to what is still out, on [paidOn] (not after today).
     *
     * @return false when nothing was written: the loan is gone, the amount is 0 or more than what is out, or the day
     * is in the future.
     */
    suspend fun addRepayment(loanId: Long, amountMinor: Long, paidOn: LocalDate): Boolean = transactions.run {
        val loan = dao.loan(loanId)
        val out = loan?.let { LendMath.outOf(it, dao.repaymentsOf(loanId)) } ?: 0
        if (loan == null || amountMinor <= 0 || amountMinor > out || paidOn.isAfter(today())) {
            false
        } else {
            dao.insertRepayment(LoanRepayment(loanId = loanId, amountMinor = amountMinor, paidOn = paidOn, createdAt = clock.instant()))
            true
        }
    }

    /**
     * "Mark as repaid" on a loan: one repayment of everything still out, today, with no payment.
     *
     * @return false when the loan is gone or nothing is out.
     */
    suspend fun markRepaid(loanId: Long): Boolean = transactions.run {
        val loan = dao.loan(loanId)
        val out = loan?.let { LendMath.outOf(it, dao.repaymentsOf(loanId)) } ?: 0
        if (out <= 0) {
            false
        } else {
            dao.insertRepayment(LoanRepayment(loanId = loanId, amountMinor = out, paidOn = today(), createdAt = clock.instant()))
            true
        }
    }

    /**
     * "Remove" on a repayment: only that row goes (other parts of the same money in stay); the loan's status follows.
     * 1.0.0 (spec-E.md b9, R8): a part paid by a paying-back payment is [unmarkDebit] of that payment: every part goes,
     * on every loan, and the payment goes back.
     *
     * @return false when it was already gone.
     */
    suspend fun removeRepayment(repaymentId: Long): Boolean = transactions.run {
        val repayment = dao.repayment(repaymentId)
        val debitId = repayment?.creditExpenseId?.takeIf { dao.loan(repayment.loanId)?.direction == LoanDirection.BORROWED }
        when {
            repayment == null -> false
            debitId != null -> unmarkDebitNow(debitId)
            else -> {
                dao.deleteRepayment(repaymentId)
                true
            }
        }
    }

    /**
     * Marks money in [creditExpenseId] as paying back loan [loanId] (b5), in one transaction: the chosen loan takes the
     * smaller of the amount and what is out on it, then the same friend's other open loans take what is left, oldest
     * first. Each part is a repayment carrying the credit's id and day; what is left stays plain money in. The credit
     * itself does not change.
     *
     * @return where the money went; null when nothing was written: the credit is gone, is not money in that is listed
     * (ADDED) in rupees or an added currency, is already a repayment or a borrowed loan's money in (1.0.0), or the loan
     * is gone, repaid, borrowed or in another currency (B 37).
     */
    suspend fun repayFromCredit(creditExpenseId: Long, loanId: Long): Allocation? =
        transactions.run { repayFromCreditNow(creditExpenseId, loanId) }

    private suspend fun repayFromCreditNow(creditExpenseId: Long, loanId: Long): Allocation? {
        val credit = expenses.get(creditExpenseId) ?: return null
        if (!isRepayableCredit(credit) || dao.repaymentsOfCredit(creditExpenseId).isNotEmpty()) return null
        val allocation = LendMath.allocate(credit.amountMinor, loanId, openLoansNow(LoanDirection.LENT, credit.currency))
        if (allocation.parts.isEmpty()) return null
        val day = dayOf(credit.occurredAt)
        allocation.parts.forEach { part ->
            dao.insertRepayment(
                LoanRepayment(
                    loanId = part.loanId,
                    amountMinor = part.amountMinor,
                    paidOn = day,
                    creditExpenseId = creditExpenseId,
                    createdAt = clock.instant(),
                ),
            )
        }
        return allocation
    }

    /**
     * "Not a repayment" on money in, and Undo on its result screen: every repayment made from [creditExpenseId] goes.
     *
     * @return false when it was no repayment.
     */
    suspend fun unmarkCredit(creditExpenseId: Long): Boolean = transactions.run {
        if (dao.repaymentsOfCredit(creditExpenseId).isEmpty()) {
            false
        } else {
            dao.deleteRepaymentsOfCredit(creditExpenseId)
            true
        }
    }

    // ---- Suggesting (b6, b7) ----

    /**
     * Who money in [creditExpenseId] may be from ([LendMath.suggest]), among lent loans in its currency.
     * [RepaidSuggestion.None] when it is not money in that is listed, is already a repayment or a borrowed loan's money
     * in, or nothing is open.
     */
    suspend fun suggestionFor(creditExpenseId: Long): RepaidSuggestion {
        val credit = expenses.get(creditExpenseId) ?: return RepaidSuggestion.None
        return suggestionFor(credit)
    }

    /**
     * For the group matcher (b7): true when a loan may be what [credit] pays back, so the matcher steps aside and the
     * lending screen asks.
     */
    suspend fun mayMatch(credit: Expense): Boolean = suggestionFor(credit) != RepaidSuggestion.None

    private suspend fun suggestionFor(credit: Expense): RepaidSuggestion {
        if (!isRepayableCredit(credit) || dao.repaymentsOfCredit(credit.id).isNotEmpty()) return RepaidSuggestion.None
        val facts = CreditFacts(credit.amountMinor, credit.counterparty, credit.counterpartyVpa, credit.paidWith)
        return LendMath.suggest(facts, openLoansNow(LoanDirection.LENT, credit.currency))
    }

    /**
     * Every loan of [direction] (lent when not given) with something out, in [currency] (null: every currency), with its
     * person and the payee of its payment, oldest first.
     */
    suspend fun openLoans(direction: LoanDirection = LoanDirection.LENT, currency: String? = null): List<OpenLoan> =
        openLoansNow(direction, currency)

    private suspend fun openLoansNow(direction: LoanDirection, currency: String?): List<OpenLoan> {
        val people = dao.people().associateBy { it.id }
        val repayments = dao.repayments().groupBy { it.loanId }
        return dao.loans().filter { it.direction == direction && (currency == null || it.currency == currency) }.mapNotNull { loan ->
            val out = LendMath.outOf(loan, repayments[loan.id].orEmpty())
            val person = people[loan.personId]
            if (out <= 0 || person == null) return@mapNotNull null
            val payment = loan.expenseId?.let { expenses.get(it) }
            OpenLoan(loan, person, out, payment?.counterparty, payment?.counterpartyVpa)
        }
    }

    // ---- People (b9) ----

    /**
     * The people the picker lists (A 06, C 73), in this order: those the payment's payee [payee] (UPI ID [vpa]) names,
     * marked [PickerPerson.matchesPayment]; then people lent to before, latest loan first; then friends from the
     * person's groups not listed yet, by name. With no payee (Add a loan), nobody is marked.
     *
     * 1.0.0 (spec-E.md b5): [direction] BORROWED lists the mirror: matched people first ([LendMath.borrowMatches]), then
     * people borrowed from before, then people only lent to, then group friends. Lent lists people only borrowed from
     * after the people lent to, and keeps 0.4.0's match. What is out is in [currency] (rupees when not given);
     * [PickerPerson.outInAnotherCurrency] says when something is out in another one.
     */
    suspend fun pickerPeople(
        payee: String?,
        vpa: String?,
        direction: LoanDirection = LoanDirection.LENT,
        currency: String = Expense.INR,
    ): List<PickerPerson> {
        val data = snapshot.first()
        val known = knownPeople().first()
        val other = if (direction == LoanDirection.LENT) LoanDirection.BORROWED else LoanDirection.LENT
        fun latestOf(side: LoanDirection) =
            data.loans.filter { it.direction == side }.groupBy { it.personId }.mapValues { (_, loans) -> loans.maxWith(LOAN_ORDER) }
        val latestSame = latestOf(direction)
        val latestOther = latestOf(other)
        val sameBefore = data.people.filter { it.id in latestSame }
            .sortedWith(compareByDescending(LOAN_ORDER) { latestSame.getValue(it.id) })
        val otherBefore = data.people.filter { it.id in latestOther && it.id !in latestSame }
            .sortedWith(compareByDescending(LOAN_ORDER) { latestOther.getValue(it.id) })
        val keys = data.people.map { it.personKey }.toSet()
        val fromGroups = known.filter { it.key !in keys }.sortedBy { it.name.lowercase() }
        val names = sameBefore.map { it.name } + otherBefore.map { it.name } + fromGroups.map { it.name }
        fun sourceOf(side: LoanDirection) = if (side == LoanDirection.LENT) PickerSource.LENT_BEFORE else PickerSource.BORROWED_BEFORE
        fun before(person: LendPerson, side: LoanDirection) = PickerPerson(
            choice = PersonChoice.Existing(person.id),
            name = person.name,
            shortName = shortName(person.name, names),
            source = sourceOf(side),
            outMinor = data.side(side, currency).outOfPerson(person.id),
            outInAnotherCurrency = data.loans.any {
                it.personId == person.id && it.direction == side && it.currency != currency && data.view(it).outMinor > 0
            },
            matchesPayment = false,
        )
        val rows = sameBefore.map { before(it, direction) } + otherBefore.map { before(it, other) } + fromGroups.map { friend ->
            PickerPerson(
                choice = PersonChoice.Known(friend.key, friend.name),
                name = friend.name,
                shortName = shortName(friend.name, names),
                source = PickerSource.GROUP,
                outMinor = 0,
                outInAnotherCurrency = false,
                matchesPayment = false,
            )
        }
        val marked = if (direction == LoanDirection.LENT) {
            rows.map { it.copy(matchesPayment = LendMath.payeeNames(it.name, payee, vpa)) }
        } else {
            val candidates = rows.map { Candidate(it.choice, it.name, (it.choice as? PersonChoice.Existing)?.let { c -> data.upiIdsOf(c.personId) }.orEmpty()) }
            val facts = CreditFacts(0, payee, vpa, PaidWith.OTHER)
            val matched = LendMath.borrowMatches(facts, candidates).map { it.choice }.toSet()
            rows.map { it.copy(matchesPayment = it.choice in matched) }
        }
        return marked.filter { it.matchesPayment } + marked.filterNot { it.matchesPayment }
    }

    /**
     * The person [who] is, stored when new. A typed name that is, trimmed and ignoring case, the name of someone lent
     * to before is that person; a group friend already lent to is found by key. Null for a blank or too long name or
     * someone gone.
     */
    private suspend fun personIdFor(who: PersonChoice): Long? = when (who) {
        is PersonChoice.Existing -> dao.person(who.personId)?.id
        is PersonChoice.Known -> LendMath.cleanName(who.name)?.let { name ->
            dao.personByKey(who.key)?.id ?: dao.insertPerson(LendPerson(name = name, personKey = who.key, createdAt = clock.instant()))
        }
        is PersonChoice.Typed -> LendMath.cleanName(who.name)?.let { name ->
            val key = LendMath.personKeyOfTyped(name)
            val people = dao.people()
            (people.firstOrNull { it.personKey == key } ?: people.firstOrNull { it.name.trim().equals(name, ignoreCase = true) })?.id
                ?: dao.insertPerson(LendPerson(name = name, personKey = key, createdAt = clock.instant()))
        }
    }

    // ---- Reads ----

    /**
     * The totals of the Lent screen and of Home's and You's entries (C 50, C 53, C 54): lent loans in [currency] only
     * (spec-G.md b10; rupees when not given).
     */
    fun observeSummary(currency: String = Expense.INR): Flow<LentSummary> =
        snapshot.map { it.side(LoanDirection.LENT, currency).summary() }.distinctUntilChanged()

    /** 1.0.0 (spec-E.md b2, b12): both sides' totals in [currency]: Home's LENT AND BORROWED card, You's row, the section. */
    fun observeLendSummary(currency: String = Expense.INR): Flow<LendSummary> = snapshot.map { data ->
        LendSummary(data.side(LoanDirection.LENT, currency).summary(), data.side(LoanDirection.BORROWED, currency).summary())
    }.distinctUntilChanged()

    /**
     * Everyone lent to (or, 1.0.0, borrowed from: [direction]) in [currency], for the Lent screen: people with something
     * out first, most first (then by name), then those who paid everything back, latest repaid first. Filtering keeps
     * this order (Open, Repaid, All of C 54 to C 56).
     */
    fun observePeople(direction: LoanDirection = LoanDirection.LENT, currency: String = Expense.INR): Flow<List<LentPersonRow>> =
        snapshot.map { it.side(direction, currency).personRows() }.distinctUntilChanged()

    /**
     * One person's page, with their lent loans in [currency] only (Remind sums these, spec-E.md R5); null once they have
     * no such loan.
     */
    fun observePerson(personId: Long, currency: String = Expense.INR): Flow<LentPersonDetail?> =
        snapshot.map { it.side(LoanDirection.LENT, currency).person(personId) }.distinctUntilChanged()

    /**
     * 1.0.0 (spec-E.md E 133 to E 135): one person's page with both sides in [currency] and the overall line; null once
     * they have no loan in it either way.
     */
    fun observePersonDetail(personId: Long, currency: String = Expense.INR): Flow<PersonDetail?> =
        snapshot.map { it.personDetail(personId, currency) }.distinctUntilChanged()

    /** One loan's page; null once it is deleted. */
    fun observeLoan(loanId: Long): Flow<LoanDetail?> = snapshot.map { it.loan(loanId) }.distinctUntilChanged()

    /** The loan made from payment [expenseId] (Expense detail of a lent payment, A 14); null when it has none. */
    fun observeLoanOfPayment(expenseId: Long): Flow<LoanDetail?> =
        snapshot.map { data -> data.loans.firstOrNull { it.expenseId == expenseId }?.let { data.loan(it.id) } }.distinctUntilChanged()

    /**
     * Every loan of [direction] (lent when not given) in [currency] with something out, oldest first (day, then id), with
     * its person and its payment's payee.
     */
    fun observeOpenLoans(direction: LoanDirection = LoanDirection.LENT, currency: String = Expense.INR): Flow<List<OpenLoan>> =
        snapshot.map { it.side(direction, currency).openLoans() }.distinctUntilChanged()

    /**
     * What money in [creditExpenseId] paid back (B 39, B 40, B 42): its loans in the order the money was placed, and
     * what the friend still owes now; null while it is no repayment of a lent loan.
     */
    fun observeCreditRepayment(creditExpenseId: Long): Flow<CreditRepayment?> =
        snapshot.map { it.creditRepayment(creditExpenseId) }.distinctUntilChanged()

    /**
     * Whether a loan uses money in [creditId] already: a friend paid a lent loan back with it, or it was borrowed (W14
     * review, BW14a-2). It is then no friend settling up a group: the group's question about it is over.
     */
    fun observeUsesMoneyIn(creditId: Long): Flow<Boolean> = snapshot.map { data ->
        data.creditRepayment(creditId) != null ||
            data.loans.any { it.expenseId == creditId && it.direction == LoanDirection.BORROWED }
    }.distinctUntilChanged()

    /**
     * 1.0.0 (spec-E.md E 119 to E 122): what paying-back payment [debitId] paid, and the lent loan made from its rest;
     * null while it pays nothing back.
     */
    fun observeDebitRepayment(debitId: Long): Flow<DebitRepayment?> =
        snapshot.map { it.debitRepayment(debitId) }.distinctUntilChanged()

    /**
     * 1.0.0 part E2 (S12; spec-E.md b6, b7): the borrowed loans open in [currency], their lenders' short names and the
     * currencies the person added, for the friend button and the hint line of a payment ([PayBackFaces.of]).
     */
    fun observeBorrowedOpen(currency: String = Expense.INR): Flow<BorrowedOpen> = combine(
        snapshot.map { data ->
            val side = data.side(LoanDirection.BORROWED, currency)
            side.openLoans() to side.personRows().associate { it.person.id to it.shortName }
        }.distinctUntilChanged(),
        openCurrency().map { it.added }.distinctUntilChanged(),
    ) { (open, names), added -> BorrowedOpen(open, names, added) }.distinctUntilChanged()

    /**
     * What lending says about payment rows, by expense id: a payment marked as lent ([LendLabel.Lent]) and money in
     * that paid loans back ([LendLabel.PaidBack]); 1.0.0, money in borrowed ([LendLabel.Borrowed]) and a payment paying
     * back money borrowed ([LendLabel.GaveBack]).
     */
    fun observePaymentLabels(): Flow<Map<Long, LendLabel>> = snapshot.map { it.labels() }.distinctUntilChanged()

    /** Everyone lent to, in the order they were first lent to (their avatar colours follow it, [lendAvatarColors]). */
    fun observePeopleByFirstLent(): Flow<List<LendPerson>> =
        dao.observePeople().map { people -> people.sortedWith(compareBy({ it.createdAt }, { it.id })) }.distinctUntilChanged()

    private fun today(): LocalDate = LocalDate.now(clock)

    private fun dayOf(at: Instant): LocalDate = at.atZone(clock.zone).toLocalDate()

    /**
     * Money in a friend may be paying back a lent loan with: listed (ADDED), above 0, in rupees or an added currency, and
     * not a borrowed loan's money in (spec-E.md b11).
     */
    private suspend fun isRepayableCredit(expense: Expense): Boolean =
        LendMath.isRepayableCredit(expense, added()) && dao.loanOfPayment(expense.id)?.direction != LoanDirection.BORROWED

    /** True when money in [creditId] is a repayment of a lent loan. */
    private suspend fun isLentRepayment(creditId: Long): Boolean {
        val parts = dao.repaymentsOfCredit(creditId)
        return parts.any { dao.loan(it.loanId)?.direction == LoanDirection.LENT }
    }

    /** The currencies the person added (rupees always among them). */
    private suspend fun added(): Set<String> = openCurrency().first().added

    /**
     * The currencies the person added (rupees always among them), as they change: money in any of them can be marked as
     * paying back a lent loan in its own currency ([LendMath.isRepayableCredit]; W8 review, BW8-3) or as borrowed.
     */
    fun observeAddedCurrencies(): Flow<Set<String>> = openCurrency().map { it.added }.distinctUntilChanged()

    private companion object {
        /** Oldest first: day, then id. */
        val LOAN_ORDER: Comparator<Loan> = compareBy({ it.lentOn }, { it.id })

        /** Income that is never a friend's loan ([recentUnlinkedMoneyIn], spec-I.md b10): an employer's, a bank's. */
        val NEVER_BORROWED: Set<Category> = setOf(Category.SALARY, Category.INTEREST)
    }
}

/** Everything lent at one moment, and what the screens read of it. */
private data class LendSnapshot(
    val people: List<LendPerson>,
    val loans: List<Loan>,
    val repayments: List<LoanRepayment>,
    val payments: Map<Long, ExpenseWithAccount>,
) {
    private val byLoan: Map<Long, List<LoanRepayment>> = repayments.groupBy { it.loanId }
    private val peopleById: Map<Long, LendPerson> = people.associateBy { it.id }
    private val allNames: List<String> = people.map { it.name }

    /** Only the loans of [direction] in [currency], with their repayments (spec-E.md b11, spec-G.md b10). */
    fun side(direction: LoanDirection, currency: String): LendSnapshot {
        val mine = loans.filter { it.direction == direction && it.currency == currency }
        val ids = mine.map { it.id }.toSet()
        return copy(loans = mine, repayments = repayments.filter { it.loanId in ids })
    }

    /** The UPI IDs of the money in borrowed from person [personId] and of the payments lent to them. */
    fun upiIdsOf(personId: Long): Set<String> =
        loans.filter { it.personId == personId }.mapNotNull { loan -> loan.expenseId?.let { payments[it]?.expense?.counterpartyVpa } }.toSet()

    fun shortNameOf(person: LendPerson): String = shortName(person.name, allNames)

    fun view(loan: Loan): LoanView {
        val paid = byLoan[loan.id].orEmpty()
        val back = LendMath.backOf(paid)
        val status = LendMath.statusOf(loan.amountMinor, back)
        return LoanView(
            loan = loan,
            backMinor = back,
            outMinor = LendMath.outOf(loan.amountMinor, back),
            status = status,
            payment = loan.expenseId?.let { payments[it] },
            repaidOn = if (status == LoanStatus.REPAID) paid.maxOfOrNull { it.paidOn } else null,
            paidBackPayment = loan.fromDebitId?.let { payments[it] },
        )
    }

    fun outOfPerson(personId: Long): Long = loans.filter { it.personId == personId }.sumOf { view(it).outMinor }

    fun summary(): LentSummary {
        val views = loans.map(::view)
        val outByPerson = views.groupBy { it.loan.personId }.mapValues { (_, list) -> list.sumOf { it.outMinor } }
        val open = outByPerson.filterValues { it > 0 }.keys
        return LentSummary(
            stillOutMinor = views.sumOf { it.outMinor },
            lentInAllMinor = views.sumOf { it.loan.amountMinor },
            gotBackMinor = views.sumOf { it.backMinor },
            openPeople = open.size,
            people = outByPerson.size,
            loans = views.size,
            onlyOpenName = open.singleOrNull()?.let { peopleById[it] }?.let(::shortNameOf),
        )
    }

    fun personRows(): List<LentPersonRow> {
        val rows = loans.groupBy { it.personId }.mapNotNull { (personId, theirs) ->
            val person = peopleById[personId] ?: return@mapNotNull null
            val views = theirs.map(::view)
            val out = views.sumOf { it.outMinor }
            LentPersonRow(
                person = person,
                shortName = shortNameOf(person),
                lentMinor = views.sumOf { it.loan.amountMinor },
                backMinor = views.sumOf { it.backMinor },
                outMinor = out,
                loanCount = views.size,
                latestLentOn = theirs.maxOf { it.lentOn },
                repaidOn = if (out == 0L) theirs.flatMap { byLoan[it.id].orEmpty() }.maxOfOrNull { it.paidOn } else null,
            )
        }
        val open = rows.filter { it.open }.sortedWith(compareByDescending<LentPersonRow> { it.outMinor }.thenBy { it.shortName.lowercase() })
        val repaid = rows.filterNot { it.open }
            .sortedWith(compareByDescending<LentPersonRow> { it.repaidOn }.thenBy { it.shortName.lowercase() })
        return open + repaid
    }

    fun person(personId: Long): LentPersonDetail? {
        val person = peopleById[personId] ?: return null
        val views = loans.filter { it.personId == personId }.map(::view)
        if (views.isEmpty()) return null
        return LentPersonDetail(
            person = person,
            shortName = shortNameOf(person),
            loans = views.sortedWith(compareByDescending<LoanView> { it.loan.lentOn }.thenByDescending { it.loan.id }),
            lentMinor = views.sumOf { it.loan.amountMinor },
            backMinor = views.sumOf { it.backMinor },
            outMinor = views.sumOf { it.outMinor },
        )
    }

    fun loan(loanId: Long): LoanDetail? {
        val loan = loans.firstOrNull { it.id == loanId } ?: return null
        val person = peopleById[loan.personId] ?: return null
        return LoanDetail(
            view = view(loan),
            person = person,
            shortName = shortNameOf(person),
            repayments = byLoan[loanId].orEmpty().map { RepaymentView(it, it.creditExpenseId?.let(payments::get)) },
        )
    }

    fun personDetail(personId: Long, currency: String): PersonDetail? {
        val person = peopleById[personId] ?: return null
        val lent = side(LoanDirection.LENT, currency).person(personId)
        val borrowed = side(LoanDirection.BORROWED, currency).person(personId)
        if (lent == null && borrowed == null) return null
        val overall = LendMath.overall(lent?.outMinor ?: 0, borrowed?.outMinor ?: 0)
        return PersonDetail(person, shortNameOf(person), lent, borrowed, overall)
    }

    fun creditRepayment(creditId: Long): CreditRepayment? {
        val loansById = loans.associateBy { it.id }
        val mine = repayments.filter { it.creditExpenseId == creditId && loansById[it.loanId]?.direction == LoanDirection.LENT }
            .sortedBy { it.id }
        if (mine.isEmpty()) return null
        val parts = mine.groupBy { it.loanId }.mapNotNull { (loanId, rows) ->
            loansById[loanId]?.let { CreditPart(view(it), rows.sumOf { row -> row.amountMinor }) }
        }
        val first = parts.firstOrNull()?.view?.loan ?: return null
        val person = peopleById[first.personId] ?: return null
        return CreditRepayment(person, shortNameOf(person), parts, side(LoanDirection.LENT, first.currency).outOfPerson(person.id))
    }

    fun debitRepayment(debitId: Long): DebitRepayment? {
        val loansById = loans.associateBy { it.id }
        val mine = repayments.filter { it.creditExpenseId == debitId && loansById[it.loanId]?.direction == LoanDirection.BORROWED }
            .sortedBy { it.id }
        if (mine.isEmpty()) return null
        val parts = mine.groupBy { it.loanId }.mapNotNull { (loanId, rows) ->
            loansById[loanId]?.let { CreditPart(view(it), rows.sumOf { row -> row.amountMinor }) }
        }
        val first = parts.firstOrNull()?.view?.loan ?: return null
        val person = peopleById[first.personId] ?: return null
        val extra = loans.firstOrNull { it.fromDebitId == debitId }?.let(::view)
        val prior = mine.firstNotNullOfOrNull { it.priorStatus } ?: ExpenseStatus.DETECTED
        return DebitRepayment(
            person,
            shortNameOf(person),
            parts,
            side(LoanDirection.BORROWED, first.currency).outOfPerson(person.id),
            extra,
            prior,
        )
    }

    fun openLoans(): List<OpenLoan> = loans.mapNotNull { loan ->
        val out = view(loan).outMinor
        val person = peopleById[loan.personId]
        if (out <= 0 || person == null) return@mapNotNull null
        val payment = loan.expenseId?.let { payments[it] }?.expense
        OpenLoan(loan, person, out, payment?.counterparty, payment?.counterpartyVpa)
    }

    fun labels(): Map<Long, LendLabel> {
        val labels = mutableMapOf<Long, LendLabel>()
        for (loan in loans) {
            val id = loan.expenseId ?: continue
            val person = peopleById[loan.personId] ?: continue
            labels[id] = if (loan.direction == LoanDirection.BORROWED) {
                LendLabel.Borrowed(person.id, person.name, shortNameOf(person), loan.id, loan.note)
            } else {
                val view = view(loan)
                LendLabel.Lent(person.id, person.name, shortNameOf(person), loan.id, view.status, view.outMinor, loan.note)
            }
        }
        val loansById = loans.associateBy { it.id }
        repayments.filter { it.creditExpenseId != null }.groupBy { it.creditExpenseId!! }.forEach { (paymentId, parts) ->
            val first = loansById[parts.first().loanId] ?: return@forEach
            val person = peopleById[first.personId] ?: return@forEach
            val loanIds = parts.map { it.loanId }
            labels[paymentId] = if (first.direction == LoanDirection.BORROWED) {
                val notes = loanIds.distinct().mapNotNull { loansById[it]?.note }
                LendLabel.GaveBack(person.id, person.name, shortNameOf(person), loanIds, parts.sumOf { it.amountMinor }, notes)
            } else {
                LendLabel.PaidBack(person.id, person.name, shortNameOf(person), loanIds, parts.sumOf { it.amountMinor })
            }
        }
        return labels
    }
}
