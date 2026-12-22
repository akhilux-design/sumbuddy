package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The friend button's word and the hint line of a payment that can pay back money borrowed (1.0.0 part E2,
 * build/keep/v1.0.0/spec-E.md b6, b7, b13; E 112 to E 114; step S12).
 */
class PayBackFacesTest {
    private val now = Instant.parse("2026-11-16T06:30:00Z")
    private val today = LocalDate.of(2026, 11, 16)
    private val sneha = LendPerson(id = 4, name = "Sneha Rao", personKey = "name:sneha rao", createdAt = now)
    private val rahul = LendPerson(id = 1, name = "Rahul Menon", personKey = "name:rahul menon", createdAt = now)

    private fun borrowed(id: Long, person: LendPerson, amount: Long, day: Int, currency: String = Expense.INR) = Loan(
        id = id, personId = person.id, amountMinor = amount, lentOn = LocalDate.of(2026, 11, day), createdAt = now,
        direction = LoanDirection.BORROWED, currency = currency,
    )

    private val snehaRent = OpenLoan(borrowed(21, sneha, 300_000, 2), sneha, 300_000)
    private val snehaTen = OpenLoan(borrowed(22, sneha, 200_000, 10), sneha, 100_000)
    private val rahulToday = OpenLoan(borrowed(23, rahul, 100_000, 16), rahul, 100_000)

    private fun payment(
        amount: Long,
        to: String?,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        currency: String = Expense.INR,
        category: Category = Category.OTHER,
    ) = Expense(
        id = 50, amountMinor = amount, currency = currency, direction = Direction.DEBIT, counterparty = to, category = category,
        occurredAt = now, source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI,
    )

    @Test fun nothingBorrowedOpenKeepsLentToAFriend() {
        // b6: with nothing borrowed open the button stays "Lent to a friend" (no face at all).
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao"), BorrowedOpen(), today))
        // A loan given back in full is not open.
        val repaid = snehaRent.copy(outMinor = 0)
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao"), BorrowedOpen(listOf(repaid)), today))
    }

    @Test fun oneLoanOpenWithTheLenderGivesTheBorrowedOnHint() {
        val face = PayBackFaces.of(payment(300_000, "Sneha Rao"), BorrowedOpen(listOf(snehaRent, rahulToday), mapOf(4L to "Sneha")), today)
        assertEquals(PayBackHint.BorrowedOn(300_000, "Sneha", LocalDate.of(2026, 11, 2), today), face?.hint)
    }

    @Test fun severalLoansOpenWithTheLenderGiveWhatIsStillToGiveBack() {
        val face = PayBackFaces.of(payment(400_000, "Sneha Rao"), BorrowedOpen(listOf(snehaRent, snehaTen)), today)
        // ₹3,000 and ₹1,000 still out; without a name map the short name is worked out.
        assertEquals(PayBackHint.StillToGiveBack(400_000, "Sneha"), face?.hint)
    }

    @Test fun aPaymentNobodyMatchesStillOffersPayingBackWithoutAHint() {
        // b6: the button reads "Lent or paid back" whenever something borrowed is open; b7: no hint without a match.
        val face = PayBackFaces.of(payment(45_000, "Swiggy"), BorrowedOpen(listOf(snehaRent)), today)
        assertNotNull(face)
        assertNull(face?.hint)
    }

    @Test fun aPaymentThatCannotPayBackHasNoFace() {
        val open = BorrowedOpen(listOf(snehaRent))
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao", status = ExpenseStatus.LENT), open, today))
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao", status = ExpenseStatus.GAVE_BACK), open, today))
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao", category = Category.CARD_BILL), open, today))
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao").copy(groupExpenseId = "g-1"), open, today))
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao").copy(direction = Direction.CREDIT), open, today))
    }

    @Test fun loansOfAnotherCurrencyAreLeftOut() {
        // b13: a dollar loan never makes a rupee payment "Lent or paid back", nor the other way round.
        val dollars = OpenLoan(borrowed(30, sneha, 5_000, 2, currency = "USD"), sneha, 5_000)
        assertNull(PayBackFaces.of(payment(300_000, "Sneha Rao"), BorrowedOpen(listOf(dollars), added = setOf("INR", "USD")), today))
        val inDollars = payment(5_000, "Sneha Rao", currency = "USD")
        val face = PayBackFaces.of(inDollars, BorrowedOpen(listOf(snehaRent, dollars), added = setOf("INR", "USD")), today)
        assertEquals(PayBackHint.BorrowedOn(5_000, "Sneha", LocalDate.of(2026, 11, 2), today, "USD"), face?.hint)
        // A currency the person did not add cannot pay back.
        assertNull(PayBackFaces.of(inDollars, BorrowedOpen(listOf(dollars)), today))
    }
}
