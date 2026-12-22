package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The Lent screen (design/spec/screens/03-getting-paid-back 33, 35 to 37, 39): its totals, the three chips and their
 * order, and its empty states.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LentViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.open(savedState: SavedStateHandle = SavedStateHandle()): LentViewModel {
        val vm = viewModels.keep { LentViewModel(test.loans, test.clock, savedState) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LentViewModel.shown(predicate: (LentUiState.Shown) -> Boolean = { true }): LentUiState.Shown =
        state.first { it is LentUiState.Shown && predicate(it) } as LentUiState.Shown

    @Test fun itsFirstFrameIsInTheCurrencyTheAppAlreadyKnows() = runTest {
        // The settings not read yet: the Tag is drawn with the loading frame, never popped in later (G 213).
        val settings = MutableSharedFlow<OpenCurrency>()
        val vm = viewModels.keep { LentViewModel(test.loans, test.clock, openCurrency = settings, initialCurrency = "USD") }
        backgroundScope.launch { vm.currency.collect {} }
        assertEquals(LentUiState.Loading, vm.state.value)
        assertEquals("USD", vm.currency.value)
        settings.subscriptionCount.first { it > 0 }
        settings.emit(OpenCurrency.Rupees)
        assertEquals(Expense.INR, vm.currency.value)
    }

    @Test fun itStartsLoadingAndWithNothingLentItIsTheEmptyCard() = runTest {
        val vm = viewModels.keep { LentViewModel(test.loans, test.clock) }
        assertEquals(LentUiState.Loading, vm.state.value)
        backgroundScope.launch { vm.state.collect {} }
        assertEquals(LentUiState.Empty(), vm.state.first { it != LentUiState.Loading })
    }

    @Test fun theTotalsSayWhatIsStillOutWhatWasLentAndWhatCameBack() = runTest {
        test.writeLentSample()
        val shown = open().shown()
        assertEquals(700_000L, shown.stillOutMinor)
        assertEquals(2, shown.openPeople)
        assertNull(shown.onlyOpenName)
        assertEquals(1_200_000L, shown.lentInAllMinor)
        assertEquals(500_000L, shown.gotBackMinor)
        assertEquals(shown.lentInAllMinor, shown.gotBackMinor + shown.stillOutMinor)
        assertEquals(LocalDate.of(2026, 11, 16), shown.today)
    }

    @Test fun openListsWhoStillOwesMostFirst() = runTest {
        val sample = test.writeLentSample()
        val shown = open().shown()
        assertEquals(LentFilter.Open, shown.filter)
        assertEquals(listOf(sample.rahul, sample.priya), shown.open.map { it.personId })
        assertEquals(emptyList<LentRow>(), shown.repaid)
        val rahul = shown.open.first()
        assertEquals(
            LentRow(
                personId = sample.rahul,
                name = "Rahul",
                initial = "R",
                avatarColor = AvatarColor.Pink,
                loanCount = 2,
                backMinor = 200_000,
                outMinor = 450_000,
                repaidOn = null,
            ),
            rahul,
        )
        val priya = shown.open[1]
        assertEquals("Priya", priya.name)
        assertEquals(0L, priya.backMinor)
        assertEquals(250_000L, priya.outMinor)
    }

    @Test fun repaidListsWhoPaidEverythingBackLatestFirstAndAllPutsOpenPeopleFirst() = runTest {
        val sample = test.writeLentSample()
        val vm = open()
        vm.shown()

        vm.onEvent(LentEvent.Filter(LentFilter.Repaid))
        val repaid = vm.shown { it.filter == LentFilter.Repaid }
        assertEquals(emptyList<LentRow>(), repaid.open)
        assertEquals(listOf(sample.kiran), repaid.repaid.map { it.personId })
        assertEquals(LocalDate.of(2026, 11, 1), repaid.repaid.single().repaidOn)
        assertEquals(0L, repaid.repaid.single().outMinor)

        vm.onEvent(LentEvent.Filter(LentFilter.All))
        val all = vm.shown { it.filter == LentFilter.All }
        assertEquals(listOf(sample.rahul, sample.priya), all.open.map { it.personId })
        assertEquals(listOf(sample.kiran), all.repaid.map { it.personId })
    }

    @Test fun theChosenChipIsKept() = runTest {
        test.writeLentSample()
        val saved = SavedStateHandle()
        open(saved).run {
            shown()
            onEvent(LentEvent.Filter(LentFilter.All))
            shown { it.filter == LentFilter.All }
        }
        assertEquals(LentFilter.All, open(saved).shown().filter)
    }

    @Test fun withEverythingBackOpenListsNobodyAndTheCardSaysNothingIsOut() = runTest {
        val loan = test.loans.addLoan(PersonChoice.Typed("Kiran"), 300_000, LocalDate.of(2026, 10, 20), null)!!
        test.loans.markRepaid(loan)
        val shown = open().shown()
        assertEquals(0L, shown.stillOutMinor)
        assertTrue(shown.nobody)
        assertEquals(300_000L, shown.gotBackMinor)
    }

    @Test fun withNobodyRepaidYetTheRepaidChipListsNobody() = runTest {
        test.loans.addLoan(PersonChoice.Typed("Rahul"), 150_000, LocalDate.of(2026, 11, 14), null)
        val vm = open()
        assertEquals("Rahul", vm.shown().onlyOpenName)
        vm.onEvent(LentEvent.Filter(LentFilter.Repaid))
        assertTrue(vm.shown { it.filter == LentFilter.Repaid }.nobody)
    }

    @Test fun aRepaymentMovesAPersonFromOpenToRepaid() = runTest {
        val sample = test.writeLentSample()
        val vm = open()
        vm.shown()
        test.loans.markRepaid(sample.priyaLoan)
        val shown = vm.shown { it.open.size == 1 }
        assertEquals(listOf(sample.rahul), shown.open.map { it.personId })
        assertEquals("Rahul", shown.onlyOpenName)
        assertEquals(450_000L, shown.stillOutMinor)
    }
}
