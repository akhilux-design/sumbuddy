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
import com.expenses.app.data.repository.CurrencyUse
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
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun AddCurrencyViewModel.does(event: AddCurrencyEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun CurrencyViewModel.does(event: CurrencySheetEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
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

    /** W11 review (BW11-7): income is no spending, but its month does not have nothing in it. Each currency by itself. */
    @Test fun aCurrencyWithOnlyIncomeThisMonthSaysSo() = runTest {
        start("USD", "AED")
        suspend fun income(currency: String, day: Instant) = test.expenses.addManual(
            428_756, "Harbor Labs", Category.OTHER_INCOME, occurredAt = day, currency = currency, direction = Direction.CREDIT,
        )
        val vm = sheet()
        assertFalse(vm.shown { it.codes().size == 3 }.row("USD").hasIncome)

        income("AED", nov(1).minusSeconds(86_400)) // October
        income("USD", nov(12))

        val state = vm.shown { it.row("USD").hasIncome }
        assertEquals(CurrencySheetItem.Currency("USD", 0, selected = false, removable = true, hasIncome = true), state.row("USD"))
        assertFalse(state.row("AED").hasIncome)
        assertFalse(state.row("INR").hasIncome)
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

        vm.does(CurrencySheetEvent.Choose("USD"))

        assertEquals("USD", vm.shown { it.open == "USD" }.open)
        assertEquals("USD", settings.openCurrency.first().code)
        closed.join()
    }

    @Test fun removingAnEmptyCurrencyShowsItsLineInPlaceAndUndoBringsItBack() = runTest {
        start("USD", "AED", "EUR")
        fromPhone("AED", ExpenseStatus.DETECTED)
        val vm = sheet()
        vm.shown { it.codes().size == 4 }

        vm.does(CurrencySheetEvent.Remove("AED"))

        val removed = vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }
        assertEquals(listOf("INR", "USD", "AED", "EUR"), removed.codes())
        assertEquals(CurrencySheetItem.Removed("AED"), removed.items[2])
        assertEquals(setOf("INR", "USD", "EUR"), settings.openCurrency.first().added)
        assertEquals(listOf(6_000L), slept)

        vm.does(CurrencySheetEvent.Undo("AED"))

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

        vm.does(CurrencySheetEvent.Remove("AED"))
        vm.does(CurrencySheetEvent.Remove("AED"))
        vm.shown { it.items.none { item -> item is CurrencySheetItem.Currency && item.code == "AED" } }
        // Changes to the currencies run one at a time: once this one is through, both taps' are too.
        assertEquals(RemoveOutcome.NotRemovable, currencies.remove(Expense.INR))
        testScheduler.advanceUntilIdle()

        assertEquals(setOf("INR", "USD"), settings.openCurrency.first().added)
        val shown = vm.state.value!!
        assertEquals(listOf("INR", "USD", "AED"), shown.codes())
        assertEquals(CurrencySheetItem.Removed("AED"), shown.items.single { it.code == "AED" })

        vm.does(CurrencySheetEvent.Undo("AED"))

        assertEquals(setOf("INR", "USD", "AED"), vm.shown { it.items.count { item -> item is CurrencySheetItem.Currency } == 3 }.codes().toSet())
    }

    @Test fun theRemovedLineGoesWhenItsTimeIsUp() = runTest {
        start("USD", "AED")
        val vm = sheet()
        vm.shown { it.codes().size == 3 }
        vm.does(CurrencySheetEvent.Remove("AED"))
        vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }

        timeUp.complete(Unit)

        assertEquals(listOf("INR", "USD"), vm.shown { it.codes().size == 2 }.codes())
    }

    @Test fun withTalkBackTheRemovedLineStaysUntilTheSheetCloses() = runTest {
        lineMillis = null
        start("USD", "AED")
        val vm = sheet()
        vm.shown { it.codes().size == 3 }
        vm.does(CurrencySheetEvent.Remove("AED"))
        vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }
        assertEquals(emptyList<Long>(), slept)

        vm.does(CurrencySheetEvent.Close)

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

        vm.does(CurrencySheetEvent.Remove("USD"))

        val asking = vm.shown { it.deleting != null }
        assertEquals(CurrencyDeleteAsk("USD", typed = 2, loans = 1, fromPhone = 2), asking.deleting)
        assertTrue("USD" in settings.openCurrency.first().added)

        vm.does(CurrencySheetEvent.CancelDelete)

        assertNull(vm.shown { it.deleting == null }.deleting)
        assertTrue("USD" in settings.openCurrency.first().added)
    }

    @Test fun deletingTakesTheCurrencyAndWhatItHoldsAndShowsTheDeletedLine() = runTest {
        start("USD")
        val photoRow = typed("USD", photo = "bill.jpg")
        val phoneRow = fromPhone("USD", ExpenseStatus.ADDED)
        val vm = sheet()
        vm.shown { it.codes().size == 2 }
        vm.does(CurrencySheetEvent.Remove("USD"))
        vm.shown { it.deleting != null }

        vm.does(CurrencySheetEvent.ConfirmDelete(vm.state.value!!.deleting!!))

        val after = vm.shown { it.items.any { item -> item is CurrencySheetItem.Deleted } }
        assertEquals(listOf("INR", "USD"), after.codes())
        assertEquals(CurrencySheetItem.Deleted("USD"), after.items[1])
        assertNull(after.deleting)
        assertNull(test.expenses.get(photoRow))
        assertEquals(listOf("bill.jpg"), deletedPhotos)
        assertEquals(ExpenseStatus.ADDED, test.expenses.get(phoneRow)!!.status)
        assertEquals(OpenCurrency.Rupees, settings.openCurrency.first())
    }

    /**
     * W8 review (BW8-1): a currency with many typed rows takes a moment to delete, and its row, with Remove, stays until
     * the settings and the totals are read again. A Remove tapped meanwhile does nothing, so "US dollars deleted" stays
     * (before, the Remove's "not removable" answer took the line away and the row just went).
     */
    @Test fun aRemoveWhileTheDeleteIsWrittenKeepsTheDeletedLine() = runTest {
        start("USD")
        repeat(5) { typed("USD") }
        val vm = sheet()
        vm.shown { it.codes().size == 2 }
        vm.does(CurrencySheetEvent.Remove("USD"))
        val ask = vm.shown { it.deleting != null }.deleting!!

        vm.does(CurrencySheetEvent.ConfirmDelete(ask))
        vm.does(CurrencySheetEvent.Remove("USD"))
        vm.shown { it.items.none { item -> item is CurrencySheetItem.Currency && item.code == "USD" } }
        // Changes to the currencies run one at a time: once this one is through, the delete and the tap's are too.
        assertEquals(RemoveOutcome.NotRemovable, currencies.remove(Expense.INR))
        testScheduler.advanceUntilIdle()

        assertEquals(setOf("INR"), settings.openCurrency.first().added)
        assertEquals(CurrencySheetItem.Deleted("USD"), vm.state.value!!.items.single { it.code == "USD" })
    }

    /** W8 review (BW8-4): "Delete US dollars?" says what the currency holds now, also when that changes while it shows. */
    @Test fun theDeleteAskFollowsWhatTheCurrencyHoldsWhileItShows() = runTest {
        start("USD")
        test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")
        fromPhone("USD", ExpenseStatus.ADDED)
        fromPhone("USD", ExpenseStatus.ADDED)
        val vm = sheet()
        vm.shown { it.codes().size == 2 }
        vm.does(CurrencySheetEvent.Remove("USD"))
        assertEquals(CurrencyDeleteAsk("USD", typed = 0, loans = 1, fromPhone = 2), vm.shown { it.deleting != null }.deleting)

        // Another dollar card payment is read while the dialog is up.
        fromPhone("USD", ExpenseStatus.DETECTED)

        assertEquals(CurrencyDeleteAsk("USD", typed = 0, loans = 1, fromPhone = 3), vm.shown { it.deleting?.fromPhone == 3 }.deleting)
    }

    /**
     * W8 review (BW8-4): a loan made in the currency after the dialog was drawn (the person away on Expense detail,
     * marking money in as borrowed) is not deleted by the dialog's "Delete US dollars": nothing goes, and the dialog asks
     * again with the new counts; the answer to that one deletes both.
     */
    @Test fun aLoanMadeAfterTheAskWasDrawnIsNotDeletedWithoutANewAsk() = runTest {
        start("USD")
        val first = test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")!!
        val typedRow = typed("USD")
        val vm = sheet()
        vm.shown { it.codes().size == 2 }
        vm.does(CurrencySheetEvent.Remove("USD"))
        val drawn = vm.shown { it.deleting != null }.deleting!!
        assertEquals(CurrencyDeleteAsk("USD", typed = 1, loans = 1, fromPhone = 0), drawn)

        val second = test.loans.addLoan(PersonChoice.Typed("Ann Lee"), 2_000, LocalDate.of(2026, 11, 3), null, LoanDirection.BORROWED, "USD")!!
        vm.does(CurrencySheetEvent.ConfirmDelete(drawn))

        val again = vm.shown { it.deleting?.loans == 2 }.deleting!!
        assertEquals(CurrencyDeleteAsk("USD", typed = 1, loans = 2, fromPhone = 0), again)
        assertTrue("USD" in settings.openCurrency.first().added)
        assertTrue(test.db.lendDao().loan(first) != null && test.db.lendDao().loan(second) != null)
        assertTrue(test.expenses.get(typedRow) != null)
        assertTrue(vm.state.value!!.items.none { it is CurrencySheetItem.Deleted })

        vm.does(CurrencySheetEvent.ConfirmDelete(again))

        vm.shown { it.items.any { item -> item is CurrencySheetItem.Deleted } }
        assertNull(test.db.lendDao().loan(first))
        assertNull(test.db.lendDao().loan(second))
        assertNull(test.expenses.get(typedRow))
    }

    /** W8 review (BW8-4): when it holds no data any more by the time the person agrees, it is removed with Undo (G 186). */
    @Test fun aCurrencyThatHoldsNothingByTheConfirmIsRemovedWithUndo() = runTest {
        start("USD")
        val loan = test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")!!
        val vm = sheet()
        vm.shown { it.codes().size == 2 }
        vm.does(CurrencySheetEvent.Remove("USD"))
        vm.shown { it.deleting != null }

        test.loans.deleteLoan(loan)
        val empty = vm.shown { it.deleting?.loans == 0 }.deleting!!
        vm.does(CurrencySheetEvent.ConfirmDelete(empty))

        assertEquals(CurrencySheetItem.Removed("USD"), vm.shown { it.items.any { item -> item is CurrencySheetItem.Removed } }.items[1])
        vm.does(CurrencySheetEvent.Undo("USD"))
        assertEquals(setOf("INR", "USD"), vm.shown { it.items.count { item -> item is CurrencySheetItem.Currency } == 2 }.codes().toSet())
    }

    /** W8 review (BW8-2): the leaving sheet's tick on the currency You reads as open; the totals and lines stay. */
    @Test fun aSheetOpenOnAnotherCurrencyMovesTheTickAndRemove() {
        val sheet = CurrencySheetUiState(
            november, Expense.INR,
            listOf(
                CurrencySheetItem.Currency(Expense.INR, 100, selected = true, removable = false),
                CurrencySheetItem.Currency("USD", 200, selected = false, removable = true),
                CurrencySheetItem.Removed("AED"),
            ),
        )
        assertEquals(
            CurrencySheetUiState(
                november, "USD",
                listOf(
                    CurrencySheetItem.Currency(Expense.INR, 100, selected = false, removable = false),
                    CurrencySheetItem.Currency("USD", 200, selected = true, removable = false),
                    CurrencySheetItem.Removed("AED"),
                ),
            ),
            sheet.openOn("USD"),
        )
        assertEquals(sheet, sheet.openOn(Expense.INR))
    }

    // ---- Add a currency (G 188 to G 192) ----

    @Test fun addACurrencyListsSuggestedThenTheRestAndSearches() = runTest {
        start("AED")
        val vm = addScreen()

        val browse = vm.shown().list as AddCurrencyList.Browse
        assertEquals(listOf("USD", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD"), browse.suggested.map { it.code })
        assertEquals(listOf("AFN", "JPY", "MAD", "AED"), browse.all.map { it.code })
        assertTrue(browse.all.last().added)

        vm.does(AddCurrencyEvent.Search("dir"))
        val found = vm.shown { it.query == "dir" }.list as AddCurrencyList.Found
        assertEquals(listOf("MAD", "AED"), found.rows.map { it.code })

        vm.does(AddCurrencyEvent.Search("xyz"))
        assertEquals(AddCurrencyList.NoMatch("xyz"), vm.shown { it.query == "xyz" }.list)
    }

    @Test fun whatIsTypedSurvivesTheScreenBeingMadeAgain() = runTest {
        start()
        val saved = SavedStateHandle()
        addScreen(saved).does(AddCurrencyEvent.Search("dol"))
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

        vm.does(AddCurrencyEvent.Choose("USD"))
        assertEquals(KeepApartAsk("USD", moving = 3), vm.shown { it.asking != null }.asking)

        vm.does(AddCurrencyEvent.CancelAdd)
        assertNull(vm.shown { it.asking == null }.asking)
        assertEquals(OpenCurrency.Rupees, settings.openCurrency.first())

        vm.does(AddCurrencyEvent.Choose("EUR"))
        assertEquals(KeepApartAsk("EUR", moving = 0), vm.shown { it.asking?.code == "EUR" }.asking)
    }

    @Test fun anAddedCurrencyOpensNothing() = runTest {
        start("AED")
        val vm = addScreen()
        vm.shown { (it.list as? AddCurrencyList.Browse)?.all?.any { row -> row.code == "AED" && row.added } == true }

        vm.does(AddCurrencyEvent.Choose("AED"))

        assertNull(vm.shown().asking)
    }

    @Test fun addingKeepsItApartOpensItAndTellsTheHost() = runTest {
        start()
        val vm = addScreen()
        vm.shown()
        val added = CompletableDeferred<AddCurrencyEffect>()
        backgroundScope.launch { added.complete(vm.effect.first()) }
        vm.does(AddCurrencyEvent.Choose("USD"))
        vm.shown { it.asking != null }

        vm.does(AddCurrencyEvent.ConfirmAdd)

        assertEquals(AddCurrencyEffect.Added("USD"), added.await())
        assertEquals(OpenCurrency("USD", setOf("INR", "USD")), settings.openCurrency.first())
        assertNull(vm.shown().asking)
    }
}
