package com.expenses.app.lend

import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.TransactionRunner
import com.expenses.app.groups.data.Person
import com.expenses.app.ui.format.shortName
import com.expenses.parser.Direction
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
 * Money lent to friends (0.4.0, spec b and c): loans, repayments and the people lent to, kept on this phone only.
 * Nothing here is sent to the server, needs sign-in or is cleared on sign-out; SMS text is never read or stored.
 *
 * Every write runs in one transaction. A payment marked as lent gets the status LENT through [ExpenseRepository], so
 * it leaves every spending total by construction, and Family follows it there. Reads are [Flow]s that emit again on
 * every change of loans, repayments, people or the payments behind them. Days are in the time zone of [clock].
 *
 * @param knownPeople friends from the person's groups (`GroupsRepository.observeKnownPeople`; none when signed out),
 * offered by the picker after the people lent to before.
 */
class LendRepository(
    private val dao: LendDao,
    private val expenses: ExpenseRepository,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    private val knownPeople: () -> Flow<List<Person>> = { flowOf(emptyList()) },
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
        if (!LendMath.canLend(row)) return null
        val personId = personIdFor(who) ?: return null
        val prior = expenses.markLent(expenseId)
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
            ),
        )
    }

    /**
     * "Not lent", Undo and "Delete loan" (b4), in one transaction: the loan and its repayments go; its payment, when it
     * is still here, goes back to the status it had (DETECTED when none is kept); money in that was one of its
     * repayments is plain money in again, so the parts of that money in that paid the friend's other loans go too and
     * it can be marked again; a person left with no loan is removed.
     *
     * @return false when the loan was already gone.
     */
    suspend fun deleteLoan(loanId: Long): Boolean = transactions.run {
        val loan = dao.loan(loanId)
        if (loan == null) {
            false
        } else {
            dao.repaymentsOf(loanId).mapNotNull { it.creditExpenseId }.toSet().forEach { dao.deleteRepaymentsOfCredit(it) }
            dao.deleteRepaymentsOf(loanId)
            dao.deleteLoan(loanId)
            loan.expenseId?.let { expenses.unmarkLent(it, loan.priorStatus ?: ExpenseStatus.DETECTED) }
            dao.deleteUnusedPeople()
            true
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
     * @param amountMinor 1 paisa to [LendMath.MAX_AMOUNT_MINOR].
     * @param lentOn not after today.
     * @return the new loan's id, or null when an input is not valid (nothing is written).
     */
    suspend fun addLoan(who: PersonChoice, amountMinor: Long, lentOn: LocalDate, note: String?): Long? {
        if (amountMinor !in 1..LendMath.MAX_AMOUNT_MINOR || lentOn.isAfter(today())) return null
        return transactions.run {
            personIdFor(who)?.let { personId ->
                dao.insertLoan(
                    Loan(
                        personId = personId,
                        amountMinor = amountMinor,
                        lentOn = lentOn,
                        note = LendMath.cleanNote(note),
                        createdAt = clock.instant(),
                    ),
                )
            }
        }
    }

    /**
     * Edits a loan (b8). The person and the note can always change (moving a loan moves its repayments; a person left
     * with no loan is removed). For a loan made from a payment, the amount and day are the payment's: [amountMinor]
     * and [lentOn] are left alone. By hand, the amount cannot be less than what is already back nor above
     * [LendMath.MAX_AMOUNT_MINOR], and the day cannot be after today.
     *
     * @param amountMinor the new amount, or null to keep it.
     * @param lentOn the new day, or null to keep it.
     * @param note the note, or null or blank for none.
     * @return false when nothing was written: the loan is gone or an input is not valid.
     */
    suspend fun editLoan(loanId: Long, who: PersonChoice, amountMinor: Long?, lentOn: LocalDate?, note: String?): Boolean =
        transactions.run { editLoanNow(loanId, who, amountMinor, lentOn, note) }

    private suspend fun editLoanNow(loanId: Long, who: PersonChoice, amountMinor: Long?, lentOn: LocalDate?, note: String?): Boolean {
        val loan = dao.loan(loanId) ?: return false
        val byHand = loan.priorStatus == null
        val amount = if (byHand) amountMinor ?: loan.amountMinor else loan.amountMinor
        val day = if (byHand) lentOn ?: loan.lentOn else loan.lentOn
        val back = LendMath.backOf(dao.repaymentsOf(loanId))
        // A loan from a payment keeps the payment's day, which an SMS may print as tomorrow: only a day typed by hand is
        // checked, so its friend and note can still change.
        if (amount !in 1..LendMath.MAX_AMOUNT_MINOR || amount < back || (byHand && day.isAfter(today()))) return false
        val personId = personIdFor(who) ?: return false
        dao.updateLoan(loan.copy(personId = personId, amountMinor = amount, lentOn = day, note = LendMath.cleanNote(note)))
        dao.deleteUnusedPeople()
        return true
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
     *
     * @return false when it was already gone.
     */
    suspend fun removeRepayment(repaymentId: Long): Boolean = transactions.run {
        if (dao.repayment(repaymentId) == null) {
            false
        } else {
            dao.deleteRepayment(repaymentId)
            true
        }
    }

    /**
     * Marks money in [creditExpenseId] as paying back loan [loanId] (b5), in one transaction: the chosen loan takes the
     * smaller of the amount and what is out on it, then the same friend's other open loans take what is left, oldest
     * first. Each part is a repayment carrying the credit's id and day; what is left stays plain money in. The credit
     * itself does not change.
     *
     * @return where the money went; null when nothing was written: the credit is gone, is not rupee money in that is
     * listed (ADDED), is already a repayment, or the loan is gone or repaid (B 37).
     */
    suspend fun repayFromCredit(creditExpenseId: Long, loanId: Long): Allocation? =
        transactions.run { repayFromCreditNow(creditExpenseId, loanId) }

    private suspend fun repayFromCreditNow(creditExpenseId: Long, loanId: Long): Allocation? {
        val credit = expenses.get(creditExpenseId) ?: return null
        if (!isRupeeCredit(credit) || dao.repaymentsOfCredit(creditExpenseId).isNotEmpty()) return null
        val allocation = LendMath.allocate(credit.amountMinor, loanId, openLoansNow())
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
     * Who money in [creditExpenseId] may be from ([LendMath.suggest]). [RepaidSuggestion.None] when it is not rupee
     * money in that is listed, is already a repayment, or nothing is open.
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
        if (!isRupeeCredit(credit) || dao.repaymentsOfCredit(credit.id).isNotEmpty()) return RepaidSuggestion.None
        val facts = CreditFacts(credit.amountMinor, credit.counterparty, credit.counterpartyVpa, credit.paidWith)
        return LendMath.suggest(facts, openLoansNow())
    }

    /** Every loan with something out, with its person and the payee of its payment, oldest first. */
    suspend fun openLoans(): List<OpenLoan> = openLoansNow()

    private suspend fun openLoansNow(): List<OpenLoan> {
        val people = dao.people().associateBy { it.id }
        val repayments = dao.repayments().groupBy { it.loanId }
        return dao.loans().mapNotNull { loan ->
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
     */
    suspend fun pickerPeople(payee: String?, vpa: String?): List<PickerPerson> {
        val data = snapshot.first()
        val known = knownPeople().first()
        val latest = data.loans.groupBy { it.personId }.mapValues { (_, loans) -> loans.maxWith(LOAN_ORDER) }
        val lentBefore = data.people.filter { it.id in latest }.sortedWith(compareByDescending(LOAN_ORDER) { latest.getValue(it.id) })
        val keys = data.people.map { it.personKey }.toSet()
        val fromGroups = known.filter { it.key !in keys }.sortedBy { it.name.lowercase() }
        val names = lentBefore.map { it.name } + fromGroups.map { it.name }
        val rows = lentBefore.map { person ->
            PickerPerson(
                choice = PersonChoice.Existing(person.id),
                name = person.name,
                shortName = shortName(person.name, names),
                source = PickerSource.LENT_BEFORE,
                outMinor = data.outOfPerson(person.id),
                matchesPayment = LendMath.payeeNames(person.name, payee, vpa),
            )
        } + fromGroups.map { friend ->
            PickerPerson(
                choice = PersonChoice.Known(friend.key, friend.name),
                name = friend.name,
                shortName = shortName(friend.name, names),
                source = PickerSource.GROUP,
                outMinor = 0,
                matchesPayment = LendMath.payeeNames(friend.name, payee, vpa),
            )
        }
        return rows.filter { it.matchesPayment } + rows.filterNot { it.matchesPayment }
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

    /** The totals of the Lent screen and of Home's and You's entries (C 50, C 53, C 54). */
    fun observeSummary(): Flow<LentSummary> = snapshot.map { it.summary() }.distinctUntilChanged()

    /**
     * Everyone lent to, for the Lent screen: people with something out first, most first (then by name), then those
     * who paid everything back, latest repaid first. Filtering keeps this order (Open, Repaid, All of C 54 to C 56).
     */
    fun observePeople(): Flow<List<LentPersonRow>> = snapshot.map { it.personRows() }.distinctUntilChanged()

    /** One person's page; null once they have no loan (they are removed). */
    fun observePerson(personId: Long): Flow<LentPersonDetail?> = snapshot.map { it.person(personId) }.distinctUntilChanged()

    /** One loan's page; null once it is deleted. */
    fun observeLoan(loanId: Long): Flow<LoanDetail?> = snapshot.map { it.loan(loanId) }.distinctUntilChanged()

    /** The loan made from payment [expenseId] (Expense detail of a lent payment, A 14); null when it has none. */
    fun observeLoanOfPayment(expenseId: Long): Flow<LoanDetail?> =
        snapshot.map { data -> data.loans.firstOrNull { it.expenseId == expenseId }?.let { data.loan(it.id) } }.distinctUntilChanged()

    /** Every loan with something out, oldest first (day, then id), with its person and its payment's payee. */
    fun observeOpenLoans(): Flow<List<OpenLoan>> = snapshot.map { it.openLoans() }.distinctUntilChanged()

    /**
     * What money in [creditExpenseId] paid back (B 39, B 40, B 42): its loans in the order the money was placed, and
     * what the friend still owes now; null while it is no repayment.
     */
    fun observeCreditRepayment(creditExpenseId: Long): Flow<CreditRepayment?> =
        snapshot.map { it.creditRepayment(creditExpenseId) }.distinctUntilChanged()

    /**
     * What lending says about payment rows, by expense id: a payment marked as lent ([LendLabel.Lent]) and money in
     * that paid loans back ([LendLabel.PaidBack]).
     */
    fun observePaymentLabels(): Flow<Map<Long, LendLabel>> = snapshot.map { it.labels() }.distinctUntilChanged()

    /** Everyone lent to, in the order they were first lent to (their avatar colours follow it, [lendAvatarColors]). */
    fun observePeopleByFirstLent(): Flow<List<LendPerson>> =
        dao.observePeople().map { people -> people.sortedWith(compareBy({ it.createdAt }, { it.id })) }.distinctUntilChanged()

    private fun today(): LocalDate = LocalDate.now(clock)

    private fun dayOf(at: Instant): LocalDate = at.atZone(clock.zone).toLocalDate()

    private fun isRupeeCredit(expense: Expense): Boolean =
        expense.direction == Direction.CREDIT && expense.currency == Expense.INR && expense.status == ExpenseStatus.ADDED &&
            expense.amountMinor > 0

    private companion object {
        /** Oldest first: day, then id. */
        val LOAN_ORDER: Comparator<Loan> = compareBy({ it.lentOn }, { it.id })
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

    fun creditRepayment(creditId: Long): CreditRepayment? {
        val mine = repayments.filter { it.creditExpenseId == creditId }.sortedBy { it.id }
        if (mine.isEmpty()) return null
        val loansById = loans.associateBy { it.id }
        val parts = mine.groupBy { it.loanId }.mapNotNull { (loanId, rows) ->
            loansById[loanId]?.let { CreditPart(view(it), rows.sumOf { row -> row.amountMinor }) }
        }
        val person = parts.firstOrNull()?.let { peopleById[it.view.loan.personId] } ?: return null
        return CreditRepayment(person, shortNameOf(person), parts, outOfPerson(person.id))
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
            val view = view(loan)
            labels[id] = LendLabel.Lent(person.id, person.name, shortNameOf(person), loan.id, view.status, view.outMinor, loan.note)
        }
        val loansById = loans.associateBy { it.id }
        repayments.filter { it.creditExpenseId != null }.groupBy { it.creditExpenseId!! }.forEach { (creditId, parts) ->
            val person = loansById[parts.first().loanId]?.let { peopleById[it.personId] } ?: return@forEach
            labels[creditId] = LendLabel.PaidBack(person.id, person.name, shortNameOf(person), parts.map { it.loanId }, parts.sumOf { it.amountMinor })
        }
        return labels
    }
}
