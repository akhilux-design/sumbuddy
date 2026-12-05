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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of lending (spec b2, b5, b6, b9), with the sample data of the spec. */
class LendMathTest {
    private val now = Instant.parse("2026-11-16T06:30:00Z")
    private val rahul = LendPerson(id = 1, name = "Rahul Menon", personKey = "u-rahul", createdAt = now)
    private val priya = LendPerson(id = 2, name = "Priya Nair", personKey = "u-priya", createdAt = now)
    private val kiran = LendPerson(id = 3, name = "Kiran", personKey = "name:kiran", createdAt = now)
    private val rahulShah = LendPerson(id = 4, name = "Rahul Shah", personKey = "name:rahul shah", createdAt = now)

    private fun loan(id: Long, person: LendPerson, amount: Long, day: Int, month: Int = 11) =
        Loan(id = id, personId = person.id, amountMinor = amount, lentOn = LocalDate.of(2026, month, day), createdAt = now)

    private fun paid(loanId: Long, amount: Long) =
        LoanRepayment(loanId = loanId, amountMinor = amount, paidOn = LocalDate.of(2026, 11, 16), createdAt = now)

    private fun open(loan: Loan, person: LendPerson, out: Long = loan.amountMinor, payee: String? = null, vpa: String? = null) =
        OpenLoan(loan, person, out, payee, vpa)

    // Rahul: ₹5,000 of 12 Nov (₹3,000 out, paid to "Rahul Menon", rahul.menon@okhdfc) and ₹1,500 of 14 Nov.
    private val bike = loan(10, rahul, 500_000, 12)
    private val concert = loan(11, rahul, 150_000, 14)
    private val priyaLoan = loan(12, priya, 250_000, 16)
    private val openNow = listOf(
        open(bike, rahul, out = 300_000, payee = "Rahul Menon", vpa = "rahul.menon@okhdfc"),
        open(concert, rahul),
        open(priyaLoan, priya, payee = "Priya Nair"),
    )

    private fun credit(amount: Long, name: String? = null, vpa: String? = null, paidWith: PaidWith = PaidWith.UPI) =
        CreditFacts(amount, name, vpa, paidWith)

    @Test fun statusAndOutForNothingPartExactAndMoreBack() {
        val loan = loan(1, rahul, 500_000, 12)
        assertEquals(LoanStatus.NOT_REPAID, LendMath.statusOf(loan, emptyList()))
        assertEquals(500_000L, LendMath.outOf(loan, emptyList()))
        assertEquals(LoanStatus.PART_REPAID, LendMath.statusOf(loan, listOf(paid(1, 200_000))))
        assertEquals(300_000L, LendMath.outOf(loan, listOf(paid(1, 200_000))))
        assertEquals(200_000L, LendMath.backOf(listOf(paid(1, 150_000), paid(1, 50_000))))
        assertEquals(LoanStatus.REPAID, LendMath.statusOf(loan, listOf(paid(1, 200_000), paid(1, 300_000))))
        assertEquals(0L, LendMath.outOf(loan, listOf(paid(1, 500_000))))
        // More back than lent cannot be stored, but the maths never goes below 0.
        assertEquals(LoanStatus.REPAID, LendMath.statusOf(loan, listOf(paid(1, 600_000))))
        assertEquals(0L, LendMath.outOf(loan, listOf(paid(1, 600_000))))
    }

    @Test fun allocateFillsTheChosenLoanThenTheFriendsOthersOldestFirst() {
        // Less than the chosen loan's out, and exactly it.
        assertEquals(Allocation(listOf(AllocationPart(10, 200_000)), 0), LendMath.allocate(200_000, 10, openNow))
        assertEquals(Allocation(listOf(AllocationPart(10, 300_000)), 0), LendMath.allocate(300_000, 10, openNow))
        // More than the loan: the rest goes to the 14 Nov loan (B 33), never to Priya's.
        assertEquals(
            Allocation(listOf(AllocationPart(10, 300_000), AllocationPart(11, 100_000)), 0),
            LendMath.allocate(400_000, 10, openNow),
        )
        // More than everything Rahul owes: ₹500 stays money in (B 34).
        val all = LendMath.allocate(500_000, 10, openNow)
        assertEquals(listOf(AllocationPart(10, 300_000), AllocationPart(11, 150_000)), all.parts)
        assertEquals(50_000L, all.leftoverMinor)
        assertEquals(450_000L, all.placedMinor)
        // The chosen loan is not the oldest: it still goes first, then the older one.
        assertEquals(
            Allocation(listOf(AllocationPart(11, 150_000), AllocationPart(10, 50_000)), 0),
            LendMath.allocate(200_000, 11, openNow),
        )
        // A loan that is not open places nothing.
        assertEquals(Allocation(emptyList(), 200_000), LendMath.allocate(200_000, 99, openNow))
    }

    private fun payment(
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        direction: Direction = Direction.DEBIT,
        source: ExpenseSource = ExpenseSource.SMS,
        category: Category = Category.FOOD,
        currency: String = Expense.INR,
        groupExpenseId: String? = null,
    ) = Expense(
        id = 7, amountMinor = 250_000, currency = currency, direction = direction, counterparty = "Priya Nair", category = category,
        occurredAt = now, source = source, status = status, groupExpenseId = groupExpenseId,
    )

    @Test fun canLendAWaitingAddedOrIgnoredRupeeDebitOfThePersonsOwn() {
        for (status in listOf(ExpenseStatus.DETECTED, ExpenseStatus.ADDED, ExpenseStatus.IGNORED)) {
            assertTrue(status.name, LendMath.canLend(payment(status)))
        }
        assertTrue(LendMath.canLend(payment(source = ExpenseSource.MANUAL, status = ExpenseStatus.ADDED)))
        assertEquals(CannotLend.ALREADY_LENT, LendMath.whyNotLend(payment(ExpenseStatus.LENT)))
        assertEquals(CannotLend.SPLIT, LendMath.whyNotLend(payment(ExpenseStatus.ADDED, groupExpenseId = "g1")))
        assertEquals(CannotLend.CARD_BILL, LendMath.whyNotLend(payment(category = Category.CARD_BILL)))
        assertEquals(CannotLend.NOT_A_PAYMENT, LendMath.whyNotLend(payment(ExpenseStatus.ADDED, direction = Direction.CREDIT)))
        assertEquals(CannotLend.NOT_RUPEES, LendMath.whyNotLend(payment(currency = "USD")))
        assertEquals(
            CannotLend.NOT_A_PAYMENT,
            LendMath.whyNotLend(payment(ExpenseStatus.ADDED, source = ExpenseSource.GROUP, groupExpenseId = "g2")),
        )
        assertEquals(CannotLend.GONE, LendMath.whyNotLend(null))
        assertNull(LendMath.whyNotLend(payment()))
        assertFalse(LendMath.canLend(payment(ExpenseStatus.LENT)))
    }

    @Test fun oneFriendByNameIsSuggestedWithTheLoanThatMatchesTheAmountElseTheOldest() {
        // B 31: ₹2,000 from "RAHUL MENON": Rahul by name, his oldest open loan (12 Nov).
        assertEquals(
            RepaidSuggestion.One(rahul.id, bike.id, MatchReason.SAME_NAME),
            LendMath.suggest(credit(200_000, name = "RAHUL MENON"), openNow),
        )
        // ₹1,500 from Rahul: the 14 Nov loan has exactly that out.
        assertEquals(
            RepaidSuggestion.One(rahul.id, concert.id, MatchReason.SAME_NAME),
            LendMath.suggest(credit(150_000, name = "Rahul M"), openNow),
        )
        // The UPI ID of the payment lent to him, with no name printed.
        assertEquals(
            RepaidSuggestion.One(rahul.id, bike.id, MatchReason.SAME_NAME),
            LendMath.suggest(credit(100_000, vpa = "RAHUL.MENON@okhdfc"), openNow),
        )
        // The first name in the UPI ID before the @.
        assertEquals(
            RepaidSuggestion.One(priya.id, priyaLoan.id, MatchReason.SAME_NAME),
            LendMath.suggest(credit(10_000, vpa = "priya.n99@okicici"), openNow),
        )
        // The SMS name is the payee of the payment lent to her, whatever her own name in the app.
        val priyaAsP = priya.copy(name = "P")
        assertEquals(
            RepaidSuggestion.One(priya.id, priyaLoan.id, MatchReason.SAME_NAME),
            LendMath.suggest(credit(10_000, name = "priya nair"), listOf(open(priyaLoan, priyaAsP, payee = "Priya Nair"))),
        )
    }

    @Test fun oneFriendByAmountOnlyForUpiBankTransferOrUnknownMoneyIn() {
        // B 32: ₹2,500, the name unclear: what Priya still owes.
        val unclear = credit(250_000, name = "NEFT INWARD")
        assertEquals(RepaidSuggestion.One(priya.id, priyaLoan.id, MatchReason.SAME_AMOUNT), LendMath.suggest(unclear, openNow))
        assertEquals(
            RepaidSuggestion.One(priya.id, priyaLoan.id, MatchReason.SAME_AMOUNT),
            LendMath.suggest(unclear.copy(paidWith = PaidWith.BANK_TRANSFER), openNow),
        )
        assertEquals(
            RepaidSuggestion.One(priya.id, priyaLoan.id, MatchReason.SAME_AMOUNT),
            LendMath.suggest(unclear.copy(paidWith = PaidWith.OTHER), openNow),
        )
        // A card or wallet credit of the same amount is a refund.
        assertEquals(RepaidSuggestion.None, LendMath.suggest(unclear.copy(paidWith = PaidWith.CARD), openNow))
        assertEquals(RepaidSuggestion.None, LendMath.suggest(unclear.copy(paidWith = PaidWith.WALLET), openNow))
        // Everything Rahul still owes (₹4,500) matches him.
        assertEquals(RepaidSuggestion.One(rahul.id, bike.id, MatchReason.SAME_AMOUNT), LendMath.suggest(credit(450_000), openNow))
    }

    @Test fun severalWhenMoreThanOneFriendMatchesAndNoneWhenNobodyDoes() {
        // ₹1,500 is out on Rahul's 14 Nov loan and on Kiran's: by amount alone, several.
        val kiranLoan = loan(13, kiran, 150_000, 20, month = 10)
        val withKiran = openNow + open(kiranLoan, kiran)
        assertEquals(RepaidSuggestion.Several(listOf(rahul.id, kiran.id)), LendMath.suggest(credit(150_000), withKiran))
        // ₹1,000 from nobody named: nothing.
        assertEquals(RepaidSuggestion.None, LendMath.suggest(credit(100_000, name = "ACME LTD"), openNow))
        // Nothing open: nothing.
        assertEquals(RepaidSuggestion.None, LendMath.suggest(credit(150_000, name = "Rahul"), emptyList()))
    }

    @Test fun twoFriendsWithOneFirstNameAreSeveralUnlessTheAmountPicksOne() {
        val shahLoan = loan(14, rahulShah, 70_000, 15)
        val twoRahuls = openNow + open(shahLoan, rahulShah)
        assertEquals(
            RepaidSuggestion.Several(listOf(rahul.id, rahulShah.id)),
            LendMath.suggest(credit(10_000, name = "Rahul"), twoRahuls),
        )
        assertEquals(
            RepaidSuggestion.One(rahulShah.id, shahLoan.id, MatchReason.SAME_NAME),
            LendMath.suggest(credit(70_000, name = "Rahul"), twoRahuls),
        )
    }

    @Test fun thePickerMatchesTheFirstNameOfThePayeeAndTypedKeysIgnoreCase() {
        assertTrue(LendMath.payeeNames("Priya", "PRIYA NAIR", null))
        assertTrue(LendMath.payeeNames("Priya Nair", null, "priya.nair@okaxis"))
        assertFalse(LendMath.payeeNames("Rahul Kumar", "Suresh Kumar", null))
        assertFalse(LendMath.payeeNames("Priya", null, null))
        assertEquals("name:kiran", LendMath.personKeyOfTyped("  Kiran "))
        assertEquals("name:kiran", LendMath.personKeyOfTyped("KIRAN"))
        assertEquals("Sneha", LendMath.cleanName("  Sneha "))
        assertNull(LendMath.cleanName("   "))
        assertNull(LendMath.cleanName("x".repeat(41)))
        assertEquals("x".repeat(40), LendMath.cleanName("x".repeat(40)))
        assertNull(LendMath.cleanNote("  "))
    }
}
