package com.expenses.app.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.Person
import com.expenses.app.groups.match.OwedTransfer
import com.expenses.app.groups.match.OwingFriend
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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

    // ---- 1.0.0: money borrowed (build/keep/v1.0.0/spec-E.md b3 to b14) and loans per currency (spec-G.md b10) ----

    private suspend fun borrowedByHand(amount: Long, name: String = "Sneha Rao", on: LocalDate = day(2), currency: String = Expense.INR): Long =
        loans.addLoan(PersonChoice.Typed(name), amount, on, null, LoanDirection.BORROWED, currency)!!

    @Test fun moneyInMarkedAsBorrowedIsALoanOfItsOwnAndTheMoneyInIsNotTouched() = runTest {
        val id = credit(300_000, payee = "SNEHA RAO")
        val before = expenses.get(id)!!
        assertNull(loans.borrowRefusalFor(id))
        val loanId = loans.borrowPayment(id, PersonChoice.Typed("Sneha Rao"), "  rent  ")!!

        assertEquals(before, expenses.get(id))
        val loan = dao.loan(loanId)!!
        assertEquals(LoanDirection.BORROWED, loan.direction)
        assertEquals(300_000L, loan.amountMinor)
        assertEquals(day(16), loan.lentOn)
        assertEquals("rent", loan.note)
        assertEquals(ExpenseStatus.ADDED, loan.priorStatus)
        assertEquals(Expense.INR, loan.currency)
        // Not again, and never asked "paying you back?" nor offered as a friend's repayment.
        assertEquals(BorrowRefusal.ALREADY, loans.borrowRefusalFor(id))
        assertNull(loans.borrowPayment(id, PersonChoice.Typed("Sneha Rao"), null))
        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 300_000, day(1), null)
        assertEquals(RepaidSuggestion.None, loans.suggestionFor(id))
        assertNull(loans.repayFromCredit(id, loans.openLoans().single().loan.id))
        assertTrue(loans.observePaymentLabels().first()[id] is LendLabel.Borrowed)

        // "Not borrowed": the loan goes, the money in stays plain money in.
        assertTrue(loans.deleteLoan(loanId))
        assertEquals(before, expenses.get(id))
        assertNull(loans.borrowRefusalFor(id))
    }

    @Test fun moneyInThatIsALentRepaymentARefundOrDeletedCannotBeBorrowed() = runTest {
        val rahulLoan = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 200_000, day(1), null)!!
        val repayment = credit(200_000)
        loans.repayFromCredit(repayment, rahulLoan)
        assertEquals(BorrowRefusal.REPAYMENT, loans.borrowRefusalFor(repayment))
        val refund = credit(5_000, paidWith = PaidWith.CARD)
        assertEquals(BorrowRefusal.REFUND, loans.borrowRefusalFor(refund))
        val deleted = credit(5_000)
        expenses.ignore(deleted)
        assertEquals(BorrowRefusal.DELETED, loans.borrowRefusalFor(deleted))
        assertEquals(BorrowRefusal.GONE, loans.borrowRefusalFor(9_999))
        assertNull(loans.borrowPayment(refund, PersonChoice.Typed("Sneha"), null))
    }

    @Test fun payingBackPlacesTheMoneyOldestFirstAndNotARepaymentPutsItAllBack() = runTest {
        val first = borrowedByHand(100_000, on = day(1))
        val second = borrowedByHand(200_000, on = day(5))
        val id = debit(250_000, status = ExpenseStatus.ADDED, payee = "Sneha Rao")

        assertEquals(PayBackSuggestion.One(dao.loan(first)!!.personId, first, MatchReason.SAME_NAME), loans.payBackSuggestionFor(id))
        val done = loans.repayFromDebit(id, second, extra = null) as PayBackResult.Done
        assertEquals(listOf(AllocationPart(second, 200_000), AllocationPart(first, 50_000)), done.parts)
        assertNull(done.extraLoanId)
        assertEquals(ExpenseStatus.GAVE_BACK, status(id))
        assertTrue(dao.repaymentsOfCredit(id).all { it.priorStatus == ExpenseStatus.ADDED && it.paidOn == day(16) })
        val summary = loans.observeLendSummary().first()
        assertEquals(50_000L, summary.borrowed.stillOutMinor)
        assertEquals(300_000L, summary.borrowed.lentInAllMinor)
        assertEquals(250_000L, summary.borrowed.gotBackMinor)
        // The lent side never sees a borrowed loan.
        assertTrue(summary.lent.nothingLent)
        assertEquals(LentSummary.Empty, loans.observeSummary().first())
        val repaid = loans.observeDebitRepayment(id).first()!!
        assertEquals(250_000L, repaid.placedMinor)
        assertEquals(50_000L, repaid.personOutMinor)
        assertTrue(loans.observePaymentLabels().first()[id] is LendLabel.GaveBack)
        assertEquals(PayBackRefusal.ALREADY, loans.payBackRefusalFor(id))

        assertTrue(loans.unmarkDebit(id))
        assertEquals(ExpenseStatus.ADDED, status(id))
        assertTrue(dao.repaymentsOfCredit(id).isEmpty())
        assertEquals(300_000L, loans.observeLendSummary().first().borrowed.stillOutMinor)
        assertNull(loans.observeDebitRepayment(id).first())
        assertFalse(loans.unmarkDebit(id))
    }

    @Test fun payingBackMoreThanIsOwedAsksWhatTheRestWasAndCanLendIt() = runTest {
        val loanId = borrowedByHand(100_000)
        val id = debit(150_000, payee = "Sneha Rao")

        assertEquals(PayBackResult.NeedsAnswer(50_000), loans.repayFromDebit(id, loanId, extra = null))
        assertEquals(ExpenseStatus.DETECTED, status(id))
        assertTrue(dao.repaymentsOfCredit(id).isEmpty())

        val done = loans.repayFromDebit(id, loanId, ExtraAnswer.LEND_IT) as PayBackResult.Done
        val extra = dao.loan(done.extraLoanId!!)!!
        assertEquals(LoanDirection.LENT, extra.direction)
        assertEquals(50_000L, extra.amountMinor)
        assertEquals(id, extra.fromDebitId)
        assertNull(extra.expenseId)
        assertNull(extra.priorStatus)
        assertEquals(dao.loan(loanId)!!.personId, extra.personId)
        assertEquals(50_000L, loans.observeSummary().first().stillOutMinor)
        assertEquals(extra.id, loans.observeDebitRepayment(id).first()!!.extraLoan!!.loan.id)

        // "Not a repayment" takes the lent rest away too, and the payment waits again.
        assertTrue(loans.unmarkDebit(id))
        assertNull(dao.loan(extra.id))
        assertEquals(ExpenseStatus.DETECTED, status(id))
        assertTrue(loans.observeSummary().first().nothingLent)

        val left = loans.repayFromDebit(id, loanId, ExtraAnswer.LEAVE_OUT) as PayBackResult.Done
        assertNull(left.extraLoanId)
        assertEquals(0L, loans.observeLendSummary().first().borrowed.stillOutMinor)
        // Deleting the lent rest alone keeps the payment paying back.
        val again = debit(80_000, payee = "Sneha Rao")
        borrowedByHand(20_000)
        val withRest = loans.repayFromDebit(again, loans.openLoans(LoanDirection.BORROWED).single().loan.id, ExtraAnswer.LEND_IT) as PayBackResult.Done
        assertTrue(loans.deleteLoan(withRest.extraLoanId!!))
        assertEquals(ExpenseStatus.GAVE_BACK, status(again))
    }

    @Test fun aPaymentCannotPayBackALoanThatIsClosedLentOrInAnotherCurrency() = runTest {
        val id = debit(10_000)
        assertEquals(PayBackResult.CannotMark(PayBackRefusal.NOTHING_OPEN), loans.repayFromDebit(id, 1, null))
        val lent = loans.addLoan(PersonChoice.Typed("Sneha Rao"), 10_000, day(1), null)!!
        assertEquals(PayBackResult.CannotMark(PayBackRefusal.NOTHING_OPEN), loans.repayFromDebit(id, lent, null))
        val dollars = borrowedByHand(10_000, currency = "USD")
        assertEquals(PayBackResult.CannotMark(PayBackRefusal.NOTHING_OPEN), loans.repayFromDebit(id, dollars, null))
        val rupees = borrowedByHand(10_000)
        assertEquals(PayBackResult.CannotMark(PayBackRefusal.LOAN_CLOSED), loans.repayFromDebit(id, dollars, null))
        assertEquals(PayBackResult.CannotMark(PayBackRefusal.LOAN_CLOSED), loans.repayFromDebit(id, lent, null))
        assertTrue(loans.repayFromDebit(id, rupees, null) is PayBackResult.Done)
    }

    @Test fun deletingABorrowedLoanOrRemovingAPaymentsPartTakesTheWholePaymentBack() = runTest {
        val a = borrowedByHand(100_000, on = day(1))
        val b = borrowedByHand(100_000, on = day(3))
        val id = debit(150_000, status = ExpenseStatus.IGNORED, payee = "Sneha Rao")
        loans.repayFromDebit(id, a, null)
        loans.addRepayment(b, 10_000, day(10))

        // Remove on one part of the payment: every part goes, on every loan; the by-hand repayment stays.
        val partOnB = dao.repaymentsOf(b).first { it.creditExpenseId == id }
        assertTrue(loans.removeRepayment(partOnB.id))
        assertEquals(ExpenseStatus.IGNORED, status(id))
        assertTrue(dao.repaymentsOfCredit(id).isEmpty())
        assertEquals(1, dao.repaymentsOf(b).size)

        loans.repayFromDebit(id, a, null)
        assertTrue(loans.deleteLoan(a))
        assertEquals(ExpenseStatus.IGNORED, status(id))
        assertTrue(dao.repaymentsOfCredit(id).isEmpty())
        assertEquals(listOf(10_000L), dao.repaymentsOf(b).map { it.amountMinor })
    }

    @Test fun aDeletedPaymentLeavesItsLoansAndForgetsItsLinks() = runTest {
        val loanId = borrowedByHand(100_000)
        val id = debit(150_000, payee = "Sneha Rao")
        val done = loans.repayFromDebit(id, loanId, ExtraAnswer.LEND_IT) as PayBackResult.Done
        expenses.delete(id)
        val part = dao.repaymentsOf(loanId).single()
        assertNull(part.creditExpenseId)
        assertNull(part.priorStatus)
        assertNull(dao.loan(done.extraLoanId!!)!!.fromDebitId)
        assertEquals(0L, loans.observeLendSummary().first().borrowed.stillOutMinor)
    }

    @Test fun theLentRestOfAPayingBackPaymentKeepsThePaymentsAmountAndDay() = runTest {
        // spec-E.md b10, E 149: ₹4,000 paid against ₹3,000 borrowed lends the ₹1,000 rest. Its friend and note can change;
        // its amount and day are the payment's, and it stays lent.
        val loanId = borrowedByHand(300_000)
        val id = debit(400_000, payee = "Sneha Rao")
        val extraId = (loans.repayFromDebit(id, loanId, ExtraAnswer.LEND_IT) as PayBackResult.Done).extraLoanId!!
        val before = dao.loan(extraId)!!
        val view = loans.observeLoan(extraId).first()!!.view
        assertTrue(view.fromPaidBack)
        assertTrue(view.byHand)

        assertTrue(loans.editLoan(extraId, PersonChoice.Existing(before.personId), 500_000, day(1), "The rest"))
        val edited = dao.loan(extraId)!!
        assertEquals(100_000L, edited.amountMinor)
        assertEquals(day(16), edited.lentOn)
        assertEquals("The rest", edited.note)
        assertFalse(loans.editLoan(extraId, PersonChoice.Existing(before.personId), null, null, null, LoanDirection.BORROWED))
        assertEquals(LoanDirection.LENT, dao.loan(extraId)!!.direction)

        // Once the payment is gone the loan is one by hand: its amount and day can change.
        expenses.delete(id)
        assertFalse(loans.observeLoan(extraId).first()!!.view.fromPaidBack)
        assertTrue(loans.editLoan(extraId, PersonChoice.Existing(before.personId), 500_000, day(1), "The rest"))
        assertEquals(500_000L, dao.loan(extraId)!!.amountMinor)
        assertEquals(day(1), dao.loan(extraId)!!.lentOn)
    }

    @Test fun eachSideAndEachCurrencyHasItsOwnPeopleTotalsAndPage() = runTest {
        val rahul = loans.addLoan(PersonChoice.Typed("Rahul"), 700_000, day(1), null)!!
        val personId = dao.loan(rahul)!!.personId
        loans.addLoan(PersonChoice.Existing(personId), 350_000, day(2), null, LoanDirection.BORROWED)
        loans.addLoan(PersonChoice.Existing(personId), 5_000, day(3), null, LoanDirection.LENT, "USD")

        assertEquals(700_000L, loans.observeSummary().first().stillOutMinor)
        assertEquals(5_000L, loans.observeSummary("USD").first().stillOutMinor)
        assertEquals(350_000L, loans.observeLendSummary().first().borrowed.stillOutMinor)
        assertEquals(listOf(700_000L), loans.observePeople().first().map { it.outMinor })
        assertEquals(listOf(350_000L), loans.observePeople(LoanDirection.BORROWED).first().map { it.outMinor })
        assertEquals(listOf(5_000L), loans.observePeople(LoanDirection.LENT, "USD").first().map { it.outMinor })
        // The lent page (and Remind) sums lent loans in the currency only (R5).
        assertEquals(700_000L, loans.observePerson(personId).first()!!.outMinor)
        val both = loans.observePersonDetail(personId).first()!!
        assertEquals(700_000L, both.lent!!.outMinor)
        assertEquals(350_000L, both.borrowed!!.outMinor)
        assertEquals(Overall.TheyOwe(350_000), both.overall)
        val dollars = loans.observePersonDetail(personId, "USD").first()!!
        assertNull(dollars.borrowed)
        assertNull(dollars.overall)
        assertNull(loans.observePersonDetail(personId, "EUR").first())
        assertEquals(1, loans.observeOpenLoans(LoanDirection.BORROWED).first().size)
        assertEquals(1, loans.observeOpenLoans(LoanDirection.LENT, "USD").first().size)
        assertTrue(loans.hasLoansWith(owing("name:rahul", "Rahul")))
        assertFalse(loans.hasLoansWith(owing("name:priya", "Priya")))
    }

    /** W14 review (BW14a-15): the friend's key changes when they join a group by its link; the loan keeps the old one. */
    @Test fun aFriendIsKnownByTheirKeysAndByTheFirstName() = runTest {
        loans.addLoan(PersonChoice.Known("+919000000002", "Raju"), 500_000, day(1), null, LoanDirection.BORROWED)!!
        loans.addLoan(PersonChoice.Typed("Dr. Priya Nair"), 500_000, day(1), null)!!

        // Raju joined under his own name: his phone number is still in the group.
        assertTrue(loans.hasLoansWith(owing("a-user", "Rahul Menon", phone = "+919000000002")))
        assertTrue(loans.hasLoansWith(owing("a-user", "PRIYA")))
        assertFalse(loans.hasLoansWith(owing("a-user", "Rahul Menon")))
        assertFalse(loans.hasLoansWith(owing("a-user", "Priyanka Nair")))

        // A person whose loans are all deleted has none.
        loans.observeOpenLoans(LoanDirection.BORROWED).first().forEach { loans.deleteLoan(it.loan.id) }
        assertFalse(loans.hasLoansWith(owing("a-user", "Raju", phone = "+919000000002")))
    }

    /** A friend with [key] and [name] who owes ₹1,200 in one group. */
    private fun owing(key: String, name: String, phone: String? = null) =
        OwingFriend(key, name, listOf(OwedTransfer("g", GroupKind.GROUP, "Flat 302", "me", "m", name, key, null, 120_000, phone)))

    @Test fun moneyInMatchesOnlyLentLoansOfItsOwnCurrency() = runTest {
        test.openCurrency.value = OpenCurrency("INR", setOf("INR", "USD"))
        val rupees = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, day(1), null)!!
        val dollars = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 5_000, day(2), null, LoanDirection.LENT, "USD")!!
        val inDollars = expenses.insert(expenses.get(credit(5_000))!!.copy(id = 0, currency = "USD", smsId = nextSms++))
        val inRupees = credit(5_000)

        assertEquals(RepaidSuggestion.One(dao.loan(dollars)!!.personId, dollars, MatchReason.SAME_NAME), loans.suggestionFor(inDollars))
        assertNull(loans.repayFromCredit(inRupees, dollars))
        val placed = loans.repayFromCredit(inRupees, rupees)!!
        assertEquals(listOf(AllocationPart(rupees, 5_000)), placed.parts)
        assertEquals(5_000L, loans.observeSummary("USD").first().stillOutMinor)
    }

    @Test fun thePickerListsEachSideFirstAndMatchesTheNameOnMoneyIn() = runTest {
        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 100_000, day(1), null)
        loans.addLoan(PersonChoice.Typed("Sneha Rao"), 50_000, day(2), null, LoanDirection.BORROWED)
        test.knownPeople.value = listOf(Person("u-arjun", "Arjun Das", "u-arjun", null))

        val lent = loans.pickerPeople(null, null)
        assertEquals(listOf("Rahul Menon", "Sneha Rao", "Arjun Das"), lent.map { it.name })
        assertEquals(listOf(PickerSource.LENT_BEFORE, PickerSource.BORROWED_BEFORE, PickerSource.GROUP), lent.map { it.source })
        assertEquals(listOf(100_000L, 50_000L, 0L), lent.map { it.outMinor })

        val borrowed = loans.pickerPeople(null, null, LoanDirection.BORROWED)
        assertEquals(listOf("Sneha Rao", "Rahul Menon", "Arjun Das"), borrowed.map { it.name })
        assertTrue(borrowed.none { it.matchesPayment })
        val named = loans.pickerPeople("MR. ARJUN DAS", null, LoanDirection.BORROWED)
        assertEquals("Arjun Das", named.first().name)
        assertTrue(named.first().matchesPayment)
        assertEquals(1, named.count { it.matchesPayment })
    }

    @Test fun onlyALoanTypedByHandWithNoPaymentBehindItChangesSide() = runTest {
        val byHand = loans.addLoan(PersonChoice.Typed("Sneha"), 50_000, day(2), null)!!
        loans.addRepayment(byHand, 10_000, day(3))
        assertTrue(loans.canChangeSide(byHand))
        assertTrue(loans.editLoan(byHand, PersonChoice.Typed("Sneha"), null, null, null, LoanDirection.BORROWED))
        assertEquals(LoanDirection.BORROWED, dao.loan(byHand)!!.direction)
        assertEquals(1, dao.repaymentsOf(byHand).size)

        val id = debit(20_000, payee = "Sneha")
        loans.repayFromDebit(id, byHand, null)
        assertFalse(loans.canChangeSide(byHand))
        assertFalse(loans.editLoan(byHand, PersonChoice.Typed("Sneha"), null, null, null, LoanDirection.LENT))
        assertEquals(LoanDirection.BORROWED, dao.loan(byHand)!!.direction)
        // A change of name or note still saves.
        assertTrue(loans.editLoan(byHand, PersonChoice.Typed("Sneha"), null, null, "cash"))

        val fromPayment = loans.lendPayment(debit(30_000), PersonChoice.Typed("Priya"), null)!!
        assertFalse(loans.canChangeSide(fromPayment))
        assertFalse(loans.editLoan(fromPayment, PersonChoice.Typed("Priya"), null, null, null, LoanDirection.BORROWED))
    }

    @Test fun recentMoneyInOffersOnlyUnlinkedMoneyInThatCanBeBorrowed() = runTest {
        val fresh = credit(20_000, at = nov(14))
        val old = credit(20_000, at = nov(16).minusSeconds(31L * 86_400))
        val refund = credit(20_000, at = nov(15), paidWith = PaidWith.CARD)
        val borrowed = credit(20_000, at = nov(13))
        loans.borrowPayment(borrowed, PersonChoice.Typed("Sneha"), null)
        val repaid = credit(20_000, at = nov(12))
        loans.repayFromCredit(repaid, loans.addLoan(PersonChoice.Typed("Rahul"), 20_000, day(1), null)!!)

        assertEquals(listOf(fresh), loans.recentUnlinkedMoneyIn().map { it.expense.id })
        assertTrue(loans.recentUnlinkedMoneyIn(currency = "USD").isEmpty())
        assertTrue(old !in loans.recentUnlinkedMoneyIn().map { it.expense.id })
        assertTrue(refund !in loans.recentUnlinkedMoneyIn().map { it.expense.id })
    }

    // ---- 1.0.0 part I: income (build/keep/v1.0.0/spec-I.md b10) ----

    @Test fun cameIntoYourBankLeavesOutTypedIncomeSalaryAndInterest() = runTest {
        val fromMom = credit(20_000, at = nov(14), payee = "SUNITA SHARMA")
        val salary = credit(8_500_000, at = nov(13), payee = "BLUEPEAK SOFTWARE", paidWith = PaidWith.BANK_TRANSFER)
        val interest = credit(31_800, at = nov(12), payee = null, paidWith = PaidWith.BANK_TRANSFER)
        assertNotNull(expenses.countAsIncome(fromMom, Category.POCKET_MONEY, everyTime = false))
        assertNotNull(expenses.countAsIncome(salary, Category.SALARY, everyTime = false))
        assertNotNull(expenses.countAsIncome(interest, Category.INTEREST, everyTime = false))
        expenses.addManual(50_000, "Mom", Category.POCKET_MONEY, nov(15), direction = Direction.CREDIT)

        // Read money counted as pocket money may be borrowed; an employer, a bank and the person's own record may not.
        assertEquals(listOf(fromMom), loans.recentUnlinkedMoneyIn().map { it.expense.id })
    }

    @Test fun moneyInMarkedAsBorrowedLeavesIncomeAndCountsAgainWhenItIsNot() = runTest {
        val month = YearMonth.of(2026, 11)
        val fromMom = credit(300_000, at = nov(14), payee = "SUNITA SHARMA")
        assertNotNull(expenses.countAsIncome(fromMom, Category.POCKET_MONEY, everyTime = false))
        assertEquals(300_000L, expenses.observeMonthIncome(month).first())

        val loan = loans.borrowPayment(fromMom, PersonChoice.Typed("Sunita Sharma"), null)!!
        assertEquals(0L, expenses.observeMonthIncome(month).first())

        assertTrue(loans.deleteLoan(loan))
        assertEquals(300_000L, expenses.observeMonthIncome(month).first())
        assertEquals(Category.POCKET_MONEY, expenses.get(fromMom)!!.category)
    }
}
