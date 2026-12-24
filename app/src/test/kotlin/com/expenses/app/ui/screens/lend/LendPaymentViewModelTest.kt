package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.data.Person
import com.expenses.app.lend.CannotLend
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Lent to a friend (design/spec/screens/02-everyday 254, 256 to 260; spec b3, b9) on the database: who is listed and in
 * what order, who is chosen first, typing, nobody chosen, and a payment that cannot be lent (any more). Today is 16 Nov
 * 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LendPaymentViewModelTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val loans = test.loans
    private val viewModels = ClearedViewModels()
    private var nextSms = 500L

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun debit(
        amount: Long = 250_000,
        payee: String? = "Priya Nair",
        category: Category = Category.OTHER,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = payee, category = category, occurredAt = nov(16, 9, 12),
            source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++, smsReceivedAt = nov(16, 9, 12),
            smsSender = "VM-HDFCBK", originalMessage = "Rs debited",
        ),
    )

    /** Rahul owes ₹6,500 (two loans by hand) and Kiran paid back everything, as the design's sample has it. */
    private suspend fun rahulAndKiran() {
        val kiran = loans.addLoan(PersonChoice.Typed("Kiran"), 300_000, LocalDate.of(2026, 10, 20), null)!!
        loans.markRepaid(kiran)
        loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, LocalDate.of(2026, 11, 12), "Bike repair")
        loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, LocalDate.of(2026, 11, 14), "Concert tickets")
    }

    private fun TestScope.open(expenseId: Long, saved: SavedStateHandle = SavedStateHandle(), personId: Long? = null): LendPaymentViewModel {
        val vm = viewModels.keep { LendPaymentViewModel(expenseId, expenses, loans, test.clock, saved, personId = personId) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LendPaymentViewModel.form(check: (LendPaymentUiState.Form) -> Boolean = { true }): LendPaymentUiState.Form =
        state.first { it is LendPaymentUiState.Form && check(it) } as LendPaymentUiState.Form

    @Test fun thePersonThePaymentNamesComesFirstAndChosenThenPeopleLentToThenGroupFriends() = runTest {
        rahulAndKiran()
        test.knownPeople.value = listOf(
            Person(key = "u-priya", name = "Priya Nair", userId = "u-priya", phone = null),
            Person(key = "u-anil", name = "Anil Rao", userId = "u-anil", phone = null),
        )
        val form = open(debit()).form()

        assertEquals(listOf("Priya", "Rahul", "Kiran", "Anil"), form.picker.rows.map { it.name })
        assertEquals(
            listOf(PickerLine.MatchesPayment, PickerLine.StillOut(650_000), PickerLine.PaidBack, PickerLine.FromGroups),
            form.picker.rows.map { it.line },
        )
        assertEquals(listOf(true, false, false, false), form.picker.rows.map { it.chosen })
        assertEquals("Priya Nair", form.header.payee)
        assertEquals(250_000L, form.header.amountMinor)
        assertFalse(form.header.typed)
        assertFalse(form.picker.nobodyYet)
    }

    /**
     * Sneha Iyer owes ₹2,000 (lent 1 Nov) and Sneha Rao lent the person ₹3,000 (2 Nov); returns Sneha Rao's id.
     * People lent to are listed before people only borrowed from, and 0.4.0's rule compares first names only.
     */
    private suspend fun twoSnehas(): Long {
        loans.addLoan(PersonChoice.Typed("Sneha Iyer"), 200_000, LocalDate.of(2026, 11, 1), null)
        val rao = loans.addLoan(PersonChoice.Typed("Sneha Rao"), 300_000, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!
        return loans.observeLoan(rao).first()!!.person.id
    }

    /**
     * W4 review (BW4-6; E 115): "Lent to Sneha" on Lent or paid back, for a payment to "SNEHA RAO", opens Lent to a
     * friend with Sneha Rao chosen, not the first Sneha in the list.
     */
    @Test fun theFriendLentOrPaidBackNamedIsChosen() = runTest {
        val rao = twoSnehas()
        val payment = debit(300_000, payee = "SNEHA RAO")

        // Without one: 0.4.0's first match, Sneha Iyer (lent to, so listed first).
        assertEquals("Sneha Iyer", open(payment).form().picker.rows.single { it.chosen }.name)
        // Named: Sneha Rao, and "Mark as lent" lends to her.
        val vm = open(payment, personId = rao)
        assertEquals("Sneha Rao", vm.form().picker.rows.single { it.chosen }.name)
        vm.onEvent(LendPaymentEvent.Mark)
        val loanId = (vm.state.first { it is LendPaymentUiState.Lent } as LendPaymentUiState.Lent).loanId
        assertEquals(rao, loans.observeLoan(loanId).first()!!.person.id)
    }

    /** W4 review (BW4-6): matched by amount or by a UPI ID that names nobody, the friend is still chosen. */
    @Test fun theFriendNamedIsChosenWhenThePaymentNamesNobody() = runTest {
        val rao = twoSnehas()
        val payment = debit(300_000, payee = "9876543210@ybl")

        assertTrue(open(payment).form().picker.rows.none { it.chosen })
        assertEquals("Sneha Rao", open(payment, personId = rao).form().picker.rows.single { it.chosen }.name)
    }

    @Test fun markAsLentWritesTheLoanAndMovesOn() = runTest {
        rahulAndKiran()
        val payment = debit()
        val vm = open(payment)
        vm.form { it.picker.rows.isNotEmpty() }
        vm.onEvent(LendPaymentEvent.PersonPicked(vm.form().picker.rows.first { it.name == "Rahul" }.key))
        vm.onEvent(LendPaymentEvent.NoteChanged("For the trip"))
        vm.onEvent(LendPaymentEvent.Mark)

        val lent = vm.state.first { it is LendPaymentUiState.Lent } as LendPaymentUiState.Lent
        val loan = loans.observeLoan(lent.loanId).first()!!
        assertEquals("Rahul", loan.person.name)
        assertEquals("For the trip", loan.loan.note)
        assertEquals(payment, loan.loan.expenseId)
        assertEquals(ExpenseStatus.LENT, expenses.get(payment)!!.status)
    }

    @Test fun aTypedNameNobodyHasIsANewPersonChosenAtOnce() = runTest {
        rahulAndKiran()
        val vm = open(debit(payee = "Swiggy"))
        vm.form()
        vm.onEvent(LendPaymentEvent.QueryChanged("Sneha"))

        val form = vm.form { it.picker.query == "Sneha" }
        assertEquals("Sneha", form.picker.newName)
        assertTrue(form.picker.newChosen)
        assertTrue(form.picker.rows.isEmpty())
        vm.onEvent(LendPaymentEvent.Mark)
        val lent = vm.state.first { it is LendPaymentUiState.Lent } as LendPaymentUiState.Lent
        assertEquals("Sneha", loans.observeLoan(lent.loanId).first()!!.person.name)
    }

    @Test fun typingFiltersAndANameEqualToAListedOnePicksThatPerson() = runTest {
        rahulAndKiran()
        val vm = open(debit(payee = "Swiggy"))
        vm.form()
        vm.onEvent(LendPaymentEvent.QueryChanged("ra"))
        var form = vm.form { it.picker.query == "ra" }
        assertEquals(listOf("Rahul", "Kiran"), form.picker.rows.map { it.name })
        assertEquals("ra", form.picker.newName)

        vm.onEvent(LendPaymentEvent.QueryChanged(" rahul "))
        form = vm.form { it.picker.query == " rahul " }
        assertNull(form.picker.newName)
        assertEquals(listOf("Rahul"), form.picker.rows.filter { it.chosen }.map { it.name })
    }

    @Test fun withNobodyChosenMarkAsLentAsksAndWritesNothing() = runTest {
        rahulAndKiran()
        val payment = debit(payee = "Swiggy")
        val vm = open(payment)
        val first = vm.form()
        assertFalse(first.picker.anyoneChosen)

        vm.onEvent(LendPaymentEvent.Mark)
        val form = vm.form { it.showError }
        assertEquals(1, form.refusedSubmits)
        assertEquals(ExpenseStatus.DETECTED, expenses.get(payment)!!.status)
        assertTrue(loans.observeOpenLoans().first().none { it.loan.expenseId == payment })

        // Choosing someone takes the error away.
        vm.onEvent(LendPaymentEvent.PersonPicked(form.picker.rows.first().key))
        assertFalse(vm.form { it.picker.anyoneChosen }.showError)
    }

    @Test fun clearingATypedNewNameLeavesNobodyChosen() = runTest {
        val vm = open(debit(payee = null))
        vm.form()
        vm.onEvent(LendPaymentEvent.QueryChanged("Sneha"))
        vm.form { it.picker.newChosen }
        vm.onEvent(LendPaymentEvent.QueryChanged(""))
        val form = vm.form { it.picker.query.isEmpty() }
        assertFalse(form.picker.anyoneChosen)
        assertNull(form.picker.newName)
    }

    @Test fun withNobodyKnownYetThereIsNoListOnlyTheLineToTypeAName() = runTest {
        val form = open(debit(payee = "Swiggy")).form()
        assertTrue(form.picker.nobodyYet)
        assertTrue(form.picker.rows.isEmpty())
    }

    @Test fun aPaymentThatCannotBeLentSaysWhy() = runTest {
        val cardBill = debit(category = Category.CARD_BILL)
        assertEquals(LendPaymentUiState.Cannot(CannotLend.CARD_BILL), open(cardBill).state.first { it is LendPaymentUiState.Cannot })

        val lent = debit()
        loans.lendPayment(lent, PersonChoice.Typed("Priya"), null)
        assertEquals(LendPaymentUiState.Cannot(CannotLend.ALREADY_LENT), open(lent).state.first { it is LendPaymentUiState.Cannot })

        assertEquals(LendPaymentUiState.Cannot(CannotLend.GONE), open(9_999).state.first { it is LendPaymentUiState.Cannot })
    }

    @Test fun aPaymentSplitOrGoneMeanwhileShowsNothingToMarkHere() = runTest {
        val payment = debit()
        val vm = open(payment)
        vm.form()
        expenses.update(expenses.get(payment)!!.copy(status = ExpenseStatus.ADDED, groupExpenseId = "g1", myShareMinor = 125_000))
        assertEquals(LendPaymentUiState.Cannot(CannotLend.SPLIT), vm.state.first { it is LendPaymentUiState.Cannot })

        val other = debit(amount = 10_000)
        val second = open(other)
        second.form()
        expenses.delete(other)
        assertEquals(LendPaymentUiState.Cannot(CannotLend.GONE), second.state.first { it is LendPaymentUiState.Cannot })
    }

    @Test fun theChoiceAndTheNoteAreKeptWhenAndroidStopsTheApp() = runTest {
        rahulAndKiran()
        val payment = debit(payee = "Swiggy")
        val saved = SavedStateHandle()
        val vm = open(payment, saved)
        vm.form()
        vm.onEvent(LendPaymentEvent.QueryChanged("Sneha"))
        vm.onEvent(LendPaymentEvent.NoteChanged("Bus tickets"))
        vm.form { it.note == "Bus tickets" }

        val again = open(payment, SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        val form = again.form { it.picker.query == "Sneha" }
        assertTrue(form.picker.newChosen)
        assertEquals("Bus tickets", form.note)
    }

    // ---- 1.0.0 part E1 (spec-E.md b5, b11): people only borrowed from, on the Lent side. ----

    @Test fun peopleOnlyBorrowedFromComeAfterPeopleLentToSayingBorrowedFromBefore() = runTest {
        rahulAndKiran()
        val credit = expenses.insert(
            Expense(
                amountMinor = 300_000, direction = Direction.CREDIT, counterparty = "Sneha", category = Category.OTHER,
                occurredAt = nov(2, 18, 30), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
                smsId = nextSms++, smsReceivedAt = nov(2, 18, 30), smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
            ),
        )
        loans.borrowPayment(credit, PersonChoice.Typed("Sneha"), null)!!

        val form = open(debit()).form()

        assertEquals(listOf("Rahul", "Kiran", "Sneha"), form.picker.rows.map { it.name })
        // What Sneha lent is never "still to come back" here (b11).
        assertEquals(listOf(PickerLine.StillOut(650_000), PickerLine.PaidBack, PickerLine.BorrowedBefore), form.picker.rows.map { it.line })
    }

    // ---- 1.0.0 part G (W9 review, BW9-3; questions.md CL-2): a payment in an added currency. ----

    private suspend fun dollarPayment(): Long = expenses.insert(
        Expense(
            amountMinor = 5_410, direction = Direction.DEBIT, counterparty = "Whole Foods", category = Category.FOOD,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.CARD,
            smsId = nextSms++, smsReceivedAt = nov(16, 9, 12), smsSender = "VM-HDFCBK", currency = "USD",
        ),
    )

    /** Lent to a friend for [payment], with the currencies the person added. */
    private fun TestScope.openIn(payment: Long): LendPaymentViewModel {
        val vm = viewModels.keep {
            LendPaymentViewModel(payment, expenses, loans, test.clock, added = test.openCurrency.map { it.added })
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    /**
     * W14 review (BW14a-12): Rahul owes ₹6,500 and no dollars. Lending a dollar payment said "Paid back everything" under
     * his name; Kiran did pay back everything.
     */
    @Test fun aFriendWhoStillOwesRupeesDidNotPayBackEverything() = runTest {
        test.openCurrency.value = OpenCurrency.of(Expense.INR, setOf(Expense.INR, "USD"))
        rahulAndKiran()
        val rows = openIn(dollarPayment()).form().picker.rows
        assertEquals(mapOf("Rahul" to PickerLine.LentBefore, "Kiran" to PickerLine.PaidBack), rows.associate { it.name to it.line })
    }

    /**
     * Home, Review payments, Expense detail and Add to expenses offer "Lent to a friend" for a payment in an added currency
     * (spec-G.md b10, R7): the screen they open lends it. Before, it said "Only payments in rupees can be marked as lent."
     */
    @Test fun aPaymentInAnAddedCurrencyCanBeLent() = runTest {
        test.openCurrency.value = OpenCurrency.of(Expense.INR, setOf(Expense.INR, "USD"))
        val payment = dollarPayment()
        val vm = openIn(payment)
        val form = vm.form()
        assertEquals("USD", form.header.currency)

        vm.onEvent(LendPaymentEvent.QueryChanged("Meera"))
        vm.onEvent(LendPaymentEvent.NewPersonPicked)
        vm.onEvent(LendPaymentEvent.Mark)
        val lent = vm.state.first { it is LendPaymentUiState.Lent || it is LendPaymentUiState.Cannot }
        assertTrue("$lent", lent is LendPaymentUiState.Lent)
        assertEquals(ExpenseStatus.LENT, expenses.get(payment)!!.status)
        assertEquals("USD", loans.observeLoanOfPayment(payment).first()!!.loan.currency)
    }

    /** One in a currency not added still cannot be lent (spec-G.md R7). */
    @Test fun aPaymentInACurrencyNotAddedStillCannotBeLent() = runTest {
        val payment = dollarPayment()
        val vm = openIn(payment)
        val cannot = vm.state.first { it is LendPaymentUiState.Cannot } as LendPaymentUiState.Cannot
        assertEquals(CannotLend.NOT_RUPEES, cannot.reason)
    }
}
