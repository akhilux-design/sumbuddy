package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.format.MAX_AMOUNT_MINOR_OTHER
import com.expenses.app.ui.format.PayeeKinds
import com.expenses.parser.Banks
import com.expenses.parser.Direction

/**
 * The rules of lending (spec b2, b5, b6, b9) and, from 1.0.0, of borrowing (build/keep/v1.0.0/spec-E.md b2 to b7), pure
 * Kotlin: no Android, no database. Amounts are whole minor units in a `Long`; nothing is rounded. Loans of one currency
 * only ever meet loans and payments of that currency (spec-G.md b10): callers pass loans of one currency.
 */
object LendMath {
    /** The largest loan in rupees: ₹1,00,00,000 in paise, as Add expense allows. */
    const val MAX_AMOUNT_MINOR: Long = 1_000_000_000L

    /**
     * The largest loan in [currency], in its minor units (1.0.0, spec-G.md b2): [MAX_AMOUNT_MINOR] in rupees, the cap of
     * every other currency ([com.expenses.app.ui.format.MAX_AMOUNT_MINOR_OTHER]) otherwise, as typing allows.
     */
    fun maxAmountMinor(currency: String): Long = if (currency == Expense.INR) MAX_AMOUNT_MINOR else MAX_AMOUNT_MINOR_OTHER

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
     * Whether [expense] can be marked as lent (decision 5): a debit of the person's own (read from SMS or typed) in
     * rupees or a currency the person [added] (part G, R7), waiting, added or ignored, not split and not a Card bill
     * payment.
     */
    fun canLend(expense: Expense, added: Set<String> = RUPEES): Boolean = whyNotLend(expense, added) == null

    /**
     * Why [expense] cannot be marked as lent, or null when it can. A null [expense] is gone. A payment paying back money
     * borrowed, or moved to another currency (1.0.0), cannot be lent until that is taken back.
     */
    fun whyNotLend(expense: Expense?, added: Set<String> = RUPEES): CannotLend? = when {
        expense == null -> CannotLend.GONE
        expense.direction != Direction.DEBIT || expense.source == ExpenseSource.GROUP -> CannotLend.NOT_A_PAYMENT
        expense.status == ExpenseStatus.LENT -> CannotLend.ALREADY_LENT
        expense.status == ExpenseStatus.GAVE_BACK -> CannotLend.PAYING_BACK
        expense.status == ExpenseStatus.MOVED -> CannotLend.MOVED
        expense.groupExpenseId != null -> CannotLend.SPLIT
        expense.category == Category.CARD_BILL -> CannotLend.CARD_BILL
        expense.currency !in added + Expense.INR -> CannotLend.NOT_RUPEES
        else -> null
    }

    /**
     * Whether money in [credit] can be a friend paying back a lent loan (spec D5; 1.0.0, spec-G.md R3, R7): listed money
     * in (ADDED) above 0, in rupees or a currency the person [added]. It is matched only against lent loans in its own
     * currency ([LendRepository.repayFromCredit]); before the W8 review the screens and the question after new SMS took
     * rupees only, though a currency could be added (BW8-3).
     */
    fun isRepayableCredit(credit: Expense, added: Set<String> = RUPEES): Boolean =
        credit.direction == Direction.CREDIT && credit.currency in added + Expense.INR &&
            credit.status == ExpenseStatus.ADDED && credit.amountMinor > 0

    /**
     * Why money in [credit] cannot be marked as borrowed (1.0.0, spec-E.md b3), or null when it can: listed money in of
     * the person's own (ADDED), not into a credit card or wallet and not paid by card or wallet (a refund), in rupees or
     * a currency the person [added], not a friend paying a lent loan back ([isRepayment]) and not borrowed already
     * ([isBorrowed]). A null [credit] is gone. [accountType] is the type of the account it came into, or null.
     */
    fun whyNotBorrow(
        credit: Expense?,
        accountType: AccountType?,
        isRepayment: Boolean,
        isBorrowed: Boolean,
        added: Set<String> = RUPEES,
    ): BorrowRefusal? = when {
        credit == null -> BorrowRefusal.GONE
        credit.direction != Direction.CREDIT || credit.source == ExpenseSource.GROUP || credit.amountMinor <= 0 ->
            BorrowRefusal.NOT_MONEY_IN
        credit.status == ExpenseStatus.IGNORED -> BorrowRefusal.DELETED
        credit.status != ExpenseStatus.ADDED -> BorrowRefusal.NOT_MONEY_IN
        accountType == AccountType.CREDIT_CARD || accountType == AccountType.WALLET ||
            credit.paidWith == PaidWith.CARD || credit.paidWith == PaidWith.WALLET -> BorrowRefusal.REFUND
        credit.currency !in added + Expense.INR -> BorrowRefusal.CURRENCY
        isRepayment -> BorrowRefusal.REPAYMENT
        isBorrowed -> BorrowRefusal.ALREADY
        else -> null
    }

    /**
     * Why money in [credit] cannot be counted as income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4), or null when
     * "Count as income" is offered: listed money in of the person's own (ADDED), above 0, not into a credit card or
     * wallet and not paid by card or wallet (a refund, cashback, a card's payment received), in rupees or a currency
     * the person [added], not a friend paying a lent loan back ([isRepayment]), not the money in of a borrowed loan
     * ([isBorrowed]) and not in an income category already. A null [credit] is gone. [accountType] is the type of the
     * account it came into, or null. Mirrors [whyNotBorrow].
     */
    fun whyNotIncome(
        credit: Expense?,
        accountType: AccountType?,
        isRepayment: Boolean,
        isBorrowed: Boolean,
        added: Set<String> = RUPEES,
    ): IncomeRefusal? = when {
        credit == null -> IncomeRefusal.GONE
        credit.direction != Direction.CREDIT || credit.source == ExpenseSource.GROUP || credit.amountMinor <= 0 ->
            IncomeRefusal.NOT_MONEY_IN
        credit.status == ExpenseStatus.IGNORED -> IncomeRefusal.DELETED
        credit.status != ExpenseStatus.ADDED -> IncomeRefusal.NOT_MONEY_IN
        accountType == AccountType.CREDIT_CARD || accountType == AccountType.WALLET ||
            credit.paidWith == PaidWith.CARD || credit.paidWith == PaidWith.WALLET -> IncomeRefusal.REFUND
        credit.currency !in added + Expense.INR -> IncomeRefusal.CURRENCY
        isRepayment -> IncomeRefusal.REPAYMENT
        isBorrowed -> IncomeRefusal.BORROWED
        credit.category.isIncome -> IncomeRefusal.ALREADY
        else -> null
    }

    /**
     * Why payment [debit] cannot be marked as paying back money borrowed (1.0.0, spec-E.md b6, R9), or null when it can:
     * a debit of the person's own, waiting, added or ignored, not split, not a Card bill payment, not lent, not moved,
     * not paying back already, in rupees or a currency the person [added], while a borrowed loan is open in its currency
     * ([openBorrowedInCurrency]). A null [debit] is gone.
     */
    fun whyNotPayBack(debit: Expense?, openBorrowedInCurrency: Boolean, added: Set<String> = RUPEES): PayBackRefusal? = when {
        debit == null -> PayBackRefusal.GONE
        debit.direction != Direction.DEBIT || debit.source == ExpenseSource.GROUP || debit.amountMinor <= 0 ->
            PayBackRefusal.NOT_A_PAYMENT
        debit.groupExpenseId != null -> PayBackRefusal.SPLIT
        debit.category == Category.CARD_BILL -> PayBackRefusal.CARD_BILL
        debit.status == ExpenseStatus.LENT -> PayBackRefusal.LENT
        debit.status == ExpenseStatus.GAVE_BACK -> PayBackRefusal.ALREADY
        debit.status == ExpenseStatus.MOVED -> PayBackRefusal.MOVED
        debit.currency !in added + Expense.INR -> PayBackRefusal.CURRENCY
        !openBorrowedInCurrency -> PayBackRefusal.NOTHING_OPEN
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

    /**
     * The name on money in [counterparty] (UPI ID [vpa]) cleaned for "Borrowed from a friend" (1.0.0, spec-E.md b5, R3,
     * R4), or null when none is safe to fill in: a firm ("M/s …"), a UPI ID, a number, a bank, a shop or a company, too
     * short or too long. Honorifics are taken off and each word is put in title case: "MR. ANKIT JAIN" gives "Ankit
     * Jain".
     */
    fun nameFromMoneyIn(counterparty: String?, vpa: String?): String? {
        val trimmed = counterparty?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (FIRM.containsMatchIn(trimmed)) return null
        val name = withoutHonorifics(trimmed)
        val letters = name.count { it.isLetter() }
        return when {
            '@' in name || PayeeKinds.hasLongDigits(name) -> null
            letters < MIN_WORD || name.length > MAX_NAME -> null
            Banks.fromText(name) != null -> null
            PayeeKinds.nameIsShopOrCompany(name, vpa) -> null
            CategoryGuesser.guess(name, vpa) != Category.OTHER -> null
            else -> name.split(SPACES).joinToString(" ") { word -> word.lowercase().replaceFirstChar { it.titlecase() } }
        }
    }

    /**
     * Who money in [credit] may be borrowed from, among [candidates] (1.0.0, spec-E.md b5, R2), in their order. A
     * candidate matches when the money in's UPI ID is one of theirs, its cleaned name ([nameFromMoneyIn]) is theirs
     * ignoring case, or their first name (honorifics skipped) is a word of the cleaned name or of the UPI ID before "@".
     * A word is a run of 2 letters or more: digits part words, so "rahul22@okaxis" gives "rahul" (E 105). A first-name
     * match is contradicted, and so not a match, when both names have more than one word and none of the candidate's
     * other words is among the money in's ("Rahul Menon" against "RAHUL SHARMA").
     */
    fun borrowMatches(credit: CreditFacts, candidates: List<Candidate>): List<Candidate> {
        val vpa = credit.counterpartyVpa?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val cleaned = nameFromMoneyIn(credit.counterparty, credit.counterpartyVpa)
        val nameWords = letterWords(cleaned)
        val vpaWords = letterWords(vpa?.substringBefore('@'))
        return candidates.filter { candidate ->
            when {
                vpa != null && candidate.upiIds.any { it.trim().lowercase() == vpa } -> true
                cleaned != null && withoutHonorifics(candidate.name).equals(cleaned, ignoreCase = true) -> true
                else -> firstNameMatches(candidate.name, nameWords, vpaWords)
            }
        }
    }

    /**
     * Who payment [debit] may be paying back (1.0.0, spec-E.md b7), among the lenders of [open] (borrowed loans with
     * something out, in the payment's currency):
     * - a lender matches by name when the payee's UPI ID is the UPI ID of money in borrowed from them, the payee's name
     *   (honorifics off) is the name on that money in ignoring case, or their first name is a word of the payee's name or
     *   of its UPI ID before "@" (letters only: "rahul22@okaxis" gives "rahul"), not contradicted ([borrowMatches]);
     * - a lender matches by amount when the payment is exactly what is out on one of their loans or everything still to
     *   give back to them, only for a payment by UPI, bank transfer or an unknown way, and only when the payee does not
     *   look like a shop or company (its name, and its UPI ID even with no name; R4).
     * Results as [suggest]: one by name wins; with several by name, the one of them that also matches by amount wins;
     * with none by name, one by amount wins; otherwise [PayBackSuggestion.Several] or [PayBackSuggestion.None].
     */
    fun suggestPayBack(debit: DebitFacts, open: List<OpenLoan>): PayBackSuggestion {
        val lenders = open.filter { it.outMinor > 0 }.groupBy { it.person.id }
        if (lenders.isEmpty() || debit.amountMinor <= 0) return PayBackSuggestion.None
        val byName = lenders.filter { (_, loans) -> payeeIsLender(debit, loans) }.keys.sorted()
        val byAmount = lenders.filter { (_, loans) -> paysLenderByAmount(debit, loans) }.keys.sorted()
        fun one(personId: Long, reason: MatchReason) =
            PayBackSuggestion.One(personId, suggestedLoan(debit.amountMinor, lenders.getValue(personId)).loan.id, reason)
        return when {
            byName.size == 1 -> one(byName.single(), MatchReason.SAME_NAME)
            byName.size > 1 -> byName.filter { it in byAmount }.singleOrNull()?.let { one(it, MatchReason.SAME_NAME) }
                ?: PayBackSuggestion.Several(byName)
            byAmount.size == 1 -> one(byAmount.single(), MatchReason.SAME_AMOUNT)
            byAmount.size > 1 -> PayBackSuggestion.Several(byAmount)
            else -> PayBackSuggestion.None
        }
    }

    /**
     * The person page's overall line (1.0.0, spec-E.md b2) from what is [stillToComeBack] and [stillToGiveBack] with one
     * friend in one currency: null unless both are above 0.
     */
    fun overall(stillToComeBack: Long, stillToGiveBack: Long): Overall? {
        if (stillToComeBack <= 0 || stillToGiveBack <= 0) return null
        val d = stillToComeBack - stillToGiveBack
        return when {
            d > 0 -> Overall.TheyOwe(d)
            d < 0 -> Overall.ToGiveBack(-d)
            else -> Overall.Even
        }
    }

    /** The key of a typed name ([LendPerson.personKey]): "name:" and the trimmed name in lower case. */
    fun personKeyOfTyped(name: String): String = "name:" + name.trim().lowercase()

    /**
     * The first name in [name], in lower case and without an honorific ("Dr. Rahul Menon" gives "rahul"), or null when it
     * holds no word of 2 letters.
     */
    fun firstNameOf(name: String): String? = letterWords(withoutHonorifics(name)).firstOrNull()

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

    /**
     * The words borrowing matches names by (1.0.0, spec-E.md b5 (c) and b7; design E 105): runs of 2 letters or more,
     * digits parting them, so a UPI ID's "rahul22" gives "rahul" and "b2b" gives nothing. Lending keeps [words].
     */
    private fun letterWords(text: String?): List<String> =
        text.orEmpty().lowercase().split(NOT_A_LETTER).filter { it.length >= MIN_WORD }

    /** [name] without leading honorifics (Mr, Mrs, Ms, Miss, Dr, Smt, Shri, Shree, Sri, with or without a dot). */
    private fun withoutHonorifics(name: String): String {
        var rest = name.trim()
        while (true) {
            val match = HONORIFIC.find(rest) ?: return rest
            val next = rest.substring(match.range.last + 1).trim()
            if (next.isEmpty()) return rest
            rest = next
        }
    }

    /**
     * Whether [name]'s first word (honorifics skipped) is one of [nameWords] or [vpaWords], and the match is not
     * contradicted: when both names have more than one word, one of [name]'s other words is among the payment's words
     * (its name's, or its UPI ID's when it printed no name).
     */
    private fun firstNameMatches(name: String, nameWords: List<String>, vpaWords: List<String>): Boolean {
        val theirs = letterWords(withoutHonorifics(name))
        val first = theirs.firstOrNull() ?: return false
        if (first !in nameWords && first !in vpaWords) return false
        val other = nameWords.ifEmpty { vpaWords }
        val contradicted = theirs.size > 1 && other.size > 1 && theirs.drop(1).none { it in other }
        return !contradicted
    }

    /** Whether the payee of [debit] names the lender of [loans] (b7): their money in's UPI ID or name, or first name. */
    private fun payeeIsLender(debit: DebitFacts, loans: List<OpenLoan>): Boolean {
        val vpa = debit.counterpartyVpa?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (vpa != null && loans.any { it.payeeVpa?.trim()?.lowercase() == vpa }) return true
        val payee = debit.counterparty?.trim()?.takeIf { it.isNotEmpty() }?.let(::withoutHonorifics)
        if (payee != null && loans.any { loan -> loan.payee?.let(::withoutHonorifics)?.equals(payee, ignoreCase = true) == true }) {
            return true
        }
        return firstNameMatches(loans.first().person.name, letterWords(payee), letterWords(vpa?.substringBefore('@')))
    }

    /** Whether [debit]'s amount alone points at the lender of [loans] (b7, R4). */
    private fun paysLenderByAmount(debit: DebitFacts, loans: List<OpenLoan>): Boolean {
        if (debit.paidWith !in AMOUNT_ALONE) return false
        if (debit.counterparty?.let { PayeeKinds.nameIsShopOrCompany(it, debit.counterpartyVpa) } == true) return false
        if (debit.counterpartyVpa?.let(PayeeKinds::upiIdIsShop) == true) return false
        return loans.any { it.outMinor == debit.amountMinor } || loans.sumOf { it.outMinor } == debit.amountMinor
    }

    /** Rupees only: what the lending rules allow until the person adds a currency (part G). */
    private val RUPEES: Set<String> = setOf(Expense.INR)

    /** How money must come for its amount alone to suggest a friend. */
    private val AMOUNT_ALONE = setOf(PaidWith.UPI, PaidWith.BANK_TRANSFER, PaidWith.OTHER)

    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private val NOT_A_LETTER = Regex("[^\\p{L}]+")
    private const val MIN_WORD = 2

    /** A firm's name: "M/s Shree Traders", "M/S. KUMAR AND SONS". */
    private val FIRM = Regex("^m\\s*/\\s*s\\b", RegexOption.IGNORE_CASE)

    /** One leading honorific, with or without a dot, then a space (or the dot alone). */
    private val HONORIFIC = Regex("^(?:mrs|mr|ms|miss|dr|smt|shri|shree|sri)(?:\\.\\s*|\\s+)", RegexOption.IGNORE_CASE)

    private val SPACES = Regex("\\s+")
}
