package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.BorrowRefusal
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
 * Borrowed from a friend (1.0.0, build/keep/v1.0.0/spec-E.md b3 to b5, b11, E 102 to E 107) on the database: who is
 * chosen to start with (one match, two, a name from the money in, only a UPI ID, "Rahul lent me this"), the lines of the
 * people, nobody chosen, what "Mark as borrowed" writes, and money in that cannot be marked. Today is 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BorrowPaymentViewModelTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val loans = test.loans
    private val viewModels = ClearedViewModels()
    private var nextSms = 800L

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun BorrowPaymentViewModel.does(event: BorrowPaymentEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun moneyIn(
        amount: Long = 300_000,
        from: String? = "SNEHA RAO",
        vpa: String? = null,
        direction: Direction = Direction.CREDIT,
        status: ExpenseStatus = ExpenseStatus.ADDED,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, direction = direction, counterparty = from, counterpartyVpa = vpa, category = Category.OTHER,
            occurredAt = nov(2, 18, 30), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++,
            smsReceivedAt = nov(2, 18, 30), smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
        ),
    )

    private suspend fun lend(name: String, amount: Long = 100_000, day: Int = 10): Long =
        loans.addLoan(PersonChoice.Typed(name), amount, LocalDate.of(2026, 11, day), null)!!

    private suspend fun personId(name: String): Long = test.db.lendDao().people().single { it.name == name }.id

    private fun TestScope.open(creditId: Long, personId: Long? = null, saved: SavedStateHandle = SavedStateHandle()): BorrowPaymentViewModel {
        val vm = viewModels.keep { BorrowPaymentViewModel(creditId, personId, expenses, loans, test.clock, saved) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun BorrowPaymentViewModel.form(): BorrowPaymentUiState.Form =
        state.first { it is BorrowPaymentUiState.Form } as BorrowPaymentUiState.Form

    @Test fun oneMatchIsChosenAndTheOthersSayWhatTheyAre() = runTest {
        // Sneha was borrowed from (₹3,000 to give back), Vikram was given everything back, Kiran was only lent to.
        val vikram = loans.borrowPayment(moneyIn(200_000, "Vikram"), PersonChoice.Typed("Vikram"), null)!!
        loans.markRepaid(vikram)
        loans.borrowPayment(moneyIn(300_000, "Sneha"), PersonChoice.Typed("Sneha"), null)!!
        lend("Kiran", day = 12)
        lend("Rahul Menon", day = 14)

        val form = open(moneyIn(100_000, "RAHUL MENON")).form()

        assertEquals(
            listOf(
                "Rahul" to PickerLine.MatchesMoneyIn,
                "Sneha" to PickerLine.StillToGiveBack(300_000),
                "Vikram" to PickerLine.GaveBack,
                "Kiran" to PickerLine.LentBefore,
            ),
            form.picker.rows.map { it.name to it.line },
        )
        assertEquals(listOf(true, false, false, false), form.picker.rows.map { it.chosen })
        assertEquals("", form.picker.query)
        assertEquals(0, form.matching)
        assertFalse(form.upiOnly)
        assertEquals("RAHUL MENON", form.header.from)
        assertEquals(100_000L, form.header.amountMinor)
    }

    @Test fun twoMatchesChooseNobodyAndSayHowMany() = runTest {
        lend("Rahul Menon")
        lend("Rahul Shah", day = 11)

        val vm = open(moneyIn(100_000, from = null, vpa = "rahul.k@okaxis"))
        val form = vm.form()

        assertEquals(2, form.matching)
        assertFalse(form.upiOnly)
        assertTrue(form.picker.rows.none { it.chosen })
        assertEquals(listOf(PickerLine.MatchesMoneyIn, PickerLine.MatchesMoneyIn), form.picker.rows.map { it.line })

        vm.does(BorrowPaymentEvent.PersonPicked(PickerChoices.keyOfPerson(personId("Rahul Shah"))))
        assertEquals(0, vm.form().matching)
    }

    @Test fun nobodyMatchingPutsTheNameFromTheMoneyInAndChoosesIt() = runTest {
        lend("Kiran")
        val vm = open(moneyIn(300_000, "SNEHA RAO"))
        val form = vm.form()

        assertEquals("Sneha Rao", form.picker.query)
        assertEquals("Sneha Rao", form.picker.newName)
        assertTrue(form.picker.newChosen)
        assertTrue(form.picker.newFromMoneyIn)

        // Edited, it is a new person like any typed name.
        vm.does(BorrowPaymentEvent.QueryChanged("Sneha R"))
        val edited = vm.form().picker
        assertTrue(edited.newChosen)
        assertFalse(edited.newFromMoneyIn)
    }

    @Test fun onlyAUpiIdLeavesTheNameEmptyAndSaysSo() = runTest {
        lend("Kiran")
        val vm = open(moneyIn(300_000, from = null, vpa = "sneha.rao@okicici"))
        val form = vm.form()

        assertTrue(form.upiOnly)
        assertEquals("", form.picker.query)
        assertTrue(form.picker.rows.none { it.chosen })
        assertEquals("sneha.rao@okicici", form.header.from)

        vm.does(BorrowPaymentEvent.QueryChanged("Sneha"))
        assertFalse(vm.form().upiOnly)
    }

    /** E 104: the line asks to type who it was from, so choosing someone instead takes it away too (b5). */
    @Test fun choosingSomeoneOnAUpiIdTakesTheLineAway() = runTest {
        lend("Vikram")
        lend("Kiran", day = 12)
        val vm = open(moneyIn(300_000, from = null, vpa = "sneha.rao@okicici"))
        assertTrue(vm.form().upiOnly)

        vm.does(BorrowPaymentEvent.PersonPicked(PickerChoices.keyOfPerson(personId("Kiran"))))

        val form = vm.form()
        assertEquals(listOf("Kiran"), form.picker.rows.filter { it.chosen }.map { it.name })
        assertEquals("", form.picker.query)
        assertFalse(form.upiOnly)
    }

    /** E 111: "Rahul lent me this" on money in with only a UPI ID opens with Rahul chosen and no line under Name. */
    @Test fun rahulLentMeThisOnAUpiIdStartsWithoutTheLine() = runTest {
        lend("Rahul Menon")
        lend("Kiran", day = 12)

        val form = open(moneyIn(100_000, from = null, vpa = "98xxxxxx10@ybl"), personId = personId("Rahul Menon")).form()

        assertEquals(listOf("Rahul"), form.picker.rows.filter { it.chosen }.map { it.name })
        assertEquals("", form.picker.query)
        assertFalse(form.upiOnly)
        assertEquals(0, form.matching)
    }

    @Test fun aBankOrShopNameIsNeverPutInAsAName() = runTest {
        val form = open(moneyIn(300_000, "HDFC BANK LTD")).form()
        assertEquals("", form.picker.query)
        assertFalse(form.picker.newChosen)
    }

    @Test fun rahulLentMeThisChoosesRahulWhateverTheRulesGive() = runTest {
        lend("Rahul Menon")
        lend("Kiran", day = 12)
        val kiran = personId("Kiran")

        val form = open(moneyIn(100_000, "RAHUL MENON"), personId = kiran).form()

        assertEquals(listOf("Kiran"), form.picker.rows.filter { it.chosen }.map { it.name })
    }

    @Test fun markWithNobodyChosenSaysChooseAndWritesNothing() = runTest {
        val money = moneyIn(300_000, from = null, vpa = "sneha.rao@okicici")
        val vm = open(money)
        vm.form()

        vm.does(BorrowPaymentEvent.Mark)

        val form = vm.form()
        assertTrue(form.showError)
        assertEquals(1, form.refusedSubmits)
        assertNull(test.db.lendDao().loanOfPayment(money))
        // Choosing someone takes the line away.
        vm.does(BorrowPaymentEvent.QueryChanged("Sneha"))
        assertFalse(vm.form().showError)
    }

    @Test fun markWritesABorrowedLoanAndLeavesTheMoneyInAndEveryLentTotalAsTheyWere() = runTest {
        lend("Sneha Rao", amount = 250_000)
        val lentBefore = loans.observeOpenLoans(LoanDirection.LENT).first()
        val money = moneyIn(300_000, "SNEHA RAO")
        val vm = open(money)
        vm.form()
        vm.does(BorrowPaymentEvent.NoteChanged("Rent share"))

        vm.does(BorrowPaymentEvent.Mark)

        val loanId = (vm.state.first { it is BorrowPaymentUiState.Borrowed } as BorrowPaymentUiState.Borrowed).loanId
        val loan = test.db.lendDao().loan(loanId)!!
        assertEquals(LoanDirection.BORROWED, loan.direction)
        assertEquals(300_000L, loan.amountMinor)
        assertEquals(money, loan.expenseId)
        assertEquals("Rent share", loan.note)
        assertEquals(personId("Sneha Rao"), loan.personId)
        val after = expenses.get(money)!!
        assertEquals(ExpenseStatus.ADDED, after.status)
        assertEquals(300_000L, after.amountMinor)
        assertEquals(lentBefore, loans.observeOpenLoans(LoanDirection.LENT).first())
    }

    @Test fun moneyInAlreadyBorrowedOrNotMoneyInHasNothingToMark() = runTest {
        val borrowed = moneyIn(300_000, "Sneha")
        loans.borrowPayment(borrowed, PersonChoice.Typed("Sneha"), null)!!
        assertEquals(BorrowPaymentUiState.Cannot(BorrowRefusal.ALREADY), open(borrowed).state.first { it is BorrowPaymentUiState.Cannot })

        val debit = moneyIn(50_000, "Swiggy", direction = Direction.DEBIT)
        assertEquals(BorrowPaymentUiState.Cannot(BorrowRefusal.GONE), open(debit).state.first { it is BorrowPaymentUiState.Cannot })

        val ignored = moneyIn(70_000, "Sneha", status = ExpenseStatus.IGNORED)
        assertEquals(BorrowPaymentUiState.Cannot(BorrowRefusal.DELETED), open(ignored).state.first { it is BorrowPaymentUiState.Cannot })

        assertEquals(BorrowPaymentUiState.Cannot(BorrowRefusal.GONE), open(9_999).state.first { it is BorrowPaymentUiState.Cannot })
    }

    @Test fun moneyInBorrowedMeanwhileShowsNothingToMark() = runTest {
        val money = moneyIn(300_000, "SNEHA RAO")
        val vm = open(money)
        vm.form()

        loans.borrowPayment(money, PersonChoice.Typed("Sneha Rao"), null)!!

        assertEquals(BorrowPaymentUiState.Cannot(BorrowRefusal.ALREADY), vm.state.first { it is BorrowPaymentUiState.Cannot })
    }

    @Test fun theNameAndTheChoiceComeBackAfterAndroidStopsTheApp() = runTest {
        lend("Kiran")
        val saved = SavedStateHandle()
        val money = moneyIn(300_000, "SNEHA RAO")
        val first = open(money, saved = saved)
        first.form()
        first.does(BorrowPaymentEvent.QueryChanged("Kir"))
        first.does(BorrowPaymentEvent.PersonPicked(PickerChoices.keyOfPerson(personId("Kiran"))))
        first.does(BorrowPaymentEvent.NoteChanged("Cab"))

        val again = open(money, saved = saved).form()

        assertEquals("Kir", again.picker.query)
        assertEquals(listOf("Kiran"), again.picker.rows.filter { it.chosen }.map { it.name })
        assertEquals("Cab", again.note)
    }
}
