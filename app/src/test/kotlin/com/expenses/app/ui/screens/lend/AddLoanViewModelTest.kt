package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.groups.data.Person
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
 * Add a loan (design/spec/screens/03-getting-paid-back 65, 66, 68; spec b8, b9) on the database: each error, a picked
 * and a typed person, the date never after today, and the new loan it opens. Today is 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddLoanViewModelTest {
    private val test = TestDatabase()
    private val loans = test.loans
    private val viewModels = ClearedViewModels()
    private val today = LocalDate.of(2026, 11, 16)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.open(personId: Long? = null, saved: SavedStateHandle = SavedStateHandle()): AddLoanViewModel {
        val vm = viewModels.keep { AddLoanViewModel(personId, loans, test.clock, saved) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun AddLoanViewModel.form(check: (LoanForm) -> Boolean = { true }): LoanForm =
        (state.first { it is AddLoanUiState.Form && check(it.form) } as AddLoanUiState.Form).form

    private suspend fun AddLoanViewModel.added(): Long = (state.first { it is AddLoanUiState.Added } as AddLoanUiState.Added).loanId

    @Test fun opensEmptyOnTodayWithPeopleLentToBeforeAndNobodyChosen() = runTest {
        test.writeLentSample()
        val form = open().form()
        assertEquals("", form.amountText)
        assertEquals(today, form.date)
        assertEquals(today, form.today)
        assertEquals(listOf("Priya", "Rahul", "Kiran"), form.picker.rows.map { it.name })
        assertEquals(listOf(PickerLine.StillOut(250_000), PickerLine.StillOut(450_000), PickerLine.PaidBack), form.picker.rows.map { it.line })
        assertFalse(form.picker.anyoneChosen)
        assertNull(form.amountError)
    }

    @Test fun thePickerSaysWhatIsStillOutInTheOpenCurrencyAndTheLoanIsInIt() = runTest {
        // plan-1.0.md 1.3: with US dollars open, each person's "still to come back" is in dollars, not rupees.
        val sample = test.writeLentSample()
        loans.addLoan(PersonChoice.Existing(sample.kiran), 5_000, today.minusDays(1), null, LoanDirection.LENT, "USD")
        val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        val vm = viewModels.keep { AddLoanViewModel(null, loans, test.clock, openCurrency = flowOf(dollars)) }
        backgroundScope.launch { vm.state.collect {} }
        val lines = vm.form().picker.rows.associate { it.name to it.line }
        // Rahul and Priya still owe rupees, so they did not pay back everything (W14 review, BW14a-12).
        assertEquals(
            mapOf("Kiran" to PickerLine.StillOut(5_000, "USD"), "Rahul" to PickerLine.LentBefore, "Priya" to PickerLine.LentBefore),
            lines,
        )

        vm.onEvent(LoanFormEvent.AmountChanged("20"))
        vm.onEvent(LoanFormEvent.PersonPicked(PickerChoices.keyOfPerson(sample.rahul)))
        vm.onEvent(LoanFormEvent.Submit)
        assertEquals("USD", loans.observeLoan(vm.added()).first()!!.loan.currency)
    }

    @Test fun nobodyKnownYetSaysToTypeTheName() = runTest {
        val form = open().form()
        assertTrue(form.picker.nobodyYet)
    }

    @Test fun addWithNothingSaysBothProblemsAtOnceAndWritesNothing() = runTest {
        test.writeLentSample()
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.Submit)
        val form = vm.form { it.refusedSubmits == 1 }
        assertEquals(AmountError.AboveZero, form.amountError)
        assertTrue(form.showPersonError)
        assertEquals(4, loans.observeSummary().first().loans)
    }

    @Test fun zeroIsAboveZeroAndNonsenseDoesNotLookRight() = runTest {
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged("0"))
        vm.onEvent(LoanFormEvent.Submit)
        assertEquals(AmountError.AboveZero, vm.form { it.refusedSubmits == 1 }.amountError)
        vm.onEvent(LoanFormEvent.AmountChanged("12345678901"))
        assertNull(vm.form { it.amountText == "12345678901" }.amountError)
        vm.onEvent(LoanFormEvent.Submit)
        assertEquals(AmountError.NotRight, vm.form { it.refusedSubmits == 2 }.amountError)
    }

    @Test fun typingClearsTheAmountErrorAndChoosingClearsThePersonError() = runTest {
        test.writeLentSample()
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.Submit)
        vm.form { it.refusedSubmits == 1 }
        vm.onEvent(LoanFormEvent.AmountChanged("₹1,500"))
        val rahul = vm.form().picker.rows.first { it.name == "Rahul" }
        vm.onEvent(LoanFormEvent.PersonPicked(rahul.key))
        val form = vm.form { it.picker.anyoneChosen }
        assertEquals("1,500", form.amountText)
        assertNull(form.amountError)
        assertFalse(form.showPersonError)
    }

    @Test fun aPickedPersonGetsTheLoanByHandAndTheScreenOpensIt() = runTest {
        val sample = test.writeLentSample()
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged("1500"))
        vm.onEvent(LoanFormEvent.PersonPicked(PickerChoices.keyOfPerson(sample.rahul)))
        vm.onEvent(LoanFormEvent.DatePicked(LocalDate.of(2026, 11, 15)))
        vm.onEvent(LoanFormEvent.NoteChanged("Taxi"))
        vm.onEvent(LoanFormEvent.Submit)
        val loanId = vm.added()
        val detail = loans.observeLoan(loanId).first()!!
        assertEquals(sample.rahul, detail.person.id)
        assertEquals(150_000L, detail.loan.amountMinor)
        assertEquals(LocalDate.of(2026, 11, 15), detail.loan.lentOn)
        assertEquals("Taxi", detail.loan.note)
        assertTrue(detail.view.byHand)
        assertEquals(LoanStatus.NOT_REPAID, detail.view.status)
    }

    @Test fun aTypedNewNameIsANewPerson() = runTest {
        test.writeLentSample()
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.QueryChanged("Sneha"))
        val typing = vm.form { it.picker.newName == "Sneha" }
        assertTrue(typing.picker.newChosen)
        assertTrue(typing.picker.rows.isEmpty())
        vm.onEvent(LoanFormEvent.AmountChanged("800"))
        vm.onEvent(LoanFormEvent.Submit)
        val detail = loans.observeLoan(vm.added()).first()!!
        assertEquals("Sneha", detail.person.name)
        assertEquals(4, loans.observePeople().first().size)
    }

    @Test fun aTypedNameOfSomeoneListedChoosesThem() = runTest {
        val sample = test.writeLentSample()
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.QueryChanged("kiran"))
        val form = vm.form { it.picker.anyoneChosen }
        assertNull(form.picker.newName)
        vm.onEvent(LoanFormEvent.AmountChanged("200"))
        vm.onEvent(LoanFormEvent.Submit)
        assertEquals(sample.kiran, loans.observeLoan(vm.added()).first()!!.person.id)
    }

    @Test fun aGroupFriendCanBeLentToSignedIn() = runTest {
        test.knownPeople.value = listOf(Person(key = "u-sneha", name = "Sneha Rao", userId = "u-sneha", phone = null))
        val vm = open()
        val form = vm.form()
        assertEquals(PickerLine.FromGroups, form.picker.rows.single().line)
        vm.onEvent(LoanFormEvent.PersonPicked(form.picker.rows.single().key))
        vm.onEvent(LoanFormEvent.AmountChanged("500"))
        vm.onEvent(LoanFormEvent.Submit)
        val person = loans.observeLoan(vm.added()).first()!!.person
        assertEquals("u-sneha", person.personKey)
    }

    @Test fun fromAPersonsPageThatPersonIsChosenToStartWith() = runTest {
        val sample = test.writeLentSample()
        val form = open(personId = sample.priya).form()
        assertEquals("Priya", form.picker.rows.single { it.chosen }.name)
    }

    @Test fun theDateIsNeverAfterToday() = runTest {
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.PickDate)
        assertTrue(vm.form { it.pickingDate }.pickingDate)
        vm.onEvent(LoanFormEvent.DatePicked(LocalDate.of(2026, 12, 1)))
        val form = vm.form { !it.pickingDate }
        assertEquals(today, form.date)
    }

    @Test fun theFormComesBackAfterAndroidStoppedTheApp() = runTest {
        val sample = test.writeLentSample()
        val saved = SavedStateHandle()
        val first = open(saved = saved)
        first.form()
        first.onEvent(LoanFormEvent.AmountChanged("2500"))
        first.onEvent(LoanFormEvent.PersonPicked(PickerChoices.keyOfPerson(sample.rahul)))
        first.onEvent(LoanFormEvent.DatePicked(LocalDate.of(2026, 11, 10)))
        first.onEvent(LoanFormEvent.NoteChanged("Rent"))
        first.form { it.note == "Rent" }
        val again = open(saved = saved).form()
        assertEquals("2500", again.amountText)
        assertEquals("Rahul", again.picker.rows.single { it.chosen }.name)
        assertEquals(LocalDate.of(2026, 11, 10), again.date)
        assertEquals("Rent", again.note)
    }

    @Test fun aLoanByHandIsNeverAnExpense() = runTest {
        val vm = open()
        vm.form()
        vm.onEvent(LoanFormEvent.QueryChanged("Kiran"))
        vm.onEvent(LoanFormEvent.AmountChanged("3000"))
        vm.onEvent(LoanFormEvent.Submit)
        vm.added()
        assertNull(test.expenses.get(1))
        assertEquals(PersonChoice.Typed("Kiran").name, loans.observePeople().first().single().person.name)
    }
}
