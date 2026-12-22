package com.expenses.app.lend

import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.shortName
import java.time.LocalDate

/**
 * What a payment's friend button and hint line read of money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b6,
 * b7; step S12): the borrowed loans open in one currency, each lender's short name, and the currencies the person added.
 *
 * @param open the borrowed loans with something still to give back, in one currency ([LendRepository.observeOpenLoans]).
 * @param names each lender's short name, by person id ([LendRepository.observePeople]).
 * @param added the currencies the person added (rupees always): a payment in another one cannot pay back (b13).
 */
data class BorrowedOpen(
    val open: List<OpenLoan> = emptyList(),
    val names: Map<Long, String> = emptyMap(),
    val added: Set<String> = setOf(Expense.INR),
)

/**
 * A payment that can be paying back (b6): its friend button reads "Lent or paid back" and opens the chooser (E 115,
 * E 116); Review's middle button keeps the word "Lent". [hint] is b7's line, shown only when one lender is suggested.
 */
data class PayBackFace(val hint: PayBackHint? = null)

/** The hint line under a payment's title (b7, E 112 to E 114): in place of "Last time you split …" when both apply. */
sealed interface PayBackHint {
    /** The lender's short name ("Sneha"). */
    val friend: String

    /** The payment's currency, the loans' own. */
    val currency: String

    /**
     * The lender has one loan open: "You borrowed ₹3,000 from Sneha on 2 Nov." (the loan's amount and day).
     *
     * @param amountMinor the loan's whole amount.
     * @param on the day it was borrowed.
     * @param today today, so the day is written without its year in the current year.
     */
    data class BorrowedOn(
        val amountMinor: Long,
        override val friend: String,
        val on: LocalDate,
        val today: LocalDate,
        override val currency: String = Expense.INR,
    ) : PayBackHint

    /** The lender has more than one loan open: "₹4,000 still to give back to Sneha." ([outMinor], all of them). */
    data class StillToGiveBack(val outMinor: Long, override val friend: String, override val currency: String = Expense.INR) : PayBackHint
}

/** Works out [PayBackFace] for a payment (b6, b7): pure, so Home, Review, Add to expenses and Expense detail agree. */
object PayBackFaces {
    /**
     * The face of [debit] with [borrowed] open in its currency, or null when it cannot pay back
     * ([LendMath.whyNotPayBack] gives a reason: it is not a payment, is split, a card bill payment, lent, already paying
     * back, moved, in a currency not added, or nothing borrowed is open): its friend button then reads "Lent to a friend"
     * as in 0.4.0. Loans of another currency in [borrowed] are left out.
     *
     * @param today today, for the hint's day.
     */
    fun of(debit: Expense, borrowed: BorrowedOpen, today: LocalDate): PayBackFace? {
        val open = borrowed.open.filter { it.loan.currency == debit.currency && it.outMinor > 0 }
        if (LendMath.whyNotPayBack(debit, open.isNotEmpty(), borrowed.added) != null) return null
        val facts = DebitFacts(debit.amountMinor, debit.counterparty, debit.counterpartyVpa, debit.paidWith)
        val one = LendMath.suggestPayBack(facts, open) as? PayBackSuggestion.One ?: return PayBackFace()
        val theirs = open.filter { it.person.id == one.personId }
        val first = theirs.firstOrNull() ?: return PayBackFace()
        val friend = borrowed.names[one.personId] ?: shortName(first.person.name)
        val hint = theirs.singleOrNull()?.let { loan ->
            PayBackHint.BorrowedOn(loan.loan.amountMinor, friend, loan.loan.lentOn, today, debit.currency)
        } ?: PayBackHint.StillToGiveBack(theirs.sumOf { it.outMinor }, friend, debit.currency)
        return PayBackFace(hint)
    }
}
