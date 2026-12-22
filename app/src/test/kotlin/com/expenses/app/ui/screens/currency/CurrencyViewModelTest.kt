package com.expenses.app.ui.screens.currency

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.CurrencyRepository
import com.expenses.app.data.repository.RemoveOutcome
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CompletableDeferred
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
 * The Currency sheet and Add a currency (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3 to b6; design/spec/v1.0.0
 * G 182 to G 192), on the database and the settings. Today is Monday 16 Nov 2026 (TestClock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CurrencyViewModelTest {
    private val test = TestDatabase()
    private val folder: File = Files.createTempDirectory("currency-screens").toFile()
    private val viewModels = ClearedViewModels()
    private val november = YearMonth.of(2026, 11)
    private val deletedPhotos = mutableListOf<String>()
    private var nextSms = 900L

    /** How long the lines stay, as the sheet reads it; null while TalkBack is on. */
    private var lineMillis: Long? = 6_000L
    private val slept = mutableListOf<Long>()

    /** Completing it ends every line's wait. */
    private var timeUp = CompletableDeferred<Unit>()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private lateinit var settings: SettingsRepository
    private lateinit var currencies: CurrencyRepository

    private suspend fun TestScope.start(vararg added: String, open: String = Expense.INR) {
        settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
        )
        currencies = CurrencyRepository(
            settings, test.db.currencyDao(), test.expenses, test.loans, RoomTransactionRunner(test.db),
            deleteKeptPhoto = { deletedPhotos += it },
        )
        test.openCurrency.value = OpenCurrency(open, added.toSet() + Expense.INR)
        settings.setCurrencies(added.toSet())
        settings.setCurrentCurrency(open)
    }

    private fun TestScope.sheet(): CurrencyViewModel {
        val vm = viewModels.keep {
            CurrencyViewModel(
                currencies, flowOf(november),
                undoTimeout = { lineMillis },
                sleep = { millis ->
                    slept += millis
                    timeUp.await()
                },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private fun TestScope.addScreen(saved: SavedStateHandle = SavedStateHandle()): AddCurrencyViewModel {
        val vm = viewModels.keep {
            AddCurrencyViewModel(
                currencies, saved,
                catalog = { setOf("USD", "AED", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD", "MAD", "JPY", "AFN") },
                regionCurrency = null,
                background = Dispatchers.Main,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun CurrencyViewModel.shown(until: (CurrencySheetUiState) -> Boolean = { true }): CurrencySheetUiState =
        state.first { it != null && until(it) }!!

    private suspend fun AddCurrencyViewModel.shown(until: (AddCurrencyUiState) -> Boolean = { true }): AddCurrencyUiState =
        state.first { it != null && until(it) }!!

    private suspend fun typed(currency: String, amount: Long = 1_000, photo: String? = null): Long =
        test.expenses.addManual(amount, "Shop", Category.FOOD, occurredAt = nov(10), currency = currency, photoFile = photo)

    private suspend fun fromPhone(currency: String, status: ExpenseStatus): Long = test.expenses.insert(
        Expense(
            amountMinor = 1_299, currency = currency, direction = Direction.DEBIT, counterparty = "Netflix",
            category = Category.FUN, occurredAt = nov(9), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.CARD,
            smsId = nextSms++, smsReceivedAt = nov(9), smsSender = "VM-ICICIB", originalMessage = "Spent",
        ),
    )

    private fun CurrencySheetUiState.codes(): List<String> = items.map { it.code }

    private fun CurrencySheetUiState.row(code: String): CurrencySheetItem.Currency =
        items.single { it.code == code } as CurrencySheetItem.Currency

    // ---- The Currency sheet (G 182 to G 187) ----

    @Test fun theSheetListsRupeesFirstThenTheSuggestedOrderWithEachMonthsTotalAndTheOpenOneTicked() = runTest {
        start("EUR", "AED", "USD")
        typed(Expense.INR, amount = 1_824_000)
        typed("USD", amount = 41_250)
        val vm = sheet()

        val state = vm.shown { it.codes().size == 4 && it.row("USD").monthTotalMinor == 41_250L }
        assertEquals(listOf("INR", "USD", "AED", "EUR"), state.codes())
        assertEquals(november, state.month)
        assertEquals(Expense.INR, state.open)
        assertEquals(CurrencySheetItem.Currency("INR", 1_824_000, selected = true, removable = false), state.row("INR"))
        assertEquals(CurrencySheetItem.Currency("AED", 0, selected = false, removable = true), state.row("AED"))
        assertTrue(state.row("USD").removable)
    }

    @Test fun theOpenCurrencyIsTickedAndOffersNoRemove() = runTest {
        start("USD", open = "USD")
        val vm = sheet()
        val state = vm.shown { it.open == "USD" }
        assertTrue(state.row("USD").selected)
        assertFalse(state.row("USD").removable)
        assertFalse(state.row("INR").selected)
        assertFalse(state.row("INR").removable)
    }

    @Test fun choosingARowOpensItAndClosesTheSheet() = runTest {
        start("USD")
        val vm = sheet()
        vm.shown { it.codes() == listOf("INR", "USD") }
        val closed = backgroundScope.launch { vm.effect.first() }

        vm.onEvent(CurrencySheetEvent.Choose("USD"))

        assertEquals("USD", vm.shown { it.open == "USD" }.open)
        assertEquals("USD", settings.openCurrency.first().code)
        closed.join()
    }

    @Test fun removingAnEmptyCurrencyShowsItsLineInPlaceAndUndoBringsItBack() = runTest {
        start("USD", "AED", "EUR")
        fromPhone("AED", ExpenseStatus.DETECTED)
        val vm = sheet()
        vm.shown { it.codes().size == 4 }

        vm.onEvent(CurrencySheetEvent.Remove("AED"))

        val removed = vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }
        assertEquals(listOf("INR", "USD", "AED", "EUR"), removed.codes())
        assertEquals(CurrencySheetItem.Removed("AED"), removed.items[2])
        assertEquals(setOf("INR", "USD", "EUR"), settings.openCurrency.first().added)
        assertEquals(listOf(6_000L), slept)

        vm.onEvent(CurrencySheetEvent.Undo("AED"))

        val back = vm.shown { it.items[2] is CurrencySheetItem.Currency }
        assertEquals(listOf("INR", "USD", "AED", "EUR"), back.codes())
        assertEquals(setOf("INR", "USD", "AED", "EUR"), settings.openCurrency.first().added)
    }

    /**
     * W4 review (BW4-8): two quick taps on Remove before the row goes (the settings and totals are read again a moment
     * later). The second does nothing, so the first one's "UAE dirham removed" line and its Undo stay.
     */
    @Test fun aSecondRemoveBeforeTheRowGoesKeepsTheRemovedLineAndItsUndo() = runTest {
        start("USD", "AED")
        val vm = sheet()
        vm.shown { it.codes().size == 3 }

        vm.onEvent(CurrencySheetEvent.Remove("AED"))
        vm.onEvent(CurrencySheetEvent.Remove("AED"))
        vm.shown { it.items.none { item -> item is CurrencySheetItem.Currency && item.code == "AED" } }
        // Changes to the currencies run one at a time: once this one is through, both taps' are too.
        assertEquals(RemoveOutcome.NotRemovable, currencies.remove(Expense.INR))
        testScheduler.advanceUntilIdle()

        assertEquals(setOf("INR", "USD"), settings.openCurrency.first().added)
        val shown = vm.state.value!!
        assertEquals(listOf("INR", "USD", "AED"), shown.codes())
        assertEquals(CurrencySheetItem.Removed("AED"), shown.items.single { it.code == "AED" })

        vm.onEvent(CurrencySheetEvent.Undo("AED"))

        assertEquals(setOf("INR", "USD", "AED"), vm.shown { it.items.count { item -> item is CurrencySheetItem.Currency } == 3 }.codes().toSet())
    }

    @Test fun theRemovedLineGoesWhenItsTimeIsUp() = runTest {
        start("USD", "AED")
        val vm = sheet()
        vm.shown { it.codes().size == 3 }
        vm.onEvent(CurrencySheetEvent.Remove("AED"))
        vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }

        timeUp.complete(Unit)

        assertEquals(listOf("INR", "USD"), vm.shown { it.codes().size == 2 }.codes())
    }

    @Test fun withTalkBackTheRemovedLineStaysUntilTheSheetCloses() = runTest {
        lineMillis = null
        start("USD", "AED")
        val vm = sheet()
        vm.shown { it.codes().size == 3 }
        vm.onEvent(CurrencySheetEvent.Remove("AED"))
        vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }
        assertEquals(emptyList<Long>(), slept)

        vm.onEvent(CurrencySheetEvent.Close)

        assertEquals(listOf("INR", "USD"), vm.shown { it.codes().size == 2 }.codes())
    }

    @Test fun removingACurrencyThatHoldsDataAsksWithTheCountsAndCancelChangesNothing() = runTest {
        start("USD")
        typed("USD")
        typed("USD")
        fromPhone("USD", ExpenseStatus.ADDED)
        fromPhone("USD", ExpenseStatus.IGNORED)
        test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")
        val vm = sheet()
        vm.shown { it.codes().size == 2 }

        vm.onEvent(CurrencySheetEvent.Remove("USD"))

        val asking = vm.shown { it.deleting != null }
        assertEquals(CurrencyDeleteAsk("USD", typed = 2, loans = 1, fromPhone = 2), asking.deleting)
        assertTrue("USD" in settings.openCurrency.first().added)

        vm.onEvent(CurrencySheetEvent.CancelDelete)

        assertNull(vm.shown { it.deleting == null }.deleting)
        assertTrue("USD" in settings.openCurrency.first().added)
    }

    @Test fun deletingTakesTheCurrencyAndWhatItHoldsAndShowsTheDeletedLine() = runTest {
        start("USD")
        val photoRow = typed("USD", photo = "bill.jpg")
        val phoneRow = fromPhone("USD", ExpenseStatus.ADDED)
        val vm = sheet()
        vm.shown { it.codes().size == 2 }
        vm.onEvent(CurrencySheetEvent.Remove("USD"))
        vm.shown { it.deleting != null }

        vm.onEvent(CurrencySheetEvent.ConfirmDelete)

        val after = vm.shown { it.items.any { item -> item is CurrencySheetItem.Deleted } }
        assertEquals(listOf("INR", "USD"), after.codes())
        assertEquals(CurrencySheetItem.Deleted("USD"), after.items[1])
        assertNull(after.deleting)
        assertNull(test.expenses.get(photoRow))
        assertEquals(listOf("bill.jpg"), deletedPhotos)
        assertEquals(ExpenseStatus.ADDED, test.expenses.get(phoneRow)!!.status)
        assertEquals(OpenCurrency.Rupees, settings.openCurrency.first())
    }

    // ---- Add a currency (G 188 to G 192) ----

    @Test fun addACurrencyListsSuggestedThenTheRestAndSearches() = runTest {
        start("AED")
        val vm = addScreen()

        val browse = vm.shown().list as AddCurrencyList.Browse
        assertEquals(listOf("USD", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"), browse.suggested.map { it.code })
        assertEquals(listOf("AFN", "JPY", "MAD", "AED"), browse.all.map { it.code })
        assertTrue(browse.all.last().added)

        vm.onEvent(AddCurrencyEvent.Search("dir"))
        val found = vm.shown { it.query == "dir" }.list as AddCurrencyList.Found
        assertEquals(listOf("MAD", "AED"), found.rows.map { it.code })

        vm.onEvent(AddCurrencyEvent.Search("xyz"))
        assertEquals(AddCurrencyList.NoMatch("xyz"), vm.shown { it.query == "xyz" }.list)
    }

    @Test fun whatIsTypedSurvivesTheScreenBeingMadeAgain() = runTest {
        start()
        val saved = SavedStateHandle()
        addScreen(saved).onEvent(AddCurrencyEvent.Search("dol"))
        assertEquals("dol", addScreen(saved).shown { it.query == "dol" }.query)
    }

    @Test fun aTapAsksToKeepItApartWithThePhoneRowsThatMove() = runTest {
        start()
        fromPhone("USD", ExpenseStatus.DETECTED)
        fromPhone("USD", ExpenseStatus.IGNORED)
        fromPhone("USD", ExpenseStatus.ADDED)
        typed("EUR")
        val vm = addScreen()
        vm.shown()

        vm.onEvent(AddCurrencyEvent.Choose("USD"))
        assertEquals(KeepApartAsk("USD", moving = 3), vm.shown { it.asking != null }.asking)

        vm.onEvent(AddCurrencyEvent.CancelAdd)
        assertNull(vm.shown { it.asking == null }.asking)
        assertEquals(OpenCurrency.Rupees, settings.openCurrency.first())

        vm.onEvent(AddCurrencyEvent.Choose("EUR"))
        assertEquals(KeepApartAsk("EUR", moving = 0), vm.shown { it.asking?.code == "EUR" }.asking)
    }

    @Test fun anAddedCurrencyOpensNothing() = runTest {
        start("AED")
        val vm = addScreen()
        vm.shown { (it.list as? AddCurrencyList.Browse)?.all?.any { row -> row.code == "AED" && row.added } == true }

        vm.onEvent(AddCurrencyEvent.Choose("AED"))

        assertNull(vm.shown().asking)
    }

    @Test fun addingKeepsItApartOpensItAndTellsTheHost() = runTest {
        start()
        val vm = addScreen()
        vm.shown()
        val added = CompletableDeferred<AddCurrencyEffect>()
        backgroundScope.launch { added.complete(vm.effect.first()) }
        vm.onEvent(AddCurrencyEvent.Choose("USD"))
        vm.shown { it.asking != null }

        vm.onEvent(AddCurrencyEvent.ConfirmAdd)

        assertEquals(AddCurrencyEffect.Added("USD"), added.await())
        assertEquals(OpenCurrency("USD", setOf("INR", "USD")), settings.openCurrency.first())
        assertNull(vm.shown().asking)
    }
}
