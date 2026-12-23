package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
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

    // ---- 1.0.0: borrowing (build/keep/v1.0.0/spec-E.md b2 to b7) and the set-aside statuses (plan-1.0.md 1.4) ----

    @Test fun aPaymentPayingBackOrMovedCannotBeLentAndAnAddedCurrencyCan() {
        assertEquals(CannotLend.PAYING_BACK, LendMath.whyNotLend(payment(status = ExpenseStatus.GAVE_BACK)))
        assertEquals(CannotLend.MOVED, LendMath.whyNotLend(payment(status = ExpenseStatus.MOVED)))
        // Part G (R7): a currency the person added can be lent; one not added cannot.
        assertNull(LendMath.whyNotLend(payment(currency = "USD"), added = setOf(Expense.INR, "USD")))
        assertEquals(CannotLend.NOT_RUPEES, LendMath.whyNotLend(payment(currency = "AED"), added = setOf(Expense.INR, "USD")))
    }

    @Test fun whichMoneyInCanBeMarkedAsBorrowed() {
        val moneyIn = payment(status = ExpenseStatus.ADDED, direction = Direction.CREDIT).copy(paidWith = PaidWith.UPI)
        fun why(credit: Expense?, type: AccountType? = null, repayment: Boolean = false, borrowed: Boolean = false) =
            LendMath.whyNotBorrow(credit, type, repayment, borrowed)
        assertNull(why(moneyIn))
        assertEquals(BorrowRefusal.GONE, why(null))
        assertEquals(BorrowRefusal.NOT_MONEY_IN, why(payment(status = ExpenseStatus.ADDED)))
        assertEquals(BorrowRefusal.NOT_MONEY_IN, why(moneyIn.copy(source = ExpenseSource.GROUP)))
        assertEquals(BorrowRefusal.NOT_MONEY_IN, why(moneyIn.copy(amountMinor = 0)))
        assertEquals(BorrowRefusal.DELETED, why(moneyIn.copy(status = ExpenseStatus.IGNORED)))
        assertEquals(BorrowRefusal.REFUND, why(moneyIn, type = AccountType.CREDIT_CARD))
        assertEquals(BorrowRefusal.REFUND, why(moneyIn, type = AccountType.WALLET))
        assertEquals(BorrowRefusal.REFUND, why(moneyIn.copy(paidWith = PaidWith.CARD)))
        assertEquals(BorrowRefusal.REFUND, why(moneyIn.copy(paidWith = PaidWith.WALLET)))
        assertEquals(BorrowRefusal.CURRENCY, why(moneyIn.copy(currency = "USD")))
        assertNull(LendMath.whyNotBorrow(moneyIn.copy(currency = "USD"), null, false, false, added = setOf(Expense.INR, "USD")))
        assertEquals(BorrowRefusal.REPAYMENT, why(moneyIn, repayment = true))
        assertEquals(BorrowRefusal.ALREADY, why(moneyIn, borrowed = true))
    }

    @Test fun whichPaymentsCanPayBack() {
        fun why(debit: Expense?, open: Boolean = true) = LendMath.whyNotPayBack(debit, open)
        assertNull(why(payment(status = ExpenseStatus.DETECTED)))
        assertNull(why(payment(status = ExpenseStatus.ADDED)))
        assertNull(why(payment(status = ExpenseStatus.IGNORED)))
        assertEquals(PayBackRefusal.GONE, why(null))
        assertEquals(PayBackRefusal.NOT_A_PAYMENT, why(payment(direction = Direction.CREDIT)))
        assertEquals(PayBackRefusal.NOT_A_PAYMENT, why(payment(source = ExpenseSource.GROUP)))
        assertEquals(PayBackRefusal.SPLIT, why(payment(groupExpenseId = "g1")))
        assertEquals(PayBackRefusal.CARD_BILL, why(payment(category = Category.CARD_BILL)))
        assertEquals(PayBackRefusal.LENT, why(payment(status = ExpenseStatus.LENT)))
        assertEquals(PayBackRefusal.ALREADY, why(payment(status = ExpenseStatus.GAVE_BACK)))
        assertEquals(PayBackRefusal.MOVED, why(payment(status = ExpenseStatus.MOVED)))
        assertEquals(PayBackRefusal.CURRENCY, why(payment(currency = "USD")))
        assertEquals(PayBackRefusal.NOTHING_OPEN, why(payment(), open = false))
    }

    @Test fun theNameOnMoneyInIsCleanedAndNeverAFirmBankShopOrNumber() {
        assertEquals("Ankit Jain", LendMath.nameFromMoneyIn("MR. ANKIT JAIN", null))
        assertEquals("Sneha Rao", LendMath.nameFromMoneyIn("  SNEHA RAO ", null))
        assertEquals("Lakshmi Devi", LendMath.nameFromMoneyIn("SMT SHRI LAKSHMI DEVI", null))
        assertEquals("Rahul", LendMath.nameFromMoneyIn("Mr Mr Rahul", null))
        assertNull(LendMath.nameFromMoneyIn("M/s Kumar And Sons", null))
        assertNull(LendMath.nameFromMoneyIn("M/S. ANKIT", null))
        assertNull(LendMath.nameFromMoneyIn("rahul@okicici", null))
        assertNull(LendMath.nameFromMoneyIn("9876543210", null))
        assertNull(LendMath.nameFromMoneyIn("A", null))
        assertNull(LendMath.nameFromMoneyIn("x".repeat(41), null))
        assertNull(LendMath.nameFromMoneyIn("HDFC BANK", null))
        assertNull(LendMath.nameFromMoneyIn("CASHFREE PAYMENTS", null))
        assertNull(LendMath.nameFromMoneyIn("ORBIT LOGISTICS", null))
        assertNull(LendMath.nameFromMoneyIn("ACME TECHNOLOGIES", null))
        assertNull(LendMath.nameFromMoneyIn("Sharma General Store", null))
        assertNull(LendMath.nameFromMoneyIn("SWIGGY", null))
        assertNull(LendMath.nameFromMoneyIn(null, "sneha@okaxis"))
        assertNull(LendMath.nameFromMoneyIn("   ", null))
    }

    @Test fun moneyInMatchesSomeoneKnownByUpiIdNameOrAFirstNameNotContradicted() {
        val menon = Candidate(PersonChoice.Existing(1), "Rahul Menon", setOf("rahul.menon@okhdfc"))
        val sharma = Candidate(PersonChoice.Existing(2), "Rahul Sharma")
        val sneha = Candidate(PersonChoice.Known("u-sneha", "Sneha Rao"), "Sneha Rao")
        val all = listOf(menon, sharma, sneha)
        assertEquals(listOf(menon), LendMath.borrowMatches(credit(100_000, "RAHUL MENON"), all))
        // One word: both Rahuls, nobody contradicts it.
        assertEquals(listOf(menon, sharma), LendMath.borrowMatches(credit(100_000, "RAHUL"), all))
        // The UPI ID alone: Menon by his UPI ID; Sharma is contradicted by its words.
        assertEquals(listOf(menon), LendMath.borrowMatches(credit(100_000, vpa = "rahul.menon@okhdfc"), all))
        assertEquals(listOf(sneha), LendMath.borrowMatches(credit(100_000, "MS. SNEHA RAO"), all))
        assertEquals(listOf(sneha), LendMath.borrowMatches(credit(100_000, vpa = "sneha@okaxis"), all))
        assertTrue(LendMath.borrowMatches(credit(100_000, "PRIYA NAIR"), all).isEmpty())
        assertTrue(LendMath.borrowMatches(credit(100_000), all).isEmpty())
    }

    @Test fun aPaymentOutIsSuggestedAsPayingBackByNameOrAmountNeverToAShop() {
        val sneha = LendPerson(id = 5, name = "Sneha Rao", personKey = "u-sneha", createdAt = now)
        val arjun = LendPerson(id = 6, name = "Arjun", personKey = "name:arjun", createdAt = now)
        val fromSneha = loan(20, sneha, 300_000, 2).copy(direction = LoanDirection.BORROWED)
        val fromArjun = loan(21, arjun, 150_000, 4).copy(direction = LoanDirection.BORROWED)
        val borrowed = listOf(
            open(fromSneha, sneha, payee = "SNEHA RAO", vpa = "sneha.rao@okaxis"),
            open(fromArjun, arjun),
        )
        fun debit(amount: Long, name: String? = null, vpa: String? = null, paidWith: PaidWith = PaidWith.UPI) =
            LendMath.suggestPayBack(DebitFacts(amount, name, vpa, paidWith), borrowed)
        assertEquals(PayBackSuggestion.One(5, 20, MatchReason.SAME_NAME), debit(100_000, "Sneha Rao"))
        assertEquals(PayBackSuggestion.One(5, 20, MatchReason.SAME_NAME), debit(100_000, vpa = "sneha.rao@okaxis"))
        assertEquals(PayBackSuggestion.One(6, 21, MatchReason.SAME_AMOUNT), debit(150_000, "RAMESH K"))
        // Everything still to give back to a lender is an amount match too.
        assertEquals(PayBackSuggestion.One(5, 20, MatchReason.SAME_AMOUNT), debit(300_000, "RAMESH K"))
        // Never by amount to a shop or company, by its name or its UPI ID, nor by card.
        assertEquals(PayBackSuggestion.None, debit(150_000, "CASHFREE PAYMENTS"))
        assertEquals(PayBackSuggestion.None, debit(150_000, "SWIGGY"))
        assertEquals(PayBackSuggestion.None, debit(150_000, vpa = "paytmqr281005050101@paytm"))
        assertEquals(PayBackSuggestion.None, debit(150_000, "RAMESH K", paidWith = PaidWith.CARD))
        assertEquals(PayBackSuggestion.None, debit(99_000, "RAMESH K"))
        val twice = borrowed + open(loan(22, priya, 150_000, 5).copy(direction = LoanDirection.BORROWED), priya)
        assertEquals(PayBackSuggestion.Several(listOf(2, 6)), LendMath.suggestPayBack(DebitFacts(150_000, null, null, PaidWith.UPI), twice))
        assertEquals(PayBackSuggestion.None, LendMath.suggestPayBack(DebitFacts(150_000, "Sneha Rao", null, PaidWith.UPI), emptyList()))
    }

    /** E 105 (questions.md BS11-5, BW3-3): "From rahul22@okaxis" matches both Rahuls; digits part a UPI ID's words. */
    @Test fun aUpiIdsDigitsPartItsWordsSoE105MatchesBothRahuls() {
        val menon = Candidate(PersonChoice.Existing(1), "Rahul Menon")
        val shah = Candidate(PersonChoice.Existing(6), "Rahul Shah")
        val sneha = Candidate(PersonChoice.Existing(4), "Sneha Rao")
        val vikram = Candidate(PersonChoice.Existing(5), "Vikram")
        val all = listOf(menon, shah, sneha, vikram)

        assertEquals(listOf(menon, shah), LendMath.borrowMatches(credit(100_000, vpa = "rahul22@okaxis"), all))
        assertEquals(listOf(menon), LendMath.borrowMatches(credit(100_000, vpa = "rahul.menon22@okhdfc"), all))
        // A word still needs 2 letters: "b2b" gives none, and a number gives none.
        assertTrue(LendMath.borrowMatches(credit(100_000, vpa = "b2b@ybl"), all + Candidate(PersonChoice.Existing(7), "B")).isEmpty())
        assertTrue(LendMath.borrowMatches(credit(100_000, vpa = "9876543210@ybl"), all).isEmpty())
        // A UPI ID never becomes a person's name.
        assertNull(LendMath.nameFromMoneyIn(null, "rahul22@okaxis"))
        assertNull(LendMath.nameFromMoneyIn("rahul22@okaxis", "rahul22@okaxis"))
    }

    /** b7 with the words of E 105: paying "rahul22@okaxis" back is suggested for Rahul by name, never a shop. */
    @Test fun payingAUpiIdWithDigitsBackIsSuggestedByTheFirstName() {
        val sneha = LendPerson(id = 5, name = "Sneha Rao", personKey = "u-sneha", createdAt = now)
        val fromRahul = loan(23, rahul, 300_000, 2).copy(direction = LoanDirection.BORROWED)
        val fromSneha = loan(24, sneha, 150_000, 4).copy(direction = LoanDirection.BORROWED)
        val borrowed = listOf(open(fromRahul, rahul), open(fromSneha, sneha))
        fun debit(amount: Long, vpa: String) = LendMath.suggestPayBack(DebitFacts(amount, null, vpa, PaidWith.UPI), borrowed)

        assertEquals(PayBackSuggestion.One(1, 23, MatchReason.SAME_NAME), debit(50_000, "rahul22@okaxis"))
        assertEquals(PayBackSuggestion.None, debit(50_000, "b2b@ybl"))
        // The shop test of R4 is unchanged: a shop's UPI ID never matches by amount.
        assertEquals(PayBackSuggestion.None, debit(150_000, "paytmqr281005050101@paytm"))
    }

    /** 1.0.0 part I (spec-I.md b4): each reason money in cannot be counted as income, first match wins. */
    @Test fun whyMoneyInCannotBeCountedAsIncome() {
        val moneyIn = Expense(
            amountMinor = 1_200_000, direction = Direction.CREDIT, counterparty = "Lumen Design Studio LLP", category = Category.OTHER,
            occurredAt = now, source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.BANK_TRANSFER,
        )
        fun why(
            credit: Expense? = moneyIn,
            accountType: AccountType? = AccountType.BANK_ACCOUNT,
            isRepayment: Boolean = false,
            isBorrowed: Boolean = false,
            added: Set<String> = setOf("INR"),
        ) = LendMath.whyNotIncome(credit, accountType, isRepayment, isBorrowed, added)

        assertNull(why())
        assertNull(why(accountType = null))
        assertEquals(IncomeRefusal.GONE, why(credit = null))
        assertEquals(IncomeRefusal.NOT_MONEY_IN, why(moneyIn.copy(direction = Direction.DEBIT)))
        assertEquals(IncomeRefusal.NOT_MONEY_IN, why(moneyIn.copy(source = ExpenseSource.GROUP)))
        assertEquals(IncomeRefusal.NOT_MONEY_IN, why(moneyIn.copy(amountMinor = 0)))
        assertEquals(IncomeRefusal.NOT_MONEY_IN, why(moneyIn.copy(status = ExpenseStatus.DETECTED)))
        assertEquals(IncomeRefusal.DELETED, why(moneyIn.copy(status = ExpenseStatus.IGNORED)))
        // A refund, cashback or a card's payment received: into a card or a wallet, or paid by one.
        assertEquals(IncomeRefusal.REFUND, why(accountType = AccountType.CREDIT_CARD))
        assertEquals(IncomeRefusal.REFUND, why(accountType = AccountType.WALLET))
        assertEquals(IncomeRefusal.REFUND, why(moneyIn.copy(paidWith = PaidWith.CARD), accountType = null))
        assertEquals(IncomeRefusal.REFUND, why(moneyIn.copy(paidWith = PaidWith.WALLET), accountType = null))
        // Rupees always count as added; another currency only once the person added it.
        assertEquals(IncomeRefusal.CURRENCY, why(moneyIn.copy(currency = "USD")))
        assertNull(why(moneyIn.copy(currency = "USD"), added = setOf("INR", "USD")))
        assertNull(why(added = emptySet()))
        assertEquals(IncomeRefusal.REPAYMENT, why(isRepayment = true))
        assertEquals(IncomeRefusal.BORROWED, why(isBorrowed = true))
        assertEquals(IncomeRefusal.ALREADY, why(moneyIn.copy(category = Category.SALARY)))
        // A typed money in can be counted as any other.
        assertNull(why(moneyIn.copy(source = ExpenseSource.MANUAL), accountType = null))
    }

    @Test fun theOverallLineShowsOnlyWhileSomethingIsOutBothWays() {
        assertNull(LendMath.overall(350_000, 0))
        assertNull(LendMath.overall(0, 50_000))
        assertEquals(Overall.TheyOwe(350_000), LendMath.overall(700_000, 350_000))
        assertEquals(Overall.ToGiveBack(50_000), LendMath.overall(300_000, 350_000))
        assertEquals(Overall.Even, LendMath.overall(100_000, 100_000))
    }
}
