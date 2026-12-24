package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_PRIYA
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.currency.SwitchedBar
import com.expenses.app.ui.screens.currency.SwitchedBy
import com.expenses.app.ui.screens.currency.SwitchedByLink
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
 * Home in another currency than rupees (1.0.0 part G5, S17; build/keep/v1.0.0/spec-G.md b7, design G 194 to G 203): no
 * Me or Family toggle and the Me side (R5), no GROUPS, card bills or tip, the payment card without Split but with "Lent to
 * a friend" when the currency is added (questions.md CL-2), the card of a new currency, the line for payments waiting in
 * another currency (G 197, G 198) and the switched bar (G 199). Today is Monday 16 Nov 2026 (TestClock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeOtherCurrencyTest {
    private val env = GroupsTestEnv()
    private val folder: File = Files.createTempDirectory("home-other-currency").toFile()
    private val viewModels = ClearedViewModels()
    private val homeView = MutableStateFlow(HomeView.Me)
    private val link = SwitchedByLink()
    private var nextSms = 900L

    /** Ends the moment Home must stay in front before its switched bar counts as seen (HomeViewModel's 1.5 s). */
    private val seenMoment = CompletableDeferred<Unit>()

    /** One thread, as a phone's Main is: the test's own, so what the lists answer is drawn there, never beside the test. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    private fun TestScope.settings(): SettingsRepository =
        SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })

    private suspend fun SettingsRepository.open(code: String, added: Set<String> = setOf(code)) {
        setCurrencies(added - Expense.INR)
        setCurrentCurrency(code)
    }

    private fun TestScope.viewModel(settings: SettingsRepository): HomeViewModel {
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family, homeView,
                cardBills = { flowOf(HomeSamples.cardBills.cardBills) },
                sleep = { if (it == SWITCHED_BAR_SEEN_MILLIS) seenMoment.await() else delay(it) },
                switchedByLink = link,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun payment(currency: String, amountMinor: Long, status: ExpenseStatus = ExpenseStatus.DETECTED): Long =
        env.expenses.insert(
            Expense(
                amountMinor = amountMinor, currency = currency, direction = Direction.DEBIT, counterparty = "Netflix",
                category = Category.FUN, occurredAt = nov(16, 9), source = ExpenseSource.SMS, status = status,
                paidWith = PaidWith.CARD, smsId = nextSms++, smsReceivedAt = nov(16, 9), smsSender = "VM-ICICIB",
                originalMessage = "Spent",
            ),
        )

    /** Flat 302, and a ₹450 payment split equally three ways: the person is owed ₹300 (GROUPS' tiles in rupees). */
    private suspend fun splitInRupees() {
        env.seedGroup(G1)
        val payment = payment(Expense.INR, 45_000, ExpenseStatus.ADDED)
        env.groups.splitPayment(payment, G1, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null, M_PRIYA to null), rememberRule = false, auto = false)
    }

    /** G 196, R5: dollars open: Me whatever side was chosen, no toggle, no GROUPS tiles, no CARD BILLS; the rows in dollars. */
    @Test fun inDollarsHomeIsMeWithoutTheToggleGroupsOrCardBills() = runTest {
        homeView.value = HomeView.Family
        splitInRupees()
        payment("USD", 1_299, ExpenseStatus.ADDED)
        val settings = settings()
        settings.open("USD")
        val vm = viewModel(settings)

        val home = vm.state.first { it?.currency == "USD" && it.content is HomeContent.Tracking }!!
        assertEquals(HomeView.Me, home.view)
        assertFalse(home.showsSideToggle)
        assertEquals(1_299L, home.spentMinor)
        val tracking = home.content as HomeContent.Tracking
        assertNull(tracking.splitTotals)
        assertTrue(home.cardBills.isEmpty())
        assertEquals(listOf("USD"), tracking.latest.map { it.currency })
        assertTrue(tracking.latest.single().detail is ActivityItemDetail.Personal)
    }

    /** The same Home in rupees keeps the toggle, GROUPS and CARD BILLS (the rules above are about other currencies). */
    @Test fun inRupeesHomeKeepsTheToggleGroupsAndCardBills() = runTest {
        splitInRupees()
        val vm = viewModel(settings())
        val home = vm.state.first { (it?.content as? HomeContent.Tracking)?.splitTotals != null }!!
        assertTrue(home.showsSideToggle)
        assertTrue((home.content as HomeContent.Tracking).splitTotals != null)
        assertEquals(HomeSamples.cardBills.cardBills, home.cardBills)
    }

    /** G 195, CL-2: a dollar payment waits with dollars added: no Split (splits are in rupees), but "Lent to a friend". */
    @Test fun aDollarPaymentWaitingHasNoSplitButCanBeLent() = runTest {
        val netflix = payment("USD", 1_299)
        val settings = settings()
        settings.open("USD")
        val vm = viewModel(settings)
        val card = (vm.state.first { (it?.content as? HomeContent.Tracking)?.detected?.id == netflix }!!.content as HomeContent.Tracking).detected!!
        assertFalse(card.splittable)
        assertTrue(card.lendable)
        assertEquals("USD", card.currency)
    }

    /** G 194: dollars just added, nothing in them yet (rupee rows do not count): the card of a new currency, $0. */
    @Test fun nothingInANewCurrencyShowsItsCard() = runTest {
        payment(Expense.INR, 45_000, ExpenseStatus.ADDED)
        val settings = settings()
        settings.open("USD")
        val vm = viewModel(settings)
        val home = vm.state.first { it?.currency == "USD" }!!
        assertEquals(HomeContent.StartFresh, home.content)
        assertEquals(0L, home.spentMinor)
    }

    /** G 194 in manual mode: the same card, not the rupee tip (it offers SMS tracking, which reads rupees). */
    @Test fun nothingInANewCurrencyShowsItsCardInManualModeToo() = runTest {
        val settings = settings()
        settings.setTrackingMode(TrackingMode.MANUAL)
        settings.open("USD")
        val vm = viewModel(settings)
        assertEquals(HomeContent.StartFresh, vm.state.first { it?.currency == "USD" }!!.content)

        payment("USD", 1_299, ExpenseStatus.ADDED)
        val manual = vm.state.first { it?.content is HomeContent.Manual }!!.content as HomeContent.Manual
        assertFalse(manual.showTrackingTip)
    }

    /**
     * G 197: dollars open, two rupee payments wait (one of them in a currency that is not added, which waits with the
     * rupees): the line says so. G 198: rupees open, a dollar payment waits.
     */
    @Test fun paymentsWaitingInAnotherCurrencyAreCountedOnTheLine() = runTest {
        payment(Expense.INR, 45_000)
        payment("EUR", 2_000)
        payment("USD", 1_299, ExpenseStatus.ADDED)
        val settings = settings()
        settings.open("USD", added = setOf(Expense.INR, "USD"))
        val vm = viewModel(settings)
        assertEquals(WaitingElsewhere(2, Expense.INR), vm.state.first { it?.waitingElsewhere?.count == 2 }!!.waitingElsewhere)

        settings.setCurrentCurrency(Expense.INR)
        payment("USD", 5_410)
        assertEquals(WaitingElsewhere(1, "USD"), vm.state.first { it?.currency == Expense.INR && it.waitingElsewhere != null }!!.waitingElsewhere)
    }

    /** G 199: the bar shows while the currency the link opened is open; leaving Home before it was seen keeps it. */
    @Test fun theSwitchedBarShowsInItsCurrencyAndGoesOnceSeenAndLeft() = runTest {
        payment(Expense.INR, 45_000, ExpenseStatus.ADDED)
        val settings = settings()
        settings.open(Expense.INR, added = setOf(Expense.INR, "USD"))
        val vm = viewModel(settings)
        val bar = SwitchedBar(shown = Expense.INR, previous = "USD", by = SwitchedBy.Payment)
        link.switched(previous = "USD", shown = Expense.INR, by = SwitchedBy.Payment)
        assertEquals(bar, vm.state.first { it?.switched != null }!!.switched)

        // The link's own screen opened over Home at once: Home was not seen, the bar stays for when the person is back.
        vm.onResumed()
        vm.onHomeLeft()
        assertEquals(bar, link.current.value)

        vm.onResumed()
        seenMoment.complete(Unit)
        runCurrent()
        vm.onHomeLeft()
        assertNull(link.current.value)
        assertNull(vm.state.first { it?.switched == null }!!.switched)
    }

    /** A bar about rupees is not shown on a dollar Home (the person switched again before coming back). */
    @Test fun aSwitchedBarAboutAnotherCurrencyIsNotShown() = runTest {
        payment("USD", 1_299, ExpenseStatus.ADDED)
        val settings = settings()
        settings.open("USD")
        link.switched(previous = "USD", shown = Expense.INR, by = SwitchedBy.Groups)
        val vm = viewModel(settings)
        assertNull(vm.state.first { it?.currency == "USD" }!!.switched)
    }

    /** [WaitingElsewhere.of]: grouped by the currency each payment waits in, the open one left out. */
    @Test fun waitingElsewhereCountsTheOtherCurrencies() {
        val dollars = OpenCurrency("USD", setOf(Expense.INR, "USD", "JPY"))
        assertNull(WaitingElsewhere.of(dollars, listOf("USD", "USD")))
        assertEquals(WaitingElsewhere(2, Expense.INR), WaitingElsewhere.of(dollars, listOf(Expense.INR, "EUR", "USD")))
        // Two other currencies: one line without a name (G 197's words for many, not drawn).
        assertEquals(WaitingElsewhere(3, null), WaitingElsewhere.of(dollars, listOf(Expense.INR, "JPY", "JPY")))
        // Rupees open: a payment in a currency not added waits with the rupees, on Home's own card.
        assertNull(WaitingElsewhere.of(OpenCurrency(Expense.INR, setOf(Expense.INR, "USD")), listOf("EUR", Expense.INR)))
    }
}

/** HomeViewModel's SWITCHED_BAR_SEEN_MILLIS: the one wait of that length, so the test can end it when it likes. */
private const val SWITCHED_BAR_SEEN_MILLIS = 1_500L
