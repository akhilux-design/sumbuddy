package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.parser.Direction

/**
 * The rules of lending (spec b2, b5, b6, b9), pure Kotlin: no Android, no database. Amounts are whole paise in a
 * `Long`; nothing is rounded.
 */
object LendMath {
    /** The largest loan: ₹1,00,00,000 in paise, as Add expense allows. */
    const val MAX_AMOUNT_MINOR: Long = 1_000_000_000L

    /** The longest name of a person lent to. */
    const val MAX_NAME: Int = 40

    /** What came back on a loan: the sum of [repayments]. */
    fun backOf(repayments: List<LoanRepayment>): Long = repayments.sumOf { it.amountMinor }

    /** What is still out on [loan]: its amount minus what came back, never below 0. */
    fun outOf(loan: Loan, repayments: List<LoanRepayment>): Long = outOf(loan.amountMinor, backOf(repayments))

    /** What is still out on a loan of [amountMinor] with [backMinor] back, never below 0. */
    fun outOf(amountMinor: Long, backMinor: Long): Long = (amountMinor - backMinor).coerceAtLeast(0)

    /** Where [loan] stands with [repayments]. */
    fun statusOf(loan: Loan, repayments: List<LoanRepayment>): LoanStatus = statusOf(loan.amountMinor, backOf(repayments))

    /** Not repaid with nothing back, Repaid with the amount or more back, else Part repaid. */
    fun statusOf(amountMinor: Long, backMinor: Long): LoanStatus = when {
        backMinor <= 0 -> LoanStatus.NOT_REPAID
        backMinor >= amountMinor -> LoanStatus.REPAID
        else -> LoanStatus.PART_REPAID
    }

    /**
     * Whether [expense] can be marked as lent (decision 5): a rupee debit of the person's own (read from SMS or typed),
     * waiting, added or ignored, not split and not a Card bill payment.
     */
    fun canLend(expense: Expense): Boolean = whyNotLend(expense) == null

    /** Why [expense] cannot be marked as lent, or null when it can. A null [expense] is gone. */
    fun whyNotLend(expense: Expense?): CannotLend? = when {
        expense == null -> CannotLend.GONE
        expense.direction != Direction.DEBIT || expense.source == ExpenseSource.GROUP -> CannotLend.NOT_A_PAYMENT
        expense.status == ExpenseStatus.LENT -> CannotLend.ALREADY_LENT
        expense.groupExpenseId != null -> CannotLend.SPLIT
        expense.category == Category.CARD_BILL -> CannotLend.CARD_BILL
        expense.currency != Expense.INR -> CannotLend.NOT_RUPEES
        else -> null
    }

    /**
     * Places [amountMinor] (b5): the loan [chosenLoanId] takes the smaller of it and its out, then the same friend's
     * other loans in [open] take what is left, oldest first (day, then id), until nothing is left. Loans of other
     * people and loans with nothing out take nothing. When [chosenLoanId] is not in [open], nothing is placed.
     */
    fun allocate(amountMinor: Long, chosenLoanId: Long, open: List<OpenLoan>): Allocation {
        val chosen = open.firstOrNull { it.loan.id == chosenLoanId && it.outMinor > 0 }
        if (chosen == null || amountMinor <= 0) return Allocation(emptyList(), amountMinor.coerceAtLeast(0))
        val others = open
            .filter { it.person.id == chosen.person.id && it.loan.id != chosenLoanId && it.outMinor > 0 }
            .sortedWith(compareBy({ it.loan.lentOn }, { it.loan.id }))
        var left = amountMinor
        val parts = mutableListOf<AllocationPart>()
        for (loan in listOf(chosen) + others) {
            if (left == 0L) break
            val part = minOf(left, loan.outMinor)
            parts += AllocationPart(loan.loan.id, part)
            left -= part
        }
        return Allocation(parts, left)
    }

    /**
     * Who [credit] may be from (b6), among the friends of [open]:
     * - a friend matches by name when the credit's UPI ID is the UPI ID of a payment lent to them, the SMS name is the
     *   payee name of such a payment (ignoring case), or the friend's first name is one of the words of the SMS name
     *   or of the UPI ID before the `@` (words of 2 letters or more);
     * - a friend matches by amount when the amount is exactly what is out on one of their loans or everything they
     *   still owe, and only for money that came by UPI, bank transfer or an unknown way (a card or wallet credit is a
     *   refund).
     * One friend by name wins; with several by name, the one of them that also matches by amount wins; with none by
     * name, one by amount wins; otherwise several is [RepaidSuggestion.Several] and none is [RepaidSuggestion.None].
     */
    fun suggest(credit: CreditFacts, open: List<OpenLoan>): RepaidSuggestion {
        val friends = open.filter { it.outMinor > 0 }.groupBy { it.person.id }
        if (friends.isEmpty() || credit.amountMinor <= 0) return RepaidSuggestion.None
        val byName = friends.filter { (_, loans) -> matchesByName(credit, loans) }.keys.sorted()
        val byAmount = friends.filter { (_, loans) -> matchesByAmount(credit, loans) }.keys.sorted()
        fun one(personId: Long, reason: MatchReason) =
            RepaidSuggestion.One(personId, suggestedLoan(credit.amountMinor, friends.getValue(personId)).loan.id, reason)
        return when {
            byName.size == 1 -> one(byName.single(), MatchReason.SAME_NAME)
            byName.size > 1 -> byName.filter { it in byAmount }.singleOrNull()?.let { one(it, MatchReason.SAME_NAME) }
                ?: RepaidSuggestion.Several(byName)
            byAmount.size == 1 -> one(byAmount.single(), MatchReason.SAME_AMOUNT)
            byAmount.size > 1 -> RepaidSuggestion.Several(byAmount)
            else -> RepaidSuggestion.None
        }
    }

    /** The loan suggested for a friend's [loans]: the open one whose out equals [amountMinor], else the oldest open. */
    fun suggestedLoan(amountMinor: Long, loans: List<OpenLoan>): OpenLoan {
        val oldestFirst = loans.filter { it.outMinor > 0 }.sortedWith(compareBy({ it.loan.lentOn }, { it.loan.id }))
        return oldestFirst.firstOrNull { it.outMinor == amountMinor } ?: oldestFirst.first()
    }

    /**
     * Whether a payment to [payee] (UPI ID [vpa]) names the person [name]: the first name rule of [suggest], used by
     * the picker for "Matches the name on the payment" (b9).
     */
    fun payeeNames(name: String, payee: String?, vpa: String?): Boolean {
        val first = words(name).firstOrNull() ?: return false
        return first in words(payee) + words(vpa?.substringBefore('@'))
    }

    /** The key of a typed name ([LendPerson.personKey]): "name:" and the trimmed name in lower case. */
    fun personKeyOfTyped(name: String): String = "name:" + name.trim().lowercase()

    /** [name] trimmed when it is a name a person may have (1 to [MAX_NAME] characters, not blank), else null. */
    fun cleanName(name: String): String? = name.trim().takeIf { it.isNotEmpty() && it.length <= MAX_NAME }

    /** [note] trimmed, or null when it is blank. */
    fun cleanNote(note: String?): String? = note?.trim()?.takeIf { it.isNotEmpty() }

    private fun matchesByName(credit: CreditFacts, loans: List<OpenLoan>): Boolean {
        val vpa = credit.counterpartyVpa?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (vpa != null && loans.any { it.payeeVpa?.trim()?.lowercase() == vpa }) return true
        val smsName = credit.counterparty?.trim()?.takeIf { it.isNotEmpty() }
        if (smsName != null && loans.any { it.payee?.trim().equals(smsName, ignoreCase = true) }) return true
        return payeeNames(loans.first().person.name, credit.counterparty, credit.counterpartyVpa)
    }

    private fun matchesByAmount(credit: CreditFacts, loans: List<OpenLoan>): Boolean {
        if (credit.paidWith !in AMOUNT_ALONE) return false
        return loans.any { it.outMinor == credit.amountMinor } || loans.sumOf { it.outMinor } == credit.amountMinor
    }

    private fun words(text: String?): List<String> =
        text.orEmpty().lowercase().split(WORD_SPLIT).filter { it.length >= MIN_WORD }

    /** How money must come for its amount alone to suggest a friend. */
    private val AMOUNT_ALONE = setOf(PaidWith.UPI, PaidWith.BANK_TRANSFER, PaidWith.OTHER)

    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private const val MIN_WORD = 2
}
