package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.data.Person
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Loans, repayments and people on the database (spec b3 to b9, b11). Today is Monday 16 Nov 2026 (TestClock). */
@RunWith(RobolectricTestRunner::class)
class LendRepositoryTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val loans = test.loans
    private val dao = test.db.lendDao()
    private var nextSms = 100L

    @After fun close() = test.close()

    private fun day(day: Int, month: Int = 11): LocalDate = LocalDate.of(2026, month, day)

    private suspend fun debit(
        amount: Long,
        at: Instant = nov(16, 9, 12),
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        payee: String? = "Priya Nair",
        vpa: String? = null,
        category: Category = Category.FOOD,
        note: String? = null,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = payee, counterpartyVpa = vpa, category = category,
            occurredAt = at, source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++, smsReceivedAt = at,
            smsSender = "VM-HDFCBK", originalMessage = "Rs debited", note = note,
        ),
    )

    private suspend fun credit(amount: Long, at: Instant = nov(16, 10), payee: String? = "RAHUL MENON", paidWith: PaidWith = PaidWith.UPI): Long =
        expenses.insert(
            Expense(
                amountMinor = amount, direction = Direction.CREDIT, counterparty = payee, category = Category.OTHER, occurredAt = at,
                source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = paidWith, smsId = nextSms++, smsReceivedAt = at,
                smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
            ),
        )

    private suspend fun status(id: Long) = expenses.get(id)!!.status

    @Test fun lendingAWaitingAddedOrIgnoredPaymentAndNotLentPutsEachBack() = runTest {
        for (before in listOf(ExpenseStatus.DETECTED, ExpenseStatus.ADDED, ExpenseStatus.IGNORED)) {
            val id = debit(250_000, status = before, note = "for her")
            val untouched = expenses.get(id)!!
            val loanId = loans.lendPayment(id, PersonChoice.Typed("Priya"), "  Bike  ")!!

            val lent = expenses.get(id)!!
            assertEquals(ExpenseStatus.LENT, lent.status)
            // Only the status changes: category, note, payee and SMS text stay.
            assertEquals(untouched.copy(status = ExpenseStatus.LENT), lent)
            val loan = dao.loan(loanId)!!
            assertEquals(250_000L, loan.amountMinor)
            assertEquals(day(16), loan.lentOn)
            assertEquals("Bike", loan.note)
            assertEquals(id, loan.expenseId)
            assertEquals(before, loan.priorStatus)

            assertTrue(loans.deleteLoan(loanId))
            assertEquals(untouched, expenses.get(id))
            assertNull(dao.loan(loanId))
            assertEquals(0, dao.people().size)
        }
    }

    @Test fun undoOnReviewRemovesTheLoanOfThePayment() = runTest {
        val id = debit(250_000)
        loans.lendPayment(id, PersonChoice.Typed("Priya"), null)
        assertTrue(loans.deleteLoanOfPayment(id))
        assertEquals(ExpenseStatus.DETECTED, status(id))
        assertFalse(loans.deleteLoanOfPayment(id))
    }

    @Test fun lendingTwiceOrWhatCannotBeLentIsRefusedAndWritesNothing() = runTest {
        val id = debit(250_000)
        assertNotNull(loans.lendPayment(id, PersonChoice.Typed("Priya"), null))
        assertNull(loans.lendPayment(id, PersonChoice.Typed("Rahul"), null))
        assertEquals(1, dao.loans().size)
        assertEquals(listOf("Priya"), dao.people().map { it.name })

        val cardBill = debit(1_000_000, category = Category.CARD_BILL)
        val money = credit(200_000)
        assertNull(loans.lendPayment(cardBill, PersonChoice.Typed("Kiran"), null))
        assertNull(loans.lendPayment(money, PersonChoice.Typed("Kiran"), null))
        assertNull(loans.lendPayment(9_999, PersonChoice.Typed("Kiran"), null))
        val split = debit(90_000, status = ExpenseStatus.ADDED)
        expenses.update(expenses.get(split)!!.copy(groupExpenseId = "g1", myShareMinor = 30_000))
        assertNull(loans.lendPayment(split, PersonChoice.Typed("Kiran"), null))
        // A blank name writes nothing either: the payment still waits.
        val other = debit(5_000)
        assertNull(loans.lendPayment(other, PersonChoice.Typed("  "), null))
        assertEquals(ExpenseStatus.DETECTED, status(other))
        assertEquals(ExpenseStatus.DETECTED, status(cardBill))
        assertEquals(listOf("Priya"), dao.people().map { it.name })
    }

    @Test fun aTypedNameUsedTwiceIsOnePersonAndAGroupFriendIsCopiedOnce() = runTest {
        val first = loans.addLoan(PersonChoice.Typed("Kiran"), 300_000, day(20, 10), null)!!
        val second = loans.addLoan(PersonChoice.Typed(" kiran "), 10_000, day(1), null)!!
        assertEquals(dao.loan(first)!!.personId, dao.loan(second)!!.personId)
        assertEquals("name:kiran", dao.people().single().personKey)
        assertEquals("Kiran", dao.people().single().name)

        val a = loans.addLoan(PersonChoice.Known("u-rahul", "Rahul Menon"), 150_000, day(14), null)!!
        val b = loans.addLoan(PersonChoice.Known("u-rahul", "Rahul Menon"), 50_000, day(15), null)!!
        assertEquals(dao.loan(a)!!.personId, dao.loan(b)!!.personId)
        assertEquals(listOf("name:kiran", "u-rahul"), dao.people().map { it.personKey })
        // A typed name equal to someone lent to before picks them, whatever their key.
        val c = loans.addLoan(PersonChoice.Typed("RAHUL MENON"), 1_000, day(15), null)!!
        assertEquals(dao.loan(a)!!.personId, dao.loan(c)!!.personId)
        assertEquals(2, dao.people().size)
    }

    @Test fun aPersonWithNoLoanLeftIsRemoved() = runTest {
        val one = loans.addLoan(PersonChoice.Typed("Kiran"), 300_000, day(20, 10), null)!!
        val two = loans.addLoan(PersonChoice.Typed("Kiran"), 100_000, day(21, 10), null)!!
        loans.deleteLoan(one)
        assertEquals(1, dao.people().size)
        loans.deleteLoan(two)
        assertEquals(0, dao.people().size)
        assertFalse(loans.deleteLoan(two))
    }

    @Test fun aLoanByHandNeedsAnAmountAboveZeroAndADayNotInTheFuture() = runTest {
        assertNull(loans.addLoan(PersonChoice.Typed("Kiran"), 0, day(16), null))
        assertNull(loans.addLoan(PersonChoice.Typed("Kiran"), LendMath.MAX_AMOUNT_MINOR + 1, day(16), null))
        assertNull(loans.addLoan(PersonChoice.Typed("Kiran"), 1_000, day(17), null))
        assertNull(loans.addLoan(PersonChoice.Existing(42), 1_000, day(16), null))
        assertEquals(0, dao.people().size)
        val id = loans.addLoan(PersonChoice.Typed("Kiran"), LendMath.MAX_AMOUNT_MINOR, day(16), "  ")!!
        val loan = dao.loan(id)!!
        assertNull(loan.note)
        assertNull(loan.expenseId)
        assertNull(loan.priorStatus)
        assertTrue(loans.observeLoan(id).first()!!.view.byHand)
    }

    @Test fun repaymentsByHandMarkAsRepaidAndRemove() = runTest {
        val id = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, day(12), "Bike repair")!!
        assertFalse(loans.addRepayment(id, 0, day(16)))
        assertFalse(loans.addRepayment(id, 500_001, day(16)))
        assertFalse(loans.addRepayment(id, 1_000, day(17)))
        assertTrue(loans.addRepayment(id, 200_000, day(16)))
        assertEquals(LoanStatus.PART_REPAID, loans.observeLoan(id).first()!!.view.status)
        // More than what is still out (₹3,000) is refused; exactly it is taken.
        assertFalse(loans.addRepayment(id, 300_001, day(16)))
        assertTrue(loans.addRepayment(id, 300_000, day(16)))
        val repaid = loans.observeLoan(id).first()!!
        assertEquals(LoanStatus.REPAID, repaid.view.status)
        assertEquals(day(16), repaid.view.repaidOn)
        assertFalse(loans.markRepaid(id))

        assertTrue(loans.removeRepayment(repaid.repayments.last().repayment.id))
        assertEquals(300_000L, loans.observeLoan(id).first()!!.view.outMinor)
        assertTrue(loans.markRepaid(id))
        val marked = loans.observeLoan(id).first()!!
        assertEquals(LoanStatus.REPAID, marked.view.status)
        assertEquals(300_000L, marked.repayments.last().repayment.amountMinor)
        assertEquals(day(16), marked.repayments.last().repayment.paidOn)
        assertNull(marked.repayments.last().repayment.creditExpenseId)
        assertFalse(loans.removeRepayment(9_999))
    }

    @Test fun repayFromCreditWritesOnePartPerLoanAndUnmarkCreditRemovesThem() = runTest {
        val bike = loans.lendPayment(debit(500_000, at = nov(12), payee = "Rahul Menon"), PersonChoice.Typed("Rahul"), "Bike repair")!!
        val concert = loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, day(14), "Concert tickets")!!
        val priya = loans.addLoan(PersonChoice.Typed("Priya"), 250_000, day(16), null)!!

        val money = credit(700_000)
        val before = expenses.get(money)!!
        val allocation = loans.repayFromCredit(money, bike)!!
        assertEquals(listOf(AllocationPart(bike, 500_000), AllocationPart(concert, 150_000)), allocation.parts)
        assertEquals(50_000L, allocation.leftoverMinor)
        assertEquals(listOf(money, money), dao.repaymentsOfCredit(money).map { it.creditExpenseId })
        assertEquals(listOf(day(16), day(16)), dao.repaymentsOfCredit(money).map { it.paidOn })
        assertEquals(250_000L, loans.observeLoan(priya).first()!!.view.outMinor)
        // The credit itself does not change, and it is a repayment only once.
        assertEquals(before, expenses.get(money))
        assertNull(loans.repayFromCredit(money, bike))
        assertNull(loans.repayFromCredit(money, priya))

        val label = loans.observePaymentLabels().first()[money] as LendLabel.PaidBack
        assertEquals(listOf(bike, concert), label.loanIds)
        assertEquals(650_000L, label.amountMinor)
        assertEquals("Rahul", label.shortName)

        assertTrue(loans.unmarkCredit(money))
        assertEquals(0, dao.repayments().size)
        assertFalse(loans.unmarkCredit(money))
        assertNull(loans.observePaymentLabels().first()[money])
        // A repaid loan, a debit, or nothing open: nothing to mark (B 37).
        assertNull(loans.repayFromCredit(debit(1_000), bike))
        loans.markRepaid(priya)
        assertNull(loans.repayFromCredit(credit(1_000), priya))
    }

    @Test fun aCreditsRepaymentListsItsLoansInTheOrderTheMoneyWasPlaced() = runTest {
        val bike = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, day(12), null)!!
        val concert = loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, day(14), null)!!
        loans.addLoan(PersonChoice.Typed("Rahul"), 100_000, day(15), null)
        val money = credit(600_000)
        assertNull(loans.observeCreditRepayment(money).first())

        // The loan of 14 Nov is chosen: it is filled first, then the oldest other (12 Nov).
        loans.repayFromCredit(money, concert)
        val repaid = loans.observeCreditRepayment(money).first()!!
        assertEquals(listOf(concert to 150_000L, bike to 450_000L), repaid.parts.map { it.view.loan.id to it.amountMinor })
        assertEquals(600_000L, repaid.placedMinor)
        assertFalse(repaid.allRepaid)
        assertEquals(150_000L, repaid.personOutMinor)
        assertEquals("Rahul", repaid.shortName)

        loans.unmarkCredit(money)
        assertNull(loans.observeCreditRepayment(money).first())
    }

    @Test fun removingOnePartOfACreditKeepsTheOthers() = runTest {
        val bike = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, day(12), null)!!
        val concert = loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, day(14), null)!!
        val money = credit(600_000)
        loans.repayFromCredit(money, bike)
        val part = dao.repaymentsOfCredit(money).first { it.loanId == concert }
        loans.removeRepayment(part.id)
        assertEquals(listOf(bike), dao.repaymentsOfCredit(money).map { it.loanId })
        assertEquals(LoanStatus.NOT_REPAID, loans.observeLoan(concert).first()!!.view.status)
    }

    @Test fun editingALoanFromAPaymentKeepsItsAmountAndDayAndMovesThePerson() = runTest {
        val payment = debit(500_000, at = nov(12), payee = "Rahul Menon")
        val id = loans.lendPayment(payment, PersonChoice.Typed("Rahul"), "Bike")!!
        assertTrue(loans.editLoan(id, PersonChoice.Typed("Priya"), 1, day(1), "Bike repair"))
        val edited = dao.loan(id)!!
        assertEquals(500_000L, edited.amountMinor)
        assertEquals(day(12), edited.lentOn)
        assertEquals("Bike repair", edited.note)
        // Rahul had no other loan, so he is gone; the payment stays lent.
        assertEquals(listOf("Priya"), dao.people().map { it.name })
        assertEquals(ExpenseStatus.LENT, status(payment))
        assertFalse(loans.editLoan(9_999, PersonChoice.Typed("Priya"), null, null, null))
    }

    @Test fun editingALoanByHandCannotGoBelowWhatIsBackOrIntoTheFuture() = runTest {
        val id = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, day(12), null)!!
        val money = credit(200_000)
        loans.repayFromCredit(money, id)
        assertFalse(loans.editLoan(id, PersonChoice.Typed("Rahul"), 199_999, null, null))
        assertFalse(loans.editLoan(id, PersonChoice.Typed("Rahul"), null, day(17), null))
        assertFalse(loans.editLoan(id, PersonChoice.Typed(""), 300_000, null, null))
        assertTrue(loans.editLoan(id, PersonChoice.Typed("Rahul"), 200_000, day(10), "Trip"))
        val loan = loans.observeLoan(id).first()!!
        assertEquals(200_000L, loan.loan.amountMinor)
        assertEquals(day(10), loan.loan.lentOn)
        assertEquals(LoanStatus.REPAID, loan.view.status)
        // Moving it to Priya moves its repayment too.
        assertTrue(loans.editLoan(id, PersonChoice.Typed("Priya"), null, null, "Trip"))
        val moved = loans.observeLoan(id).first()!!
        assertEquals("Priya", moved.person.name)
        assertEquals(200_000L, moved.view.backMinor)
        assertEquals(listOf("Priya"), dao.people().map { it.name })
    }

    @Test fun notLentRemovesTheRepaymentsAndFreesTheirMoneyIn() = runTest {
        val payment = debit(500_000, at = nov(12), status = ExpenseStatus.ADDED, payee = "Rahul Menon")
        val id = loans.lendPayment(payment, PersonChoice.Typed("Rahul"), null)!!
        val money = credit(200_000)
        loans.repayFromCredit(money, id)
        assertTrue(loans.deleteLoan(id))
        assertEquals(ExpenseStatus.ADDED, status(payment))
        assertEquals(0, dao.repayments().size)
        assertTrue(loans.observePaymentLabels().first().isEmpty())
        // The money in is plain money in again and may be marked for another loan.
        val other = loans.addLoan(PersonChoice.Typed("Rahul"), 300_000, day(14), null)!!
        assertNotNull(loans.repayFromCredit(money, other))
    }

    @Test fun notLentFreesTheWholeMoneyInEvenThePartThatPaidAnotherLoan() = runTest {
        // Rahul: ₹5,000 from a payment (12 Nov) and ₹1,500 by hand (14 Nov); ₹6,000 came in for the first (b5).
        val payment = debit(500_000, at = nov(12), payee = "Rahul Menon")
        val bike = loans.lendPayment(payment, PersonChoice.Typed("Rahul"), "Bike repair")!!
        val concert = loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, day(14), "Concert tickets")!!
        val money = credit(600_000)
        assertEquals(listOf(AllocationPart(bike, 500_000), AllocationPart(concert, 100_000)), loans.repayFromCredit(money, bike)!!.parts)

        assertTrue(loans.deleteLoan(bike))

        // The money in is plain money in again (b4): no part of it stays on the other loan.
        assertTrue(dao.repaymentsOf(concert).isEmpty())
        assertTrue(dao.repaymentsOfCredit(money).isEmpty())
        assertEquals(150_000L, loans.observeLoan(concert).first()!!.view.outMinor)
        assertNull(loans.observePaymentLabels().first()[money])
        // So it can be marked again: the loan left takes ₹1,500 and ₹4,500 stays plain money in.
        val again = loans.repayFromCredit(money, concert)!!
        assertEquals(listOf(AllocationPart(concert, 150_000)), again.parts)
        assertEquals(450_000L, again.leftoverMinor)
    }

    @Test fun aLoanFromAPaymentPrintedForTomorrowCanStillChangeItsFriendAndNote() = runTest {
        // An SMS may print tomorrow's date (FamilyLinker allows it); the loan keeps the payment's day.
        val payment = debit(250_000, at = nov(17, 9, 0), payee = "Priya Nair")
        val id = loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)!!
        assertEquals(day(17), dao.loan(id)!!.lentOn)

        assertTrue(loans.editLoan(id, PersonChoice.Typed("Kiran"), null, null, "Train tickets"))

        val edited = dao.loan(id)!!
        assertEquals("Kiran", dao.person(edited.personId)!!.name)
        assertEquals("Train tickets", edited.note)
        assertEquals(day(17), edited.lentOn)
        assertEquals(250_000L, edited.amountMinor)
    }

    @Test fun deletedPaymentsLeaveTheirLoansAndRepaymentsWithoutThem() = runTest {
        val payment = debit(500_000, at = nov(12), payee = "Rahul Menon")
        val id = loans.lendPayment(payment, PersonChoice.Typed("Rahul"), null)!!
        val money = credit(200_000)
        loans.repayFromCredit(money, id)

        // A tracking start moved later (b11): both SMS rows go.
        expenses.deleteSmsBefore(nov(17))
        assertNull(expenses.get(payment))
        val loan = dao.loan(id)!!
        assertNull(loan.expenseId)
        assertEquals(ExpenseStatus.DETECTED, loan.priorStatus)
        assertNull(dao.repayments().single().creditExpenseId)
        val detail = loans.observeLoan(id).first()!!
        assertTrue(detail.view.paymentGone)
        assertFalse(detail.view.byHand)
        assertEquals(300_000L, detail.view.outMinor)
        assertFalse(detail.repayments.single().fromCredit)
        assertTrue(loans.observePaymentLabels().first().isEmpty())
        // Deleting it then touches no payment.
        assertTrue(loans.deleteLoan(id))
    }

    @Test fun deletingOneLentPaymentKeepsItsLoan() = runTest {
        val payment = debit(250_000)
        val id = loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)!!
        expenses.delete(payment)
        assertNull(dao.loan(id)!!.expenseId)
        assertEquals(250_000L, loans.observeSummary().first().stillOutMinor)
    }

    /** The sample data of the spec, as Part C shows it. */
    private suspend fun sample(): Map<String, Long> {
        val kiran = loans.addLoan(PersonChoice.Typed("Kiran"), 300_000, day(20, 10), null)!!
        loans.addRepayment(kiran, 300_000, day(1))
        test.knownPeople.value = listOf(
            Person("u-rahul", "Rahul Menon", "u-rahul", null),
            Person("u-priya", "Priya Nair", "u-priya", null),
            Person("u-sneha", "Sneha Rao", "u-sneha", null),
        )
        val bike = loans.lendPayment(
            debit(500_000, at = nov(12), payee = "Rahul Menon"),
            PersonChoice.Known("u-rahul", "Rahul Menon"),
            "Bike repair",
        )!!
        loans.repayFromCredit(credit(200_000), bike)
        val concert = loans.addLoan(PersonChoice.Existing(dao.personByKey("u-rahul")!!.id), 150_000, day(14), "Concert tickets")!!
        val priyaPayment = debit(250_000)
        val priya = loans.lendPayment(priyaPayment, PersonChoice.Known("u-priya", "Priya Nair"), null)!!
        return mapOf("kiran" to kiran, "bike" to bike, "concert" to concert, "priya" to priya, "priyaPayment" to priyaPayment)
    }

    @Test fun theLentTotalsPeopleAndPagesOfTheSample() = runTest {
        val ids = sample()
        val summary = loans.observeSummary().first()
        assertEquals(700_000L, summary.stillOutMinor)
        assertEquals(1_200_000L, summary.lentInAllMinor)
        assertEquals(500_000L, summary.gotBackMinor)
        assertEquals(summary.lentInAllMinor, summary.gotBackMinor + summary.stillOutMinor)
        assertEquals(2, summary.openPeople)
        assertEquals(3, summary.people)
        assertEquals(4, summary.loans)
        assertNull(summary.onlyOpenName)

        val people = loans.observePeople().first()
        assertEquals(listOf("Rahul", "Priya", "Kiran"), people.map { it.shortName })
        assertEquals(listOf(450_000L, 250_000L, 0L), people.map { it.outMinor })
        assertEquals(listOf(650_000L, 250_000L, 300_000L), people.map { it.lentMinor })
        assertEquals(listOf(2, 1, 1), people.map { it.loanCount })
        assertEquals(listOf(null, null, day(1)), people.map { it.repaidOn })

        val rahul = loans.observePerson(people.first().person.id).first()!!
        assertEquals(listOf("Concert tickets", "Bike repair"), rahul.loans.map { it.loan.note })
        assertEquals(listOf(LoanStatus.NOT_REPAID, LoanStatus.PART_REPAID), rahul.loans.map { it.status })
        assertEquals(listOf(150_000L, 300_000L), rahul.loans.map { it.outMinor })
        assertEquals(200_000L, rahul.backMinor)
        assertNull(rahul.loans.first().payment)
        assertEquals("Rahul Menon", rahul.loans.last().payment!!.expense.counterparty)

        val bike = loans.observeLoan(ids.getValue("bike")).first()!!
        assertEquals("Rahul Menon", bike.person.name)
        assertEquals("Rahul", bike.shortName)
        assertTrue(bike.repayments.single().fromCredit)
        assertEquals(200_000L, bike.repayments.single().repayment.amountMinor)

        val open = loans.observeOpenLoans().first()
        assertEquals(listOf(ids["bike"], ids["concert"], ids["priya"]), open.map { it.loan.id })
        assertEquals("Rahul Menon", open.first().payee)

        val label = loans.observePaymentLabels().first()[ids.getValue("priyaPayment")] as LendLabel.Lent
        assertEquals("Priya", label.shortName)
        assertEquals(LoanStatus.NOT_REPAID, label.status)
        assertEquals(250_000L, label.outMinor)

        // Rahul pays everything back: one person still owes.
        loans.markRepaid(ids.getValue("bike"))
        loans.markRepaid(ids.getValue("concert"))
        assertEquals("Priya", loans.observeSummary().first().onlyOpenName)
        assertNull(loans.observePerson(9_999).first())
        assertNull(loans.observeLoan(9_999).first())
    }

    @Test fun thePickerListsTheMatchingPersonFirstThenLentBeforeThenGroupFriends() = runTest {
        sample()
        // A payment to "PRIYA NAIR": Priya first, then Rahul (latest loan 14 Nov), Kiran, then Sneha from the groups.
        val rows = loans.pickerPeople("PRIYA NAIR", null)
        assertEquals(listOf("Priya", "Rahul", "Kiran", "Sneha"), rows.map { it.shortName })
        assertEquals(listOf(true, false, false, false), rows.map { it.matchesPayment })
        assertEquals(
            listOf(PickerSource.LENT_BEFORE, PickerSource.LENT_BEFORE, PickerSource.LENT_BEFORE, PickerSource.GROUP),
            rows.map { it.source },
        )
        assertEquals(listOf(250_000L, 450_000L, 0L, 0L), rows.map { it.outMinor })
        assertEquals(PersonChoice.Known("u-sneha", "Sneha Rao"), rows.last().choice)
        // Add a loan: no payee, nobody marked.
        assertTrue(loans.pickerPeople(null, null).none { it.matchesPayment })
        // A group friend never lent to who the payee names comes first too.
        assertEquals("Sneha", loans.pickerPeople("SNEHA RAO", "sneha@okaxis").first().shortName)
    }

    @Test fun suggestionsForMoneyInAndTheGroupMatchersStepAside() = runTest {
        val ids = sample()
        val rahulId = dao.personByKey("u-rahul")!!.id
        val fromRahul = credit(100_000, payee = "RAHUL MENON")
        assertEquals(RepaidSuggestion.One(rahulId, ids.getValue("bike"), MatchReason.SAME_NAME), loans.suggestionFor(fromRahul))
        assertTrue(loans.mayMatch(expenses.get(fromRahul)!!))
        // Money in already marked, a card refund of Priya's amount, a debit: nothing.
        val marked = credit(10_000)
        loans.repayFromCredit(marked, ids.getValue("bike"))
        assertEquals(RepaidSuggestion.None, loans.suggestionFor(marked))
        val refund = credit(250_000, payee = "AMAZON", paidWith = PaidWith.CARD)
        assertEquals(RepaidSuggestion.None, loans.suggestionFor(refund))
        assertFalse(loans.mayMatch(expenses.get(ids.getValue("priyaPayment"))!!))
        assertEquals(RepaidSuggestion.None, loans.suggestionFor(9_999))
    }

    @Test fun thePointsCleanUpNeverSeesMoneyInThatIsARepayment() = runTest {
        val loan = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, day(12), null)!!
        val money = credit(200_000)
        val plain = credit(100_000)
        loans.repayFromCredit(money, loan)
        assertEquals(listOf(plain), test.db.expenseDao().untouchedSmsMoneyIn().map { it.id })
    }
}
