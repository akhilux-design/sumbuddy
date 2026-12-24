package com.expenses.app.ui.screens.currency

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.CurrencyRepository
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.home.HomeView
import com.expenses.app.ui.screens.you.YouEvent
import com.expenses.app.ui.screens.you.YouLent
import com.expenses.app.ui.screens.you.YouViewModel
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Switching the open currency (1.0.0 part G, step S16; build/keep/v1.0.0/spec-G.md b4, b5): on the Currency sheet over
 * You, what follows it (You's row and its "Lent and borrowed" line), what does not (the notifications' reads) and Home's
 * side (R5). Home's list going back to its top: [BackToTopInANewCurrencyTest]. Today is Monday 16 Nov 2026 (TestClock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CurrencySwitchTest {
    private val test = TestDatabase()
    private val folder: File = Files.createTempDirectory("currency-switch").toFile()
    private val viewModels = ClearedViewModels()
    private var nextSms = 700L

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
    private fun CurrencyViewModel.does(event: CurrencySheetEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun YouViewModel.does(event: YouEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun fromPhone(currency: String, status: ExpenseStatus): Long =
        test.expenses.insert(
            Expense(
                amountMinor = 1_299, currency = currency, direction = Direction.DEBIT, counterparty = "Netflix",
                category = Category.FUN, occurredAt = nov(9), source = ExpenseSource.SMS, status = status,
                paidWith = PaidWith.CARD, smsId = nextSms++, smsReceivedAt = nov(9), smsSender = "VM-ICICIB",
                originalMessage = "Spent",
            ),
        )

    /**
     * G 182 to G 184 and G 180, G 181: a tap on US dollar opens them and closes the sheet; You's row names them and its
     * "Lent and borrowed" line is in dollars ("$50 still to come back"); a tap on Indian rupee goes back.
     */
    @Test fun aRowOfTheSheetOpensItsCurrencyAndYouFollows() = runTest {
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
        )
        val currencies = CurrencyRepository(
            settings, test.db.currencyDao(), test.expenses, test.loans, RoomTransactionRunner(test.db),
        )
        settings.setCurrencies(setOf("USD"))
        test.loans.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")
        test.loans.addLoan(PersonChoice.Typed("Rahul"), 700_000, LocalDate.of(2026, 11, 3), null, LoanDirection.LENT, Expense.INR)
        val you = viewModels.keep {
            YouViewModel(
                settings, test.accounts, test.readSms, TestClock, MutableStateFlow(AuthState.SignedOut),
                lendSummary = test.loans::observeLendSummary,
            )
        }
        backgroundScope.launch { you.state.collect {} }
        val sheet = viewModels.keep { CurrencyViewModel(currencies, flowOf(YearMonth.of(2026, 11))) }
        backgroundScope.launch { sheet.state.collect {} }

        var shown = you.state.filterNotNull().first { it.lent is YouLent.StillOut }
        assertEquals(Expense.INR, shown.currency)
        assertEquals(YouLent.StillOut(700_000, currency = Expense.INR), shown.lent)

        you.does(YouEvent.OpenCurrency)
        assertTrue(you.state.filterNotNull().first { it.currencySheetOpen }.currencySheetOpen)
        sheet.state.first { it != null && it.items.size == 2 }

        sheet.does(CurrencySheetEvent.Choose("USD"))
        assertEquals(CurrencySheetEffect.Close, sheet.effect.first())
        // The host (YouRoute) closes the sheet on that effect.
        you.does(YouEvent.CloseCurrency)
        shown = you.state.filterNotNull().first { it.currency == "USD" && (it.lent as? YouLent.StillOut)?.currency == "USD" }
        assertFalse(shown.currencySheetOpen)
        assertEquals(YouLent.StillOut(5_000, currency = "USD"), shown.lent)
        assertEquals(OpenCurrency("USD", setOf(Expense.INR, "USD")), settings.openCurrency.first())

        sheet.does(CurrencySheetEvent.Choose(Expense.INR))
        shown = you.state.filterNotNull().first { it.currency == Expense.INR && (it.lent as? YouLent.StillOut)?.currency == Expense.INR }
        assertEquals(YouLent.StillOut(700_000, currency = Expense.INR), shown.lent)
    }

    /**
     * spec-G.md b1, R1: switching changes no row, so the payments the "Payment detected" notifications follow
     * (`observeDetected`, read for every currency) stay the same: a switch never cancels or posts one.
     */
    @Test fun switchingChangesNothingTheNotificationsRead() = runTest {
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
        )
        val currencies = CurrencyRepository(
            settings, test.db.currencyDao(), test.expenses, test.loans, RoomTransactionRunner(test.db),
        )
        fromPhone(Expense.INR, ExpenseStatus.DETECTED)
        fromPhone("USD", ExpenseStatus.DETECTED)
        fromPhone("AED", ExpenseStatus.DETECTED)
        val waiting = test.expenses.observeDetected().map { rows -> rows.map { it.expense.id }.toSet() }
        val before = waiting.first()

        assertTrue(currencies.add("USD"))
        assertEquals(before, waiting.first())
        assertTrue(currencies.open(Expense.INR))
        assertEquals(before, waiting.first())
        assertTrue(currencies.open("USD"))
        assertEquals(before, waiting.first())
        assertEquals(3, before.size)
    }

    /** R5: in any currency but rupees Home is on Me; back in rupees it stays on Me, and in rupees the side is free. */
    @Test fun anotherCurrencyPutsHomeOnMeAndRupeesKeepIt() = runTest {
        val open = MutableStateFlow(OpenCurrency.Rupees)
        val side = MutableStateFlow(HomeView.Family)
        backgroundScope.launch { CurrencySwitch.keepHomeOnMeOutsideRupees(open, side) }
        runCurrent()
        // In rupees the Family side stays as the person left it.
        assertEquals(HomeView.Family, side.value)

        open.value = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        runCurrent()
        assertEquals(HomeView.Me, side.value)

        open.value = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
        runCurrent()
        assertEquals(HomeView.Me, side.value)
        // Back in rupees the person may choose Family again; nothing takes it back.
        side.value = HomeView.Family
        open.value = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD", "EUR"))
        runCurrent()
        assertEquals(HomeView.Family, side.value)
    }

    /**
     * 1.0.0 part G5 (questions.md CL-6, R5 app-wide): the Family side chosen while another currency stays open (a saved
     * side, a link) goes back to Me at once; Home never shows a dollar Family.
     */
    @Test fun aFamilySideChosenWhileAnotherCurrencyIsOpenGoesBackToMe() = runTest {
        val open = MutableStateFlow(OpenCurrency("USD", setOf(Expense.INR, "USD")))
        val side = MutableStateFlow(HomeView.Me)
        backgroundScope.launch { CurrencySwitch.keepHomeOnMeOutsideRupees(open, side) }
        runCurrent()
        side.value = HomeView.Family
        runCurrent()
        assertEquals(HomeView.Me, side.value)
        // A link to the family switches to rupees first: its Family side stays.
        open.value = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
        side.value = HomeView.Family
        runCurrent()
        assertEquals(HomeView.Family, side.value)
    }

    /** spec-G.md b5 (G 199): the switched bar goes on any other switch, and stays while the currency it names is open. */
    @Test fun theSwitchedBarGoesOnAnotherSwitch() = runTest {
        val open = MutableStateFlow(OpenCurrency("USD", setOf(Expense.INR, "USD")))
        val bar = SwitchedByLink()
        backgroundScope.launch { CurrencySwitch.endSwitchedBarOnAnotherSwitch(open, bar) }
        runCurrent()

        open.value = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
        bar.switched(previous = "USD", shown = Expense.INR, by = SwitchedBy.Payment)
        runCurrent()
        assertEquals(SwitchedBar(Expense.INR, "USD", SwitchedBy.Payment), bar.current.value)

        open.value = OpenCurrency("USD", setOf(Expense.INR, "USD"))
        runCurrent()
        assertEquals(null, bar.current.value)
    }

    /** [SwitchedByLink]: a link that changed nothing shows no bar; Home ends only the bar it showed, not a newer one. */
    @Test fun theSwitchedBarIsOnlyForARealSwitchAndHomeEndsOnlyItsOwn() {
        val bar = SwitchedByLink()
        bar.switched(previous = Expense.INR, shown = Expense.INR, by = SwitchedBy.Groups)
        assertEquals(null, bar.current.value)

        bar.switched(previous = "USD", shown = Expense.INR, by = SwitchedBy.Groups)
        val shown = bar.current.value!!
        bar.switched(previous = "EUR", shown = Expense.INR, by = SwitchedBy.Family)
        bar.end(shown)
        assertEquals(SwitchedBar(Expense.INR, "EUR", SwitchedBy.Family), bar.current.value)
        bar.end(bar.current.value!!)
        assertEquals(null, bar.current.value)
    }
}
