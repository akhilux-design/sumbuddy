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
import com.expenses.app.data.repository.HeldReads
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSession
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_PRIYA
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.groups.data.StatsGroup
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.activity.ActivityContent
import com.expenses.app.ui.screens.activity.ActivityViewModel
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.home.HomeContent
import com.expenses.app.ui.screens.home.HomeUiState
import com.expenses.app.ui.screens.home.HomeViewModel
import com.expenses.app.ui.screens.lend.LentPersonUiState
import com.expenses.app.ui.screens.lend.LentPersonViewModel
import com.expenses.app.ui.screens.lend.LentUiState
import com.expenses.app.ui.screens.lend.LentViewModel
import com.expenses.app.ui.screens.month.MonthViewModel
import com.expenses.app.ui.screens.review.ReviewDecision
import com.expenses.app.ui.screens.review.ReviewPaymentsEvent
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.review.ReviewPaymentsViewModel
import com.expenses.app.ui.screens.stats.StatsCategoryDays
import com.expenses.app.ui.screens.stats.StatsCategoryViewModel
import com.expenses.app.ui.screens.stats.StatsExportFiles
import com.expenses.app.ui.screens.stats.StatsScope
import com.expenses.app.ui.screens.stats.StatsSources
import com.expenses.app.ui.screens.stats.StatsViewModel
import com.expenses.app.ui.screens.you.YouLent
import com.expenses.app.ui.screens.you.YouViewModel
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A screen is whole in one currency (1.0.0 part G; W9 review, BW9-1): what it shows comes from several reads, and when US
 * dollars are opened each of them answers at its own moment. Whichever answers last, the screen stays as it was in rupees
 * until all of them have, then is all in dollars: never a card, a list or a total of one currency under the Tag of the
 * other. Each test holds back one read after another ([HeldReads]) and looks at the screen once the others answered.
 *
 * Rupees and US dollars are added. In rupees: BigBasket ₹900 added, Amma ₹50,000 salary, Swiggy ₹180 and Zomato ₹300 wait, Rahul
 * owes ₹7,000. In dollars: Apple $2.99 added, Upwork $80 salary, Netflix $12.99 and Starbucks $6.40 wait, Sam owes $50.
 *
 * The same holds for a screen left in rupees and back in dollars (W14, CL-14): its ViewModel lives on, and what it kept is
 * whole, but whole in rupees. Review payments' route is tested over the app's navigation in ReviewReopenedInAnotherCurrencyTest.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WholeInOneCurrencyTest {
    private val test = TestDatabase()
    private val loans = test.loans
    private val reads = HeldReads(test.db.expenseDao())

    /** What the screens read; the tests write through [test]'s own. */
    private val expenses = reads.repository(test.db)
    private val viewModels = ClearedViewModels()
    private val folder: File = Files.createTempDirectory("whole-in-one-currency").toFile()
    private val rupees = OpenCurrency(Expense.INR, setOf(Expense.INR, "USD"))
    private val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD"))
    private val open = MutableStateFlow(rupees)
    private val main = StandardTestDispatcher()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private suspend fun waiting(amountMinor: Long, currency: String, payee: String, at: Instant): Long = test.expenses.insert(
        Expense(
            amountMinor = amountMinor, currency = currency, direction = Direction.DEBIT, counterparty = payee, category = Category.FOOD,
            occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.CARD, smsReceivedAt = at,
        ),
    )

    private val ids = mutableMapOf<String, Long>()

    private suspend fun payments() {
        test.expenses.addManual(90_000, "BigBasket", Category.GROCERIES, nov(5))
        test.expenses.addManual(5_000_000, "Amma", Category.SALARY, nov(4), direction = Direction.CREDIT)
        test.expenses.addManual(299, "Apple", Category.FUN, nov(6), currency = "USD")
        test.expenses.addManual(8_000, "Upwork", Category.SALARY, nov(3), currency = "USD", direction = Direction.CREDIT)
        ids["Swiggy"] = waiting(18_000, Expense.INR, "Swiggy", nov(9))
        ids["Zomato"] = waiting(30_000, Expense.INR, "Zomato", nov(10))
        ids["Netflix"] = waiting(1_299, "USD", "Netflix", nov(11))
        ids["Starbucks"] = waiting(640, "USD", "Starbucks", nov(12))
        loans.addLoan(PersonChoice.Typed("Rahul"), 700_000, LocalDate.of(2026, 11, 2), null)
        loans.addLoan(PersonChoice.Typed("Sam"), 5_000, LocalDate.of(2026, 11, 2), null, currency = "USD")
    }

    private fun <T> TestScope.watch(state: StateFlow<T>) = backgroundScope.launch { state.collect {} }

    /**
     * Opens dollars, then rupees again, once for each of [late], the reads of this screen, with that one answering last.
     * Until it does, [state] is the very one it was in rupees; then it is [inDollars].
     */
    private suspend fun <T> TestScope.eachReadLast(
        state: StateFlow<T>,
        late: List<String>,
        switch: suspend (OpenCurrency) -> Unit = { open.value = it },
        inRupees: (T) -> Boolean,
        inDollars: (T) -> Boolean,
    ) {
        watch(state)
        for (last in late) {
            state.first(inRupees)
            runCurrent()
            val before = state.value
            reads.hold(last, "USD")
            switch(dollars)
            reads.answered(late - last, "USD")
            runCurrent()
            assertEquals("while $last are read", before, state.value)

            reads.release()
            state.first { it != before }
            assertTrue("once $last are read: ${state.value}", inDollars(state.value))
            switch(rupees)
        }
    }

    // ---- Review payments ----

    private lateinit var session: ReviewSessionStore

    private fun TestScope.review(): ReviewPaymentsViewModel {
        session = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        return viewModels.keep { ReviewPaymentsViewModel(expenses, TestClock, session, backgroundScope, openCurrency = open, loans = loans) }
    }

    private fun ReviewPaymentsUiState.card(payee: String, currency: String): Boolean =
        this is ReviewPaymentsUiState.Reviewing && card.payee == payee && card.currency == currency && this.currency == currency

    private suspend fun ReviewPaymentsViewModel.reviewing(payee: String, currency: String): ReviewPaymentsUiState.Reviewing =
        state.first { it.card(payee, currency) } as ReviewPaymentsUiState.Reviewing

    /** Two rupee payments and two dollar ones; Swiggy is added, so Zomato is "2 of 2" with Undo. */
    private suspend fun TestScope.zomatoIsSecond(): ReviewPaymentsViewModel {
        payments()
        val vm = review()
        watch(vm.state)
        vm.reviewing("Swiggy", Expense.INR)
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Swiggy"), ReviewDecision.Add))
        assertEquals(2, vm.reviewing("Zomato", Expense.INR).position)
        session.session.first { it.decisions.size == 1 }
        runCurrent()
        return vm
    }

    private suspend fun status(payee: String): ExpenseStatus = test.expenses.get(ids.getValue(payee))!!.status

    @Test fun reviewPaymentsIsWhole() = runTest {
        payments()
        eachReadLast(
            review().state, listOf(HeldReads.WAITING, HeldReads.SPENT),
            inRupees = { it.card("Swiggy", Expense.INR) },
            inDollars = { it.card("Netflix", "USD") },
        )
    }

    /** The dollar payments are read last: the rupee card is still the rupee run's, and so is what is tapped on it. */
    @Test fun aCardTappedBeforeTheNewPaymentsAreReadIsDecidedInItsOwnRun() = runTest {
        val vm = zomatoIsSecond()
        reads.hold(HeldReads.WAITING, "USD")
        open.value = dollars
        reads.answered(listOf(HeldReads.SPENT), "USD")
        runCurrent()
        assertTrue(vm.state.value.card("Zomato", Expense.INR))
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Zomato"), ReviewDecision.Add))
        test.expenses.observe(ids.getValue("Zomato")).first { it?.expense?.status == ExpenseStatus.ADDED }

        reads.release()
        assertTheDollarRunIsNew(vm)
    }

    /** The dollar payments are read and their total is not: the rupee run is over, and [before] is still drawn. */
    private suspend fun TestScope.theRunEnds(vm: ReviewPaymentsViewModel, before: ReviewPaymentsUiState) {
        reads.hold(HeldReads.SPENT, "USD")
        open.value = dollars
        reads.answered(listOf(HeldReads.WAITING), "USD")
        runCurrent()
        assertEquals(before, vm.state.value)
    }

    private suspend fun becomes(payee: String, status: ExpenseStatus) {
        test.expenses.observe(ids.getValue(payee)).first { it?.expense?.status == status }
    }

    private suspend fun assertStillWaiting(vararg payees: String) =
        assertEquals(payees.associateWith { ExpenseStatus.DETECTED }, payees.associateWith { status(it) })

    /** The rupee card is still drawn, so Add on it adds it (it flies out as any other), and the dollar run does not count it. */
    @Test fun aCardAddedAfterItsRunEndedIsAddedAndNotCounted() = runTest {
        val vm = zomatoIsSecond()
        theRunEnds(vm, vm.state.value)
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Zomato"), ReviewDecision.Add))
        becomes("Zomato", ExpenseStatus.ADDED)

        reads.release()
        assertTheDollarRunIsNew(vm)
        assertEquals(ExpenseStatus.ADDED, status("Zomato"))
        assertStillWaiting("Netflix", "Starbucks")
    }

    /** The frame it takes to draw the dollar card, a tap is still one on the rupee card. */
    @Test fun aCardIgnoredAsTheNewOneComesIsIgnoredAndNotCounted() = runTest {
        val vm = zomatoIsSecond()
        open.value = dollars
        vm.reviewing("Netflix", "USD")
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Zomato"), ReviewDecision.Ignore))
        becomes("Zomato", ExpenseStatus.IGNORED)
        assertTheDollarRunIsNew(vm)
        assertStillWaiting("Netflix", "Starbucks")
    }

    /** What only marks a payment for the run, or changes the run, does nothing once the run is over. */
    @Test fun aRunThatEndedTakesNothingMore() = runTest {
        val vm = zomatoIsSecond()
        theRunEnds(vm, vm.state.value)
        listOf(
            ReviewPaymentsEvent.Split(ids.getValue("Zomato")),
            ReviewPaymentsEvent.Lend(ids.getValue("Zomato")),
            ReviewPaymentsEvent.Undo,
            // No sheet of the dollar payments opens by it once they are drawn.
            ReviewPaymentsEvent.OpenAddAll,
        ).forEach(vm::onEvent)
        runCurrent()

        reads.release()
        assertTheDollarRunIsNew(vm)
        assertEquals(ExpenseStatus.ADDED, status("Swiggy"))
        assertStillWaiting("Zomato")
    }

    /** Swiggy added, then the Add all sheet for the one rupee payment left. */
    private suspend fun addAllIsOpen(vm: ReviewPaymentsViewModel): ReviewPaymentsUiState.Reviewing {
        vm.onEvent(ReviewPaymentsEvent.OpenAddAll)
        val sheet = vm.state.first { it is ReviewPaymentsUiState.Reviewing && it.addAll != null } as ReviewPaymentsUiState.Reviewing
        assertEquals(1 to 30_000L, sheet.addAll!!.count to sheet.addAll!!.totalMinor)
        return sheet
    }

    /** Add all confirmed while the dollar payments come in adds what its sheet summed up: never those. */
    @Test fun addAllAddsNothingOfTheCurrencyJustOpened() = runTest {
        val vm = zomatoIsSecond()
        theRunEnds(vm, addAllIsOpen(vm))
        vm.onEvent(ReviewPaymentsEvent.ConfirmAddAll)
        becomes("Zomato", ExpenseStatus.ADDED)

        reads.release()
        assertTheDollarRunIsNew(vm)
        assertStillWaiting("Netflix", "Starbucks")
    }

    /** Confirmed once the dollar cards are there (the sheet is leaving), Add all adds nothing. */
    @Test fun addAllConfirmedAfterTheNewCardsCameAddsNothing() = runTest {
        val vm = zomatoIsSecond()
        addAllIsOpen(vm)
        open.value = dollars
        vm.reviewing("Netflix", "USD")
        vm.onEvent(ReviewPaymentsEvent.ConfirmAddAll)
        assertTheDollarRunIsNew(vm)
        // Every write before this one has ended once it has.
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Netflix"), ReviewDecision.Add))
        becomes("Netflix", ExpenseStatus.ADDED)
        assertStillWaiting("Zomato", "Starbucks")
    }

    @Test fun allSortedStaysWhileTheNewCardsAreRead() = runTest { allSortedStaysWhile(HeldReads.WAITING, answered = HeldReads.SPENT) }

    @Test fun allSortedStaysWhileTheNewTotalIsRead() = runTest { allSortedStaysWhile(HeldReads.SPENT, answered = HeldReads.WAITING) }

    /** All sorted in rupees, then dollars opened: the dollar cards come in its place, never "nothing to review". */
    private suspend fun TestScope.allSortedStaysWhile(last: String, answered: String) {
        val vm = zomatoIsSecond()
        vm.onEvent(ReviewPaymentsEvent.Decide(ids.getValue("Zomato"), ReviewDecision.Add))
        // BigBasket, Swiggy and Zomato: the month's total has both payments just added.
        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted && it.monthTotalMinor == 138_000L }
        session.session.first { it.sorted }
        runCurrent()
        reads.hold(last, "USD")
        open.value = dollars
        reads.answered(listOf(answered), "USD")
        runCurrent()
        assertEquals(sorted, vm.state.value)

        reads.release()
        assertTheDollarRunIsNew(vm)
    }

    /** "1 of 2" with no Undo and nothing kept: no rupee payment is counted in it, and none comes back under its Tag. */
    private suspend fun TestScope.assertTheDollarRunIsNew(vm: ReviewPaymentsViewModel) {
        val netflix = vm.reviewing("Netflix", "USD")
        assertEquals(1 to 2, netflix.position to netflix.total)
        assertFalse(netflix.canUndo)
        assertEquals(null, netflix.addAll)
        vm.onEvent(ReviewPaymentsEvent.Undo)
        runCurrent()
        assertEquals(netflix, vm.state.value)
        assertEquals(ReviewSession(), session.session.first { it.decisions.isEmpty() })
    }

    // ---- The tabs ----

    private suspend fun TestScope.settings(): SettingsRepository =
        SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
            .also { it.setCurrencies(setOf("USD")) }

    private val env by lazy { GroupsTestEnv() }

    private fun home(settings: SettingsRepository): HomeViewModel = viewModels.keep {
        HomeViewModel(
            expenses, settings, TestClock, env.groups, flowOf(AuthState.SignedIn(ME_USER, "Arjun")), flowOf(true), env.family,
            lendSummary = { currency -> reads.of(LENT, currency, loans.observeLendSummary(currency)) },
            borrowedOpen = { currency -> reads.of(BORROWED, currency, loans.observeBorrowedOpen(currency)) },
        )
    }

    private val homeReads = listOf(
        HeldReads.WAITING, HeldReads.LATEST, HeldReads.LATEST_SET_ASIDE, HeldReads.ADDED, HeldReads.SPENT, HeldReads.INCOME, LENT, BORROWED,
    )

    private fun homeTest(body: suspend TestScope.() -> Unit) = runTest {
        try {
            body()
        } finally {
            viewModels.clearInTest()
            env.close()
        }
    }

    private fun HomeUiState?.isInRupees() = isIn(Expense.INR, spent = 90_000, card = "Swiggy", latest = "BigBasket", owed = 700_000)

    private fun HomeUiState?.isInDollars() = isIn("USD", spent = 299, card = "Netflix", latest = "Apple", owed = 5_000)

    @Test fun homeIsWhole() = homeTest {
        payments()
        val settings = settings()
        eachReadLast(
            home(settings).state, homeReads, switch = { settings.setCurrentCurrency(it.code) },
            inRupees = { it.isInRupees() }, inDollars = { it.isInDollars() },
        )
    }

    /**
     * Dollars opened on You, and Home back after its reads stopped (5 s): what it kept is all in rupees, so the tab, which
     * waits for a state in the open currency, draws nothing of it under the dollar Tag.
     */
    @Test fun homeComesBackWhole() = homeComesBackWholeAfter(6_000)

    /**
     * The same after what those reads keep for them has stopped as well (5 s more): before, the payments that waited in
     * rupees were still there then, and Home drew the rupee card under the dollar total until the dollar ones were read.
     */
    @Test fun homeComesBackWholeAfterAWhile() = homeComesBackWholeAfter(12_000)

    private fun homeComesBackWholeAfter(away: Long) = homeTest {
        payments()
        val settings = settings()
        val vm = home(settings)
        for (last in homeReads) {
            settings.setCurrentCurrency(Expense.INR)
            val shown = watch(vm.state)
            vm.state.first { it.isInRupees() }
            runCurrent()
            val before = vm.state.value
            shown.cancel()
            advanceTimeBy(away)
            settings.setCurrentCurrency("USD")
            reads.hold(last, "USD")
            val back = watch(vm.state)
            reads.answered(homeReads - last, "USD")
            runCurrent()
            assertEquals("while $last are read", before, vm.state.value)
            reads.release()
            assertTrue("once $last are read", vm.state.first { it != before }.isInDollars())
            back.cancel()
            advanceTimeBy(away)
        }
    }

    /**
     * The group a payee was split with last time is read once the card is: until Swiggy's is, its card names none, never
     * Netflix's, whose dollar card was there before (which names none itself: splits are in rupees).
     */
    @Test fun theLastSplitGroupIsOfTheCardShown() = homeTest {
        payments()
        env.seedGroup(G1)
        env.groups.splitPayment(
            env.smsPayment(45_000, "Netflix"), G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null, M_PRIYA to null),
            rememberRule = true, auto = false,
        )
        val settings = settings()
        settings.setCurrentCurrency("USD")
        val vm = home(settings)
        watch(vm.state)
        vm.state.first { it.isInDollars() }
        assertEquals("Flat 302", env.groups.observeGroup(env.groups.splitRuleFor("Netflix").first()!!.groupId).first()!!.name)
        runCurrent()
        // A transaction left open keeps every read of the groups waiting.
        val open = CompletableDeferred<Unit>()
        val end = CompletableDeferred<Unit>()
        val transaction = backgroundScope.launch { env.transactions.run { open.complete(Unit).also { end.await() } } }
        open.await()
        settings.setCurrentCurrency(Expense.INR)
        val card = (vm.state.first { it.isInRupees() }!!.content as HomeContent.Tracking).detected!!
        assertEquals("Swiggy" to null, card.merchant to card.lastSplitWith)
        end.complete(Unit)
        transaction.join()
    }

    private fun HomeUiState?.isIn(currency: String, spent: Long, card: String, latest: String, owed: Long): Boolean {
        val tracking = this?.content as? HomeContent.Tracking ?: return false
        return this.currency == currency && spentMinor == spent && tracking.detected?.merchant == card &&
            tracking.latest.first().title == latest && lent?.stillOutMinor == owed && waitingElsewhere != null
    }

    @Test fun activityIsWhole() = runTest {
        payments()
        val vm = viewModels.keep {
            ActivityViewModel(expenses, test.reviews, TestClock, compute = Dispatchers.Main, openCurrency = open)
        }
        fun payees(content: ActivityContent) = (content as ActivityContent.Days).days.flatMap { day -> day.items.map { it.title } }.toSet()
        eachReadLast(
            vm.state,
            listOf(HeldReads.LATEST, HeldReads.LATEST_SET_ASIDE, HeldReads.IGNORED, HeldReads.ADDED, HeldReads.SPENT, HeldReads.INCOME),
            inRupees = {
                it != null && it.currency == Expense.INR && it.spentPaise == 90_000L && payees(it.content) == setOf("BigBasket", "Amma")
            },
            inDollars = { it != null && it.currency == "USD" && it.spentPaise == 299L && payees(it.content) == setOf("Apple", "Upwork") },
        )
    }

    @Test fun youIsWhole() = runTest {
        payments()
        val settings = settings()
        val vm = viewModels.keep {
            YouViewModel(
                settings, test.accounts, test.readSms, TestClock, flowOf(AuthState.SignedOut),
                lendSummary = { currency -> reads.of(LENT, currency, loans.observeLendSummary(currency)) },
            )
        }
        watch(vm.state)
        val before = vm.state.first { it?.lent == YouLent.StillOut(700_000, currency = Expense.INR) }!!
        assertEquals(Expense.INR, before.currency)
        reads.hold(LENT, "USD")
        settings.setCurrentCurrency("USD")
        // The rows stay; only the tick of the leaving Currency sheet has the choice as soon as the settings do (BW8-2).
        val ticked = vm.state.first { it != before }
        assertEquals(before.copy(openCurrency = "USD"), ticked)
        runCurrent()
        assertEquals(ticked, vm.state.value)
        reads.release()
        val after = vm.state.first { it != ticked }!!
        assertEquals("USD" to YouLent.StillOut(5_000, currency = "USD"), after.currency to after.lent)
    }

    // ---- Your month, Statistics, Lent and borrowed ----

    @Test fun yourMonthIsWhole() = runTest {
        payments()
        // Rupees go back to October, dollars only to November: Previous is there in rupees alone.
        test.expenses.addManual(12_000, "Metro", Category.TRAVEL, nov(1).minus(Duration.ofDays(10)))
        val vm = viewModels.keep { MonthViewModel(SavedStateHandle(), november, expenses, TestClock, openCurrency = open) }
        eachReadLast(
            vm.state,
            listOf(
                HeldReads.FIRST_DAY, HeldReads.ADDED, HeldReads.SET_ASIDE, HeldReads.SPENT, HeldReads.CATEGORIES, HeldReads.NOT_COUNTED,
                HeldReads.INCOME_TOTALS,
            ),
            inRupees = { it != null && it.currency == Expense.INR && it.spentMinor == 90_000L && it.canGoPrevious },
            inDollars = { it != null && it.currency == "USD" && it.spentMinor == 299L && !it.canGoPrevious },
        )
    }

    private fun statistics(groups: List<StatsGroup> = emptyList()) = StatsSources(
        personal = expenses::observeAddedBetween,
        firstPersonalDay = expenses::observeFirstAddedDay,
        accounts = test.accounts.observeAll(),
        splitLabels = flowOf(emptyMap()),
        groups = flowOf(groups),
        family = flowOf(null),
        familyRange = { _, _ -> flowOf(null) },
        firstFamilyDay = flowOf(null),
        group = { flowOf(null) },
        trackingStart = flowOf(null),
        findGroupExpenseRow = { null },
        openCurrency = open,
    )

    private fun statistics(scope: StatsScope, sources: StatsSources) = viewModels.keep {
        StatsViewModel(SavedStateHandle(), scope, november, sources, TestClock, flowOf(LocalDate.of(2026, 11, 16)), NoFiles, compute = Dispatchers.Main)
    }

    @Test fun statisticsIsWhole() = runTest {
        payments()
        eachReadLast(
            statistics(StatsScope.Me, statistics()).state,
            listOf(HeldReads.ADDED),
            inRupees = { it?.content?.totalMinor == 90_000L && it.currency == Expense.INR && it.earliest != null },
            inDollars = { it?.content?.totalMinor == 299L && it.currency == "USD" && it.content?.currency == "USD" },
        )
    }

    /** Statistics of a group: Me is what dollars show, and not before Me's dollars are read. */
    @Test fun statisticsOfAGroupIsWhole() = runTest {
        payments()
        val flat = StatsGroup("flat", "Flat 302", false, AvatarColor.Green)
        eachReadLast(
            statistics(StatsScope.Group("flat"), statistics(listOf(flat))).state,
            listOf(HeldReads.ADDED),
            inRupees = { it?.scopeName == "Flat 302" && it.currency == Expense.INR && it.choices.size == 2 },
            inDollars = { it?.scope == StatsScope.Me && it.choices.size == 1 && it.content?.totalMinor == 299L && it.currency == "USD" },
        )
    }

    @Test fun aCategoryOfStatisticsIsWhole() = runTest {
        payments()
        test.expenses.addManual(499, "Whole Foods", Category.GROCERIES, nov(7), currency = "USD")
        val vm = viewModels.keep {
            StatsCategoryViewModel(
                StatsScope.Me, november.atDay(1), november.atEndOfMonth(), Category.GROCERIES, null, flowOf(null), statistics(), TestClock,
                flowOf(LocalDate.of(2026, 11, 16)), compute = Dispatchers.Main,
            )
        }
        fun payees(days: StatsCategoryDays) = (days as StatsCategoryDays.Personal).days.flatMap { day -> day.items.map { it.title } }
        eachReadLast(
            vm.state,
            listOf(HeldReads.ADDED),
            inRupees = { it != null && it.currency == Expense.INR && it.totalMinor == 90_000L && payees(it.days) == listOf("BigBasket") },
            inDollars = { it != null && it.currency == "USD" && it.totalMinor == 499L && payees(it.days) == listOf("Whole Foods") },
        )
    }

    /** The list's own currency is the Tag's: the loans of one are never under the Tag of the other, nor its empty card. */
    @Test fun lentAndBorrowedSaysWhichCurrencyItWasReadIn() = runTest {
        test.loans.addLoan(PersonChoice.Typed("Rahul"), 700_000, LocalDate.of(2026, 11, 2), null)
        val vm = viewModels.keep { LentViewModel(loans, TestClock, openCurrency = open) }
        watch(vm.state)
        assertEquals(Expense.INR, (vm.state.first { it is LentUiState.Shown } as LentUiState.Shown).currency)
        open.value = dollars
        assertEquals(LentUiState.Empty(currency = "USD"), vm.state.first { it is LentUiState.Empty })
    }

    // ---- Left in one currency, back in another ----

    /**
     * A screen left in rupees for longer than its state is still read (5 s), its ViewModel kept: it was put away with its
     * tab when a notification, a link or the Add expense tile opened a screen over Home. Dollars are opened meanwhile.
     * Its route draws the state as it is, so the first one it is given back is the first it draws: [blank], as when it is
     * opened new, and then the dollars, never what was kept in rupees (W14, CL-14). [tag], the loading frame's, is in dollars
     * from that first frame.
     */
    private suspend fun <T> TestScope.comesBackInDollars(
        state: StateFlow<T>,
        blank: T,
        inRupees: (T) -> Boolean,
        inDollars: (T) -> Boolean,
        tag: StateFlow<String>? = null,
        switch: suspend (OpenCurrency) -> Unit = { open.value = it },
    ) {
        val tagged = tag?.let { watch(it) }
        leftFor(6_000, state, inRupees) { tagged?.cancel() }
        switch(dollars)
        runCurrent()
        if (tag != null) assertEquals("USD", tag.value)
        val drawn = drawnBack(state, inDollars)
        assertEquals(blank, drawn.first())
        assertTrue("drawn: $drawn", drawn.drop(1).all(inDollars))
    }

    /** Shows the screen until it is [inRupees], then leaves it for [millis]; [leaving] ends what else it watched. */
    private suspend fun <T> TestScope.leftFor(millis: Long, state: StateFlow<T>, inRupees: (T) -> Boolean, leaving: () -> Unit = {}) {
        val shown = watch(state)
        state.first(inRupees)
        runCurrent()
        shown.cancel()
        leaving()
        advanceTimeBy(millis)
    }

    /** Every state the screen draws from when it is back until it is [whole]. */
    private suspend fun <T> TestScope.drawnBack(state: StateFlow<T>, whole: (T) -> Boolean): List<T> {
        val drawn = mutableListOf<T>()
        val back = backgroundScope.launch { state.collect { drawn += it } }
        runCurrent()
        state.first(whole)
        runCurrent()
        back.cancel()
        return drawn
    }

    @Test fun reviewPaymentsComesBackInDollars() = runTest {
        payments()
        val vm = review()
        comesBackInDollars(
            vm.state, blank = ReviewPaymentsUiState.Loading, tag = vm.currency,
            inRupees = { it.card("Swiggy", Expense.INR) }, inDollars = { it.card("Netflix", "USD") },
        )
    }

    private fun yourMonth() = viewModels.keep { MonthViewModel(SavedStateHandle(), november, expenses, TestClock, openCurrency = open) }

    @Test fun yourMonthComesBackInDollars() = runTest {
        payments()
        comesBackInDollars(
            yourMonth().state, blank = null,
            inRupees = { it?.currency == Expense.INR && it.spentMinor == 90_000L }, inDollars = { it?.currency == "USD" && it.spentMinor == 299L },
        )
    }

    @Test fun statisticsComesBackInDollars() = runTest {
        payments()
        comesBackInDollars(
            statistics(StatsScope.Me, statistics()).state, blank = null,
            // The first day is read on its own, after the figures: left before it came, that read would still run when the
            // reads stop, and what was kept goes only once it has ended.
            inRupees = { it?.content?.totalMinor == 90_000L && it.currency == Expense.INR && it.earliest != null },
            // Its first frame has no figures yet, as when it is opened new.
            inDollars = { it?.currency == "USD" && it.content?.totalMinor in setOf(null, 299L) },
        )
    }

    private fun category(scope: StatsScope, sources: StatsSources) = viewModels.keep {
        StatsCategoryViewModel(
            scope, november.atDay(1), november.atEndOfMonth(), Category.GROCERIES, null, flowOf(null), sources, TestClock,
            flowOf(LocalDate.of(2026, 11, 16)), compute = Dispatchers.Main,
        )
    }

    @Test fun aCategoryOfStatisticsComesBackInDollars() = runTest {
        payments()
        test.expenses.addManual(499, "Whole Foods", Category.GROCERIES, nov(7), currency = "USD")
        comesBackInDollars(
            category(StatsScope.Me, statistics()).state, blank = null,
            inRupees = { it?.currency == Expense.INR && it.totalMinor == 90_000L }, inDollars = { it?.currency == "USD" && it.totalMinor == 499L },
        )
    }

    @Test fun lentAndBorrowedComesBackInDollars() = runTest {
        payments()
        val vm = viewModels.keep { LentViewModel(loans, TestClock, openCurrency = open) }
        comesBackInDollars(
            vm.state, blank = LentUiState.Loading, tag = vm.currency,
            inRupees = { it is LentUiState.Shown && it.stillOutMinor == 700_000L && it.currency == Expense.INR },
            inDollars = { it is LentUiState.Shown && it.stillOutMinor == 5_000L && it.currency == "USD" },
        )
    }

    /** Rahul owes in both currencies: his rupee loans, and what "Remind Rahul" would send, are not there in dollars. */
    @Test fun onePersonsLoansComeBackInDollars() = runTest {
        payments()
        val rahul = loans.observePeople().first().single().person.id
        loans.addLoan(PersonChoice.Existing(rahul), 2_000, LocalDate.of(2026, 11, 3), null, currency = "USD")
        comesBackInDollars(
            viewModels.keep { LentPersonViewModel(rahul, loans, TestClock, open) }.state, blank = LentPersonUiState.Loading,
            inRupees = { it is LentPersonUiState.Shown && it.lent?.outMinor == 700_000L && it.currency == Expense.INR },
            inDollars = { it is LentPersonUiState.Shown && it.lent?.outMinor == 2_000L && it.currency == "USD" },
        )
    }

    /** You is a tab: a dollar payment's notification opens dollars while it is away. */
    @Test fun youComesBackInDollars() = runTest {
        payments()
        val settings = settings()
        val vm = viewModels.keep {
            YouViewModel(settings, test.accounts, test.readSms, TestClock, flowOf(AuthState.SignedOut), lendSummary = loans::observeLendSummary)
        }
        comesBackInDollars(
            vm.state, blank = null, switch = { settings.setCurrentCurrency(it.code) },
            inRupees = { it?.currency == Expense.INR && it.lent == YouLent.StillOut(700_000, currency = Expense.INR) },
            inDollars = { it?.currency == "USD" && it.lent == YouLent.StillOut(5_000, currency = "USD") },
        )
    }

    /**
     * The Currency sheet on You, opened again after a dollar payment's link: never the tick on rupees, with Remove on the
     * dollars that are open.
     */
    @Test fun theCurrencySheetComesBackInDollars() = runTest {
        payments()
        val settings = settings()
        val currencies = CurrencyRepository(settings, test.db.currencyDao(), test.expenses, loans, RoomTransactionRunner(test.db))
        fun CurrencySheetUiState?.isTickedOn(code: String): Boolean = this?.open == code &&
            items == listOf(
                CurrencySheetItem.Currency(Expense.INR, 90_000, selected = code == Expense.INR, removable = false, hasIncome = true),
                CurrencySheetItem.Currency("USD", 299, selected = code == "USD", removable = code != "USD", hasIncome = true),
            )
        comesBackInDollars(
            viewModels.keep { CurrencyViewModel(currencies, flowOf(november)) }.state, blank = null,
            switch = { settings.setCurrentCurrency(it.code) },
            inRupees = { it.isTickedOn(Expense.INR) }, inDollars = { it.isTickedOn("USD") },
        )
    }

    /**
     * Rahul owes nothing in dollars, opened soon after his page was left: it is gone, which closes it. Back in rupees it is
     * read again first, so it is not closed by what was kept.
     */
    @Test fun aPersonGoneInDollarsIsReadAgainInRupees() = runTest {
        payments()
        val rahul = loans.observePeople().first().single { it.person.name == "Rahul" }.person.id
        val state = viewModels.keep { LentPersonViewModel(rahul, loans, TestClock, open) }.state
        fun LentPersonUiState.isInRupees() = this is LentPersonUiState.Shown && lent?.outMinor == 700_000L && currency == Expense.INR
        leftFor(1_000, state, inRupees = { it.isInRupees() })
        open.value = dollars
        state.first { it == LentPersonUiState.Gone }
        advanceTimeBy(6_000)
        open.value = rupees
        runCurrent()
        val drawn = drawnBack(state) { it.isInRupees() }
        assertEquals(LentPersonUiState.Loading, drawn.first())
        assertTrue("drawn: $drawn", drawn.drop(1).all { it.isInRupees() })
    }

    /**
     * The same with no switch: both rupee payments are added elsewhere soon after Review payments was left, then another
     * one comes. "Nothing waiting" closes the screen, so it is not what it comes back with.
     */
    @Test fun nothingWaitingIsReadAgainInTheSameCurrency() = runTest {
        payments()
        val state = review().state
        leftFor(1_000, state, inRupees = { it.card("Swiggy", Expense.INR) })
        test.expenses.addWaiting(listOf(ids.getValue("Swiggy"), ids.getValue("Zomato")))
        state.first { it == ReviewPaymentsUiState.NothingWaiting }
        advanceTimeBy(6_000)
        waiting(4_000, Expense.INR, "Metro", nov(13))
        val drawn = drawnBack(state) { it.card("Metro", Expense.INR) }
        assertEquals(ReviewPaymentsUiState.Loading, drawn.first())
        assertTrue("drawn: $drawn", drawn.drop(1).all { it.card("Metro", Expense.INR) })
    }

    /** Dollars opened and rupees again while it was away: what it kept went with the dollars, so it starts as when opened new. */
    @Test fun aSwitchThereAndBackStartsNew() = runTest {
        payments()
        val state = yourMonth().state
        leftFor(6_000, state, inRupees = { it?.currency == Expense.INR && it.spentMinor == 90_000L })
        open.value = dollars
        runCurrent()
        open.value = rupees
        runCurrent()
        assertEquals(listOf(null, 90_000L), drawnBack(state) { it != null }.map { it?.spentMinor })
    }

    /** Left just before its reads stop, dollars opened, and the dollar rows not read when they do: the rupees go too. */
    @Test fun aSwitchStillReadWhenTheReadsStopComesBackInDollars() = runTest {
        payments()
        val state = yourMonth().state
        leftFor(4_000, state, inRupees = { it?.currency == Expense.INR && it.spentMinor == 90_000L })
        reads.hold(HeldReads.ADDED, "USD")
        open.value = dollars
        advanceTimeBy(2_000)
        // The other dollar reads may be on the database's threads now: what was kept goes once they have ended.
        withContext(Dispatchers.IO) { withTimeoutOrNull(5_000) { while (state.value != null) delay(1) } }
        reads.release()
        val drawn = drawnBack(state) { it?.currency == "USD" }
        assertEquals(listOf(null, "USD"), drawn.map { it?.currency })
    }

    /** Dollars opened soon after it was left (a link's own switch), while it is still read: it is back in dollars at once. */
    @Test fun aSwitchReadBeforeTheReadsStopIsKept() = runTest {
        payments()
        val state = yourMonth().state
        leftFor(1_000, state, inRupees = { it?.currency == Expense.INR && it.spentMinor == 90_000L })
        open.value = dollars
        state.first { it?.currency == "USD" }
        advanceTimeBy(6_000)
        assertEquals(listOf("USD"), drawnBack(state) { it?.currency == "USD" }.map { it?.currency }.distinct())
    }

    /** With no other currency opened meanwhile a screen is back at once, however long it was away: no loading frame. */
    @Test fun inTheSameCurrencyAScreenIsBackAtOnce() = runTest {
        payments()
        val month = yourMonth().state
        leftFor(60_000, month, inRupees = { it?.currency == Expense.INR && it.spentMinor == 90_000L })
        assertEquals(listOf(90_000L), drawnBack(month) { it != null }.map { it?.spentMinor })
        val review = review().state
        leftFor(60_000, review, inRupees = { it.card("Swiggy", Expense.INR) })
        assertTrue(drawnBack(review) { it.card("Swiggy", Expense.INR) }.all { it.card("Swiggy", Expense.INR) })
    }

    /** A family's category is in rupees whatever is open: a switch leaves it as it is. */
    @Test fun aFamilysCategoryIsBackAtOnceInAnyCurrency() = runTest {
        val state = category(StatsScope.Family, statistics()).state
        leftFor(6_000, state, inRupees = { it != null })
        open.value = dollars
        runCurrent()
        assertEquals(listOf(Expense.INR), drawnBack(state) { it != null }.map { it?.currency })
    }

    /** Statistics writes no file here. */
    private object NoFiles : StatsExportFiles {
        override val filePrefix = "sumbuddy"
        override val savesStraightToDownloads = true

        override fun words() = error("no file is written")

        override suspend fun saveToDownloads(name: String, bytes: ByteArray) = error("no file is written")

        override suspend fun saveTo(uri: String, bytes: ByteArray) = error("no file is written")

        override suspend fun discard(uri: String) = error("no file is written")

        override suspend fun forSharing(name: String, bytes: ByteArray) = error("no file is written")
    }

    private companion object {
        const val LENT = "what is lent"
        const val BORROWED = "what is borrowed"
    }
}
