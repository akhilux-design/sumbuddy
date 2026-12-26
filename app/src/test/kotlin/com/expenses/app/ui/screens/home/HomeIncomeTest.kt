package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.spent
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.income.CountAsIncomeEvent
import com.expenses.app.ui.screens.income.CountAsIncomeUiState
import com.expenses.app.ui.screens.income.CountAsIncomeViewModel
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Income on Home (1.0.0 part I, S23; spec-I.md b3, b8, b11): the month's income on the spent card, on
 * the Me side only and apart from what was spent, and the question "Is this income?" with its answers, bars and Undo.
 * Today is Monday 16 Nov 2026. Every name is made up.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeIncomeTest {
    private val env = GroupsTestEnv()
    private val expenses get() = env.expenses
    private val folder: File = Files.createTempDirectory("home-income").toFile()
    private val viewModels = ClearedViewModels()
    private val homeView = MutableStateFlow(HomeView.Me)

    /** The waits the bars' time limit asked for, and the gate that ends them. */
    private val slept = CopyOnWriteArrayList<Long>()
    private val timeUp = Channel<Unit>(Channel.UNLIMITED)

    /** Every state Home showed, in order. */
    private val seen = CopyOnWriteArrayList<HomeUiState>()

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun CountAsIncomeViewModel.does(event: CountAsIncomeEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun HomeViewModel.does(event: HomeEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun TestScope.settings(mode: TrackingMode = TrackingMode.SMS): SettingsRepository = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    ).apply {
        setTrackingMode(mode)
        completeOnboarding()
    }

    /** Home, in front unless [covered]: then Android made it again under an open Count as income sheet. */
    private fun TestScope.home(settings: SettingsRepository, clock: Clock = env.clock, covered: Boolean = false): HomeViewModel {
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")), MutableStateFlow(true),
                env.family, homeView,
                undoTimeout = { BAR_MILLIS },
                sleep = { millis ->
                    // Only the bars' time: Home in front also counts how long its switched bar is seen.
                    if (millis != BAR_MILLIS) awaitCancellation()
                    slept += millis
                    timeUp.receive()
                },
            )
        }
        if (!covered) vm.onResumed()
        backgroundScope.launch { vm.state.collect { shown -> shown?.let(seen::add) } }
        return vm
    }

    private suspend fun HomeViewModel.shown(predicate: (HomeUiState) -> Boolean = { true }): HomeUiState =
        state.first { it != null && predicate(it) }!!

    /** Money in from a company by bank transfer, on the question list, as the readers leave it. */
    private suspend fun SettingsRepository.asked(
        amountMinor: Long = 1_200_000,
        payer: String = "Lumen Design Studio LLP",
        at: Instant = nov(16, 9, 5),
        accountId: Long? = null,
        currency: String = Expense.INR,
        app: String? = null,
    ): Long = expenses.moneyIn(amountMinor, at, payer, accountId = accountId, currency = currency, app = app).also { addIncomeAsk(it, at) }

    private suspend fun SettingsRepository.asks(): List<Long> = incomeAsks.first().map { it.expenseId }

    // ---- the spent card ----

    @Test fun theCardSaysTheMonthsIncomeAndSpentStaysWhatWasSpent() = runTest {
        expenses.spent(45_000)
        val vm = home(settings())
        val before = vm.shown { it.spentMinor == 45_000L }
        assertEquals(0L, before.incomeMinor)

        // November's salary and pocket money; October's salary, a plain credit and a deleted income do not count. What does not
        // count comes first: the sum waited for is then reached once, with all of it read, and never left again.
        expenses.ignore(expenses.moneyIn(50_000, nov(5), category = Category.GIFT))
        expenses.moneyIn(7_000_000, nov(1, 0).minusMillis(1), category = Category.SALARY)
        expenses.moneyIn(99_900, nov(4), payer = "Rahul Menon")
        expenses.moneyIn(8_500_000, nov(1, 10), category = Category.SALARY)
        expenses.moneyIn(200_050, nov(3), payer = "Mom", category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)

        val after = vm.shown { it.incomeMinor == 8_700_050L }
        assertEquals("what was spent does not move", 45_000L, after.spentMinor)
        expenses.spent(12_345)
        assertEquals(8_700_050L, vm.shown { it.spentMinor == 57_345L }.incomeMinor)
    }

    /** I 251 (b7, b12): LATEST lists the income as Income, by the rule the card's line is summed with; other money in stays "Not spending". */
    @Test fun latestListsAnIncomeAsIncomeAndOtherMoneyInAsMoneyIn() = runTest {
        val mom = expenses.moneyIn(200_000, nov(16, 9, 30), payer = "Mom", category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        val rahul = expenses.moneyIn(99_900, nov(16, 8), payer = "Rahul Menon")
        val vm = home(settings())
        val shown = vm.shown { it.incomeMinor == 200_000L && (it.content as? HomeContent.Tracking)?.latest?.size == 2 }
        val rows = (shown.content as HomeContent.Tracking).latest
        assertEquals(listOf<ActivityItemId>(ActivityItemId.Expense(mom), ActivityItemId.Expense(rahul)), rows.map { it.id })
        assertEquals(Category.POCKET_MONEY, (rows[0].detail as ActivityItemDetail.Income).category)
        assertTrue("${rows[1].detail}", rows[1].detail is ActivityItemDetail.MoneyIn)
    }

    @Test fun theFamilySideHasNoIncomeWithOrWithoutAFamily() = runTest {
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        env.familyPayment(234_000, day = 15)
        homeView.value = HomeView.Family
        val vm = home(settings())
        assertNull(vm.shown { it.view == HomeView.Family && it.spentMinor == 234_000L }.incomeMinor)

        env.seedFamily()
        assertNull(vm.shown { it.content is HomeContent.FamilyMonth }.incomeMinor)

        homeView.value = HomeView.Me
        assertEquals(8_500_000L, vm.shown { it.view == HomeView.Me }.incomeMinor)
    }

    @Test fun manualModeAndAFreshStartHaveTheLineToo() = runTest {
        val vm = home(settings(TrackingMode.MANUAL))
        assertEquals(0L, vm.shown { it.content is HomeContent.Manual }.incomeMinor)
        expenses.moneyIn(200_000, nov(3), payer = "Mom", category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        assertEquals(200_000L, vm.shown { it.incomeMinor != 0L }.incomeMinor)
    }

    @Test fun anotherCurrencySaysItsOwnIncome() = runTest {
        val settings = settings()
        settings.setCurrencies(setOf("INR", "USD"))
        settings.setCurrentCurrency("USD")
        expenses.moneyIn(8_500_000, category = Category.SALARY)
        expenses.moneyIn(120_000, nov(12), payer = "Harbor Labs", category = Category.OTHER_INCOME, currency = "USD")
        val vm = home(settings)
        assertEquals(120_000L, vm.shown { it.currency == "USD" }.incomeMinor)
        settings.setCurrentCurrency("INR")
        assertEquals(8_500_000L, vm.shown { it.currency == "INR" }.incomeMinor)
    }

    // ---- the question ----

    @Test fun moneyInOnTheListIsAskedAboutTheNewestFirst() = runTest {
        val settings = settings()
        val icici = AccountRepository(env.db.accountDao(), env.transactions, env.clock)
            .findOrCreate("ICICI Bank", AccountType.BANK_ACCOUNT, "4521").account
        settings.asked(450_000, "Orbit Logistics Pvt Ltd", nov(15, 11, 20))
        val lumen = settings.asked(accountId = icici.id)
        val vm = home(settings)

        assertEquals(
            IncomeQuestion(lumen, "Lumen Design Studio LLP", 1_200_000, "4521", LocalDateTime.of(2026, 11, 16, 9, 5), moreAfter = 1),
            vm.shown { it.question != null }.question,
        )
        // Asking counts nothing.
        assertEquals(0L, vm.shown().incomeMinor)
        assertEquals(0L, vm.shown().spentMinor)
    }

    @Test fun paymentsComeFirst() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = home(settings)
        assertNull(vm.shown { it.content.detectedPayment?.id == swiggy }.question)

        // "Payment ignored" is in the place next, then the question.
        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        assertNull(vm.shown { it.ignored != null }.question)
        timeUp.send(Unit)
        assertEquals(lumen, vm.shown { it.question != null }.question?.id)

        // A payment that comes while Home asks takes its place back, and the question waits.
        val uber = env.smsPayment(30_000, "Uber")
        assertNull(vm.shown { it.content.detectedPayment?.id == uber }.question)
        assertEquals(listOf(lumen), settings.asks())
        assertTrue("card and question at once", seen.none { it.question != null && it.content.detectedPayment != null })
    }

    @Test fun onlyTheMeSideInRupeesAsks() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        expenses.moneyIn(120_000, nov(12), payer = "Harbor Labs", category = Category.OTHER_INCOME, currency = "USD")
        homeView.value = HomeView.Family
        val vm = home(settings)
        assertNull(vm.shown { it.view == HomeView.Family }.question)

        env.seedFamily()
        assertNull(vm.shown { it.content is HomeContent.FamilyMonth }.question)

        homeView.value = HomeView.Me
        assertEquals(lumen, vm.shown { it.view == HomeView.Me && it.question != null }.question?.id)
        settings.setCurrencies(setOf("INR", "USD"))
        settings.setCurrentCurrency("USD")
        assertNull(vm.shown { it.currency == "USD" }.question)
        assertTrue("asked on the Family side or in dollars", seen.none { it.question != null && (it.view == HomeView.Family || it.currency != "INR") })
        assertEquals(listOf(lumen), settings.asks())
    }

    /** SI3: the bank app's notification asks in manual mode while payment notifications are on, and the tip waits. */
    @Test fun manualModeAsksWhilePaymentNotificationsAreOn() = runTest {
        val settings = settings(TrackingMode.MANUAL)
        // The note about the banks' SMS would hold the tip back too.
        settings.dismissSmsCutNote()
        settings.asked(app = "com.snapwork.hdfc")
        val vm = home(settings)
        val off = vm.shown { it.content is HomeContent.Manual }
        assertNull(off.question)
        assertTrue((off.content as HomeContent.Manual).showTrackingTip)

        settings.setPaymentNotificationsOn(true, nov(14))
        val on = vm.shown { it.question != null }
        assertEquals(R.string.paynotif_app_hdfc, on.question?.app?.name)
        assertFalse((on.content as HomeContent.Manual).showTrackingTip)
    }

    /** BS21-3: whatever answered it, or made it uncountable, meanwhile: it is not shown, and leaves the list for good. */
    @Test fun aQuestionThatNoLongerStandsIsDropped() = runTest {
        val settings = settings()
        val accounts = AccountRepository(env.db.accountDao(), env.transactions, env.clock)
        val off = accounts.findOrCreate("ICICI Bank", AccountType.BANK_ACCOUNT, "0521").account
        val card = accounts.findOrCreate("HDFC Bank", AccountType.CREDIT_CARD, "8890").account
        settings.asked(1_300_000, "Orbit Logistics", nov(16, 10), accountId = off.id)
        accounts.setTracked(off.id, false)
        expenses.countAsIncome(settings.asked(1_400_000, "Counted Traders", nov(16, 11)), Category.OTHER_INCOME, everyTime = false)
        expenses.ignore(settings.asked(1_500_000, "Deleted Traders", nov(16, 12)))
        settings.asked(1_600_000, "Typed Traders", nov(14))
        expenses.addManual(1_600_000, "Client", Category.OTHER_INCOME, nov(16), direction = Direction.CREDIT)
        settings.asked(1_700_000, "Refund Traders", nov(16, 13), accountId = card.id)
        settings.asked(180_000, "Harbor Labs Inc", nov(16, 14), currency = "USD")
        expenses.answerNotIncome(expenses.moneyIn(100_000, nov(2), payer = "Known Traders"))
        settings.asked(1_800_000, "Known Traders", nov(16, 15))
        settings.addIncomeAsk(99_999, nov(16, 16))
        val lumen = settings.asked()

        val vm = home(settings)

        assertEquals(lumen, vm.shown { it.question != null }.question?.id)
        settings.incomeAsks.first { asks -> asks.map { it.expenseId } == listOf(lumen) }
        assertTrue("only Lumen is ever asked about", seen.mapNotNull { it.question }.all { it.id == lumen && it.moreAfter == 0 })
    }

    @Test fun countedOnItsOwnPageItLeavesHomeWithNoBar() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question != null }

        expenses.countAsIncome(lumen, Category.OTHER_INCOME, everyTime = false)

        vm.shown { it.question == null && it.incomeMinor == 1_200_000L }
        settings.incomeAsks.first { it.isEmpty() }
        assertTrue(seen.none { it.incomeBar != null })
    }

    /** It goes 30 days after it arrived, and is asked over the end of a month until then. */
    @Test fun itIsAskedForThirtyDaysAlsoAfterTheMonthEnds() = runTest {
        val settings = settings()
        val lumen = settings.asked(at = nov(29, 9))
        val december = home(settings, Clock.fixed(nov(29, 9).plusSeconds(29L * 86_400), TestZone))
        val shown = december.shown { it.question != null }
        assertEquals(12, shown.month.monthValue)
        assertEquals(LocalDateTime.of(2026, 11, 29, 9, 0), shown.question?.arrivedAt)

        val late = home(settings, Clock.fixed(nov(29, 9).plusSeconds(30L * 86_400 + 1), TestZone))
        assertNull(late.shown().question)
        assertEquals(listOf(lumen), settings.asks())
    }

    // ---- Not income ----

    @Test fun notIncomeKeepsItAsMoneyInAndNeverAsksAboutThePayerAgain() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val second = settings.asked(700_000, at = nov(15))
        val row = expenses.get(lumen)
        val vm = home(settings)
        vm.shown { it.question?.id == lumen }

        vm.does(HomeEvent.NotIncome(lumen))

        val shown = vm.shown { it.incomeBar != null }
        assertEquals(HomeIncomeBar.Kept(lumen, "Lumen Design Studio LLP"), shown.incomeBar)
        assertNull(shown.question)
        assertEquals(0L, shown.incomeMinor)
        settings.incomeAsks.first { asks -> asks.none { it.expenseId == lumen } }
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Lumen Design Studio LLP"))
        assertEquals("the money in is as it was", row, expenses.get(lumen))
        assertEquals(listOf(6_000L), slept.toList())

        // The bar's time is up: the payer's other one is dropped too, never asked about.
        timeUp.send(Unit)
        vm.shown { it.incomeBar == null }
        settings.incomeAsks.first { it.isEmpty() }
        assertTrue(seen.none { it.question?.id == second })
        assertTrue("bar and question at once", seen.none { it.question != null && it.incomeBar != null })
    }

    @Test fun undoAfterNotIncomeAsksAgainAndLeavesNoRule() = runTest {
        val settings = settings()
        val second = settings.asked(700_000, at = nov(15))
        val lumen = settings.asked()
        val vm = home(settings)
        val before = vm.shown { it.question?.moreAfter == 1 }.question
        vm.does(HomeEvent.NotIncome(lumen))
        vm.shown { it.incomeBar != null }
        settings.incomeAsks.first { asks -> asks.none { it.expenseId == lumen } }
        val sinceUndo = seen.size

        vm.does(HomeEvent.UndoIncome(lumen))

        // As it was: the same question, with the payer's other one still after it.
        assertEquals(before, vm.shown { it.question != null }.question)
        assertNull(vm.shown().incomeBar)
        assertNull(expenses.incomeRuleFor("Lumen Design Studio LLP"))
        assertEquals(listOf(lumen, second), settings.asks())
        assertEquals(nov(16, 9, 5), settings.incomeAsks.first().first().arrivedAt)
        seen.drop(sinceUndo).forEach { assertTrue("neither bar nor question, or both", (it.incomeBar == null) != (it.question == null)) }
    }

    @Test fun notIncomeOnAQuestionAnsweredMeanwhileChangesNothing() = runTest {
        val settings = settings()
        val second = settings.asked(700_000, at = nov(15))
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question?.id == lumen }
        // Counted while Home still shows the question (its page on another screen of the phone, or a bank's SMS).
        expenses.countAsIncome(lumen, Category.SALARY, everyTime = false)

        vm.does(HomeEvent.NotIncome(lumen))

        settings.incomeAsks.first { asks -> asks.map { it.expenseId } == listOf(second) }
        // Nothing was said about the payer, so what else they sent is asked about.
        assertEquals(second, vm.shown { it.incomeBar == null && it.question?.id != lumen && it.question != null && it.incomeMinor == 1_200_000L }.question?.id)
        assertEquals(Category.SALARY, expenses.get(lumen)?.category)
        assertNull(expenses.incomeRuleFor("Lumen Design Studio LLP"))
    }

    // ---- Income ----

    /** What the Count as income sheet does with [id], and the text it hands to Home. */
    private suspend fun SettingsRepository.countedOnTheSheet(id: Long, everyTime: Boolean = true): String {
        val askedAt = incomeAsks.first().firstOrNull { it.expenseId == id }?.arrivedAt
        val before = expenses.countAsIncome(id, Category.OTHER_INCOME, everyTime)!!.copy(askedAt = askedAt)
        removeIncomeAsk(id)
        return before.encode()
    }

    @Test fun countedFromTheQuestionItSaysSoWithUndo() = runTest {
        val settings = settings()
        expenses.spent(45_000)
        val lumen = settings.asked()
        val vm = home(settings)
        val asked = vm.shown { it.question != null }.question
        vm.does(HomeEvent.CountIncome(lumen))
        assertEquals("opening the sheet answers nothing", listOf(lumen), settings.asks())

        val token = settings.countedOnTheSheet(lumen)
        // Behind the sheet the question stays until the sheet says it counted.
        assertEquals(asked, vm.shown { it.incomeMinor == 1_200_000L }.question)
        vm.onIncomeCounted(token)

        val counted = vm.shown { it.incomeBar != null }
        assertEquals(HomeIncomeBar.Counted(lumen, "Lumen Design Studio LLP", 1_200_000), counted.incomeBar)
        assertNull(counted.question)
        assertEquals(45_000L, counted.spentMinor)
        assertEquals(1_200_000L, expenses.income())

        vm.does(HomeEvent.UndoIncome(lumen))

        val undone = vm.shown { it.question != null && it.incomeMinor == 0L }
        assertEquals(asked, undone.question)
        assertNull(undone.incomeBar)
        assertEquals(45_000L, undone.spentMinor)
        assertEquals(Category.OTHER, expenses.get(lumen)?.category)
        assertNull(expenses.incomeRuleFor("Lumen Design Studio LLP"))
    }

    /** Not now on the sheet: Home is in front again and asks as before. */
    @Test fun closingTheSheetLeavesTheQuestion() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question != null }
        vm.does(HomeEvent.CountIncome(lumen))
        vm.onPaused()
        vm.onResumed()
        assertEquals(lumen, vm.shown().question?.id)

        // Gone meanwhile: nothing keeps it.
        expenses.ignore(lumen)
        vm.shown { it.question == null }
        settings.incomeAsks.first { it.isEmpty() }
    }

    // ---- the payer's other questions and Undo (W11 review, BW11-1) ----

    /** The real Count as income sheet counts [id], with "Every time" on as a company's transfer starts; what it hands over. */
    private suspend fun SettingsRepository.countedOnTheRealSheet(id: Long): String {
        val sheet = viewModels.keep {
            CountAsIncomeViewModel(
                expenseId = id, expenses = expenses, clock = env.clock, savedState = SavedStateHandle(),
                askedAt = { asked -> incomeAsks.first().firstOrNull { it.expenseId == asked }?.arrivedAt },
                forgetAsk = ::removeIncomeAsk,
            )
        }
        val start = sheet.state.first { it is CountAsIncomeUiState.Shown } as CountAsIncomeUiState.Shown
        assertTrue("Every time is on", start.everyTime)
        sheet.does(CountAsIncomeEvent.Count)
        return (sheet.state.first { it is CountAsIncomeUiState.Counted } as CountAsIncomeUiState.Counted).token
    }

    /** Waits a moment of real time, as the sheet leaves and Home reads again, and fails when [id] left the question list. */
    private suspend fun SettingsRepository.keeps(id: Long, whenever: String) {
        val left = withContext(Dispatchers.Default) {
            withTimeoutOrNull(300) { incomeAsks.first { asks -> asks.none { it.expenseId == id } } }
        }
        assertNull("the payer's other question was dropped $whenever", left)
    }

    @Test fun undoAfterEveryTimeOnTheSheetKeepsThePayersOtherQuestion() = runTest {
        val settings = settings()
        val second = settings.asked(700_000, at = nov(15))
        val lumen = settings.asked()
        val vm = home(settings)
        val before = vm.shown { it.question?.moreAfter == 1 }.question
        vm.does(HomeEvent.CountIncome(lumen))
        vm.onPaused()
        val token = settings.countedOnTheRealSheet(lumen)
        settings.keeps(second, "while the sheet was leaving")

        vm.onIncomeCounted(token)
        vm.onResumed()
        vm.shown { it.incomeBar != null }
        settings.keeps(second, "while the bar with Undo showed")
        vm.does(HomeEvent.UndoIncome(lumen))

        assertEquals(before, vm.shown { it.question != null }.question)
        assertEquals(listOf(lumen, second), settings.asks())
        assertNull(expenses.incomeRuleFor("Lumen Design Studio LLP"))
    }

    /** Without Undo the rule stands: once the bar's time is up, the payer's other question goes for good. */
    @Test fun withoutUndoThePayersOtherQuestionGoesWithTheBar() = runTest {
        val settings = settings()
        settings.asked(700_000, at = nov(15))
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question != null }
        vm.does(HomeEvent.CountIncome(lumen))
        vm.onPaused()
        vm.onIncomeCounted(settings.countedOnTheRealSheet(lumen))
        vm.onResumed()
        vm.shown { it.incomeBar != null }

        timeUp.send(Unit)

        vm.shown { it.incomeBar == null }
        settings.incomeAsks.first { it.isEmpty() }
    }

    /** The app was stopped, or only left, with the sheet open: Home knows nothing of it until the count comes back. */
    @Test fun aSheetOpenWhenTheAppWasStoppedKeepsThePayersOtherQuestionToo() = runTest {
        val settings = settings()
        val second = settings.asked(700_000, at = nov(15))
        val lumen = settings.asked()
        val vm = home(settings, covered = true)
        vm.shown { it.question?.id == lumen }
        val token = settings.countedOnTheRealSheet(lumen)
        settings.keeps(second, "under the sheet")

        vm.onIncomeCounted(token)
        vm.onResumed()
        settings.keeps(second, "before the bar had its payer")
        vm.shown { it.incomeBar != null }
        vm.does(HomeEvent.UndoIncome(lumen))

        assertEquals(1, vm.shown { it.question != null }.question?.moreAfter)
        assertEquals(listOf(lumen, second), settings.asks())
    }

    /** Counted on the money in's page, whose own bar has Undo: Home, still read for a moment behind it, drops nothing. */
    @Test fun countingOnItsPageDropsNothingBeforeHomeIsBack() = runTest {
        val settings = settings()
        val second = settings.asked(700_000, at = nov(15))
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question?.moreAfter == 1 }
        vm.onPaused()
        settings.countedOnTheRealSheet(lumen)
        settings.keeps(second, "behind the page")

        // Not undone there: back on Home it goes, as the payer counts by itself now.
        vm.onResumed()
        settings.incomeAsks.first { it.isEmpty() }
    }

    /** Android stopped the app with the sheet open: a new Home still says what was counted, and still can undo it. */
    @Test fun theSheetsCountIsSaidAfterTheAppWasStopped() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val token = settings.countedOnTheSheet(lumen)
        val vm = home(settings, covered = true)

        vm.onIncomeCounted(token)
        vm.onResumed()

        assertEquals(HomeIncomeBar.Counted(lumen, "Lumen Design Studio LLP", 1_200_000), vm.shown { it.incomeBar != null }.incomeBar)
        vm.does(HomeEvent.UndoIncome(lumen))
        assertEquals(lumen, vm.shown { it.question != null }.question?.id)
        vm.onIncomeCounted("not a count")
        assertNull(vm.shown().incomeBar)
    }

    // ---- leaving, and Android stopping the app ----

    @Test fun anUnansweredQuestionOutlivesTheAppAndAnAnsweredOneDoesNot() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val orbit = settings.asked(450_000, "Orbit Logistics Pvt Ltd", nov(15))
        home(settings).shown { it.question?.id == lumen }

        val restarted = home(settings)
        restarted.shown { it.question?.id == lumen }
        restarted.does(HomeEvent.NotIncome(lumen))
        settings.incomeAsks.first { asks -> asks.none { it.expenseId == lumen } }

        val again = home(settings).shown { it.question != null }
        assertEquals(orbit, again.question?.id)
        assertEquals(0, again.question?.moreAfter)
        assertNull("bars do not come back", again.incomeBar)
    }

    @Test fun leavingHomeEndsTheBarAndKeepsTheAnswer() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question != null }
        vm.does(HomeEvent.NotIncome(lumen))
        vm.shown { it.incomeBar != null }
        settings.incomeAsks.first { it.isEmpty() }

        vm.onHomeLeft()

        vm.shown { it.incomeBar == null }
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Lumen Design Studio LLP"))
        vm.does(HomeEvent.UndoIncome(lumen))
        assertNotNull("an Undo with no bar does nothing", expenses.incomeRuleFor("Lumen Design Studio LLP"))
    }

    /** One place, one bar: the last thing done is what Undo takes back. */
    @Test fun ignoringAPaymentTakesTheIncomeBarsPlace() = runTest {
        val settings = settings()
        val lumen = settings.asked()
        val vm = home(settings)
        vm.shown { it.question != null }
        vm.does(HomeEvent.NotIncome(lumen))
        vm.shown { it.incomeBar != null }
        val swiggy = env.smsPayment(45_000, "Swiggy")
        // The payment's card is there at once, under the bar.
        assertNotNull(vm.shown { it.content.detectedPayment?.id == swiggy }.incomeBar)

        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))

        assertNull(vm.shown { it.ignored != null }.incomeBar)
        assertTrue(seen.none { it.ignored != null && it.incomeBar != null })
    }

    private companion object {
        /** How long a bar stays. */
        const val BAR_MILLIS = 6_000L
    }
}
